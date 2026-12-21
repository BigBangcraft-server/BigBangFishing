package com.bigbangcraft.fishing;

import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

final class Menus {
  final Fishing game;
  final ServerPlayer p;
  final UUID id;
  final Rules rules;
  final Shop shop;
  final Account a;
  final Rod rod;

  Menus(Fishing game, ServerPlayer p) {
    this.game = game;
    this.p = p;
    id = p.getUUID();
    rules = game.rules;
    shop = game.shop;
    a = game.db.get(id);
    rod = RodItems.selected(game.db, p);
  }

  void go(String page) {
    new Menus(game, p).open(page);
  }

  final class Page {
    final String title;
    final SimpleContainer items = new SimpleContainer(27);
    final List<Map<String, String>> cards = new ArrayList<>();
    final Map<String, Runnable> actions = new LinkedHashMap<>();
    boolean used;

    Page(String title) {
      this.title = title;
    }

    boolean valid() {
      return !used
          && game.rules == rules
          && p.isAlive()
          && !p.hasDisconnected()
          && !p.isSpectator()
          && Fishing.allowed(p, "usar", 0);
    }

    void add(int slot, Item item, String label, String detail, Runnable task) {
      String key = slot == 26 ? "back" : "slot_" + slot;
      var stack = new ItemStack(item);
      if (item == Items.FISHING_ROD)
        stack.set(
            DataComponents.CUSTOM_MODEL_DATA,
            new net.minecraft.world.item.component.CustomModelData(RodItems.MODEL));
      stack.set(DataComponents.CUSTOM_NAME, Component.literal(label));
      stack.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(detail))));
      items.setItem(slot, stack);
      cards.add(
          Map.of(
              "id",
              key,
              "label",
              label,
              "description",
              detail,
              "icon",
              BuiltInRegistries.ITEM.getKey(item).toString()));
      if (task != null)
        actions.put(
            key,
            () -> {
              if (!valid() || !game.ready(p)) return;
              used = true;
              try {
                task.run();
              } catch (RuntimeException ex) {
                game.failure(p, ex);
              }
            });
    }

    void show() {
      try {
        var method =
            Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
                .getMethod(
                    "openCards",
                    ServerPlayer.class,
                    String.class,
                    List.class,
                    Map.class,
                    BooleanSupplier.class);
        if (Boolean.TRUE.equals(
            method.invoke(null, p, title, cards, actions, (BooleanSupplier) this::valid))) return;
      } catch (ClassNotFoundException | NoSuchMethodException absent) {
        // Client without compatible phone.
      } catch (ReflectiveOperationException | LinkageError failure) {
        Fishing.LOG.warn("Celular indisponível", failure);
      }
      p.openMenu(
          new SimpleMenuProvider(
              (window, inv, owner) ->
                  new ChestMenu(MenuType.GENERIC_9x3, window, inv, items, 3) {
                    @Override
                    public ItemStack quickMoveStack(Player who, int slot) {
                      return ItemStack.EMPTY;
                    }

                    @Override
                    public void clicked(int slot, int button, ClickType type, Player who) {
                      if (who != p || p.containerMenu != this) return;
                      if (type == ClickType.PICKUP && button == 0) {
                        Runnable r = actions.get(slot == 26 ? "back" : "slot_" + slot);
                        if (r != null) r.run();
                      }
                      if (p.containerMenu == this) sendAllDataToRemote();
                    }
                  },
              Component.literal(title)));
    }
  }

  void confirm(String offer, String detail, String back) {
    Page page = new Page("Confirmar operação");
    page.add(
        11,
        Items.LIME_DYE,
        "Confirmar",
        detail,
        () -> {
          var now = RodItems.selected(game.db, p);
          if (rules.upgrades.containsKey(offer)
              && !offer.equals("size")
              && (now == null || rod == null || !now.id.equals(rod.id) || !game.available(p, now)))
            Fishing.tell(p, "Vara alterada ou em uso. Reabra o menu.");
          else Fishing.tell(p, shop.buy(id, a.revision, offer, rod, s -> Fishing.tell(p, s)));
          go(back);
        });
    page.add(26, Items.ARROW, "Cancelar", "Sem custo", () -> go(back));
    page.show();
  }

  void open(String name) {
    int limitNow = game.capacity(id);
    Page page =
        new Page(
            switch (name) {
              case "vara" -> "Vara";
              case "loja" -> "Loja do píer";
              case "cesto" -> "Cesto " + a.count() + "/" + limitNow;
              default -> "Pesca • Porto dos Sinos";
            });
    String basket = a.count() + "/" + limitNow + " peixes • " + a.tokens + " fichas";
    switch (name) {
      case "cesto" -> {
        int slot = 0;
        for (var entry : rules.fish.entrySet()) {
          var f = entry.getValue();
          page.add(
              slot++,
              Items.PAPER,
              f.name() + " × " + a.basket.getOrDefault(entry.getKey(), 0),
              f.rarity() + " • " + f.value() + " por unidade",
              null);
        }
        var size = rules.upgrades.get("size");
        int tier = a.level("size");
        boolean max = tier >= size.costs().length;
        String detail =
            max
                ? "Máximo"
                : limitNow
                    + " → "
                    + (limitNow + size.step())
                    + " vagas • "
                    + size.costs()[tier]
                    + " fichas";
        page.add(
            24,
            Items.CHEST,
            "Expandir cesto",
            detail,
            max ? null : () -> confirm("size", detail, "cesto"));
        page.add(25, Items.EMERALD, "Loja", basket, () -> go("loja"));
      }
      case "vara" -> {
        page.add(
            20,
            Items.FISHING_ROD,
            "Pegar vara básica",
            "Nova série, nível 1 • /pesca pegar",
            () -> {
              Fishing.tell(p, RodItems.give(game.db, p));
              go("vara");
            });
        page.add(
            22, Items.CHEST, "Expandir cesto", "Melhoria permanente do jogador", () -> go("cesto"));
        page.add(
            4,
            Items.FISHING_ROD,
            rod == null ? "Segure a vara na mão principal" : rod.progress(rules),
            rod == null
                ? "Abra com Shift + clique direito"
                : "Série " + rod.id.toString().substring(0, 8) + " • " + a.tokens + " fichas",
            null);
        if (rod != null) {
          int slot = 11;
          for (String key : List.of("speed", "extra", "luck")) {
            var up = rules.upgrades.get(key);
            int level = rod.level(key), old = rod.effect(rules, key);
            boolean max = level >= up.costs().length;
            int next = old + (max ? 0 : up.step());
            String effect =
                switch (key) {
                  case "speed" ->
                      rod.period(rules)
                          + " → "
                          + Math.max(rules.floorSeconds, rules.seconds - next)
                          + " s";
                  case "extra" -> old + " → " + next + "% de +1 peixe";
                  default -> "+" + old + " → +" + next + "% no peso raro";
                };
            boolean locked = max || rod.rank(rules) < rules.unlock[level];
            String detail =
                effect
                    + (max
                        ? " • máximo"
                        : " • nível "
                            + rules.unlock[level]
                            + " • "
                            + up.costs()[level]
                            + " fichas");
            page.add(
                slot++,
                Items.ANVIL,
                up.label() + " " + level,
                detail,
                locked ? null : () -> confirm(key, up.label() + " • " + detail, "vara"));
          }
        }
      }
      case "loja" -> {
        page.add(
            16,
            Items.ANVIL,
            "Melhorar vara",
            "Use fichas na vara da mão principal",
            () -> go("vara"));
        page.add(4, Items.CHEST, "Seu cesto", basket, () -> go("cesto"));
        if (a.pending != null) {
          page.add(
              13,
              Items.CLOCK,
              "Consultar entrega",
              a.pending.offer() + " • " + a.pending.receipt(),
              () -> {
                Fishing.tell(p, shop.retry(id, s -> Fishing.tell(p, s)));
                go("loja");
              });
        } else {
          if (!rules.fish.keySet().containsAll(a.basket.keySet())) {
            page.add(
                13,
                Items.BARRIER,
                "Catálogo incompleto",
                "Peça à administração para restaurar as espécies.",
                null);
            page.add(26, Items.ARROW, "Voltar", "Pesca", () -> go("menu"));
            page.show();
            return;
          }
          String value = "Todos os " + a.count() + " peixes por " + a.value(rules);
          page.add(
              10,
              Items.SUNFLOWER,
              "Vender tudo • fichas",
              value + " fichas",
              () -> confirm("tokens", value + " fichas", "loja"));
          boolean cash = shop.open("money");
          page.add(
              11,
              Items.GOLD_INGOT,
              "Vender tudo • dinheiro",
              cash ? value + " coins • teto " + rules.moneyDaily + "/dia" : "Economia desativada",
              cash ? () -> confirm("money", value + " coins", "loja") : null);
          int[] positions = {12, 14, 15, 18, 19, 20, 21, 22, 23};
          int index = 0;
          for (var entry : rules.catalog()) {
            boolean physical = entry.provider().equals("dungeon");
            int limit = physical ? rules.dungeonDaily : rules.safariDaily;
            String price =
                entry.quantity()
                    + " × "
                    + entry.label()
                    + " por "
                    + entry.cost()
                    + " fichas • "
                    + limit
                    + "/dia"
                    + (physical ? " • exige vaga" : "");
            boolean active = entry.enabled() && shop.open(entry.provider());
            String reason =
                !entry.enabled()
                    ? "Oferta desativada"
                    : physical ? "Indisponível • requer Dungeon e Addons" : "Safári indisponível";
            page.add(
                positions[index++],
                physical ? Items.BOOK : Items.MAP,
                entry.quantity() + " × " + entry.label(),
                active ? price : reason,
                active ? () -> confirm(entry.id(), price, "loja") : null);
          }
        }
      }
      default -> {
        boolean active = game.casts.containsKey(p);
        page.add(
            22,
            Items.FISHING_ROD,
            "Pegar vara básica",
            "Grátis • nova série, sem XP",
            () -> {
              Fishing.tell(p, RodItems.give(game.db, p));
              go("menu");
            });
        page.add(4, Items.CLOCK, "Atualizar estado", game.status(p), () -> go("menu"));
        page.add(
            10,
            Items.FISHING_ROD,
            active ? "Parar" : "Iniciar",
            "Mire na água e clique com a vara na mão principal",
            () -> {
              game.toggle(p, !active);
              go("menu");
            });
        page.add(12, Items.CHEST, "Cesto", basket, () -> go("cesto"));
        page.add(14, Items.EMERALD, "Loja", "Vender ou trocar", () -> go("loja"));
        page.add(
            16,
            Items.ANVIL,
            "Vara",
            rod == null ? "Pegar ou melhorar" : rod.progress(rules),
            () -> go("vara"));
      }
    }
    if (!name.equals("menu")) page.add(26, Items.ARROW, "Voltar", "Pesca", () -> go("menu"));
    page.show();
  }
}
