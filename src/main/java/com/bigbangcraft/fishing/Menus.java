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

  private void visitPier() {
    if (p.containerMenu != p.inventoryMenu) {
      p.closeContainer();
    } else {
      try {
        Class.forName("com.pedrodalben.bigminecraftaddons.phone.PhoneMenus")
            .getMethod("dismiss", ServerPlayer.class).invoke(null, p);
      } catch (ReflectiveOperationException | LinkageError ignored) {
        // Older phone clients dismiss the page when its action is consumed.
      }
    }
    var commands = game.server.getCommands();
    if (commands.getDispatcher().getRoot().getChild("warp") == null) {
      Fishing.tell(p, "O /warp pesca está indisponível. Vá ao píer do Porto dos Sinos.");
      return;
    }
    commands.performPrefixedCommand(p.createCommandSourceStack(), "warp pesca");
    Fishing.tell(p, "No píer, siga até depois da curva. Com a Vara do Porto na mão, "
        + "mire na água e clique com o botão direito para começar a pescar.");
  }

  static String number(long n) {
    return java.text.NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR")).format(n);
  }

  static String fishCount(int count) {
    return number(count) + (count == 1 ? " peixe" : " peixes");
  }

  static String room(int count, int limit) {
    if (count > limit) return number(count - limit) + " acima do limite";
    if (count == limit) return "Cesto cheio";
    return number(limit - count) + (limit - count == 1 ? " vaga livre" : " vagas livres");
  }

  static String tokens(long n) {
    return number(n) + (n == 1 ? " ficha" : " fichas");
  }

  static final int AQUA = 0x58E5DC, GOLD = 0xFFD073, GREEN = 0x98EBAD, CORAL = 0xFF9482;

  final class Page {
    final String title;
    final SimpleContainer items;
    final List<Map<String, String>> cards = new ArrayList<>();
    final Map<String, Runnable> actions = new LinkedHashMap<>();
    boolean used;

    Page(String title) {
      this(title, false);
    }

    Page(String title, boolean large) {
      this.title = title;
      items = new SimpleContainer(large ? 36 : 27);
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
      add(slot, item, label, detail, task, task == null ? GOLD : AQUA);
    }

    void add(int slot, Item item, String label, String detail, Runnable task, int color) {
      String key = slot == 26 ? "back" : "slot_" + slot;
      var stack = new ItemStack(item);
      if (item == Items.FISHING_ROD)
        stack.set(
            DataComponents.CUSTOM_MODEL_DATA,
            new net.minecraft.world.item.component.CustomModelData(RodItems.MODEL));
      stack.set(DataComponents.CUSTOM_NAME, Component.literal(label)
          .withStyle(style -> style.withBold(true).withItalic(false).withColor(color)));
      stack.set(DataComponents.LORE, new ItemLore(Arrays.stream(detail.split(" • |\n"))
          .<Component>map(line -> Component.literal(line)
              .withStyle(style -> style.withColor(0xD4E4F2).withItalic(false))).toList()));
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
                  new ChestMenu(items.getContainerSize() == 36 ? MenuType.GENERIC_9x4 : MenuType.GENERIC_9x3,
                      window, inv, items, items.getContainerSize() / 9) {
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
              Component.literal(title).withColor(0x07565E)));
    }
  }

  void confirm(String offer, String detail, String back) {
    Page page = new Page("Confirmar operação");
    page.add(4, Items.PAPER, "Confira antes de confirmar", detail, null);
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
          else Fishing.tell(p, shop.buyQuoted(id, a, offer, rod, s -> Fishing.tell(p, s)));
          go(back);
        });
    page.add(26, Items.ARROW, "Cancelar", "Sem custo", () -> go(back));
    page.show();
  }

  void open(String name) {
    build(name).show();
  }

  Page build(String name) {
    int limitNow = game.capacity(id);
    int count = a.count();
    String total = fishCount(count);
    String wallet = "Saldo: " + tokens(a.tokens);
    String space = room(count, limitNow);
    String basket = "Limite: " + number(limitNow) + " • " + space;
    boolean priced = rules.fish.keySet().containsAll(a.basket.keySet());
    long proceeds = priced ? a.value(rules) : 0;
    String sale = priced ? "Total do cesto: " + tokens(proceeds) : "Catálogo incompleto";
    String after = a.tokens <= Long.MAX_VALUE - proceeds
        ? "Após vender: " + tokens(a.tokens + proceeds) : "Saldo excederia o limite";
    String balances = priced && proceeds > 0 ? wallet + " • " + after : wallet;
    Page page =
        new Page(
            switch (name) {
              case "vara" -> "Evoluir vara";
              case "loja" -> "Loja • " + tokens(a.tokens);
              case "cesto" -> "Cesto • " + total;
              default -> "Pesca • " + total;
            }, name.equals("cesto") && rules.fish.size() > 12);
    switch (name) {
      case "cesto" -> {
        page.add(4, Items.CHEST, total + " no cesto", basket, null, count >= limitNow ? CORAL : AQUA);
        page.add(6, Items.SUNFLOWER, sale, balances, null, GOLD);
        int index = 0;
        int[] slots = {11, 13, 15};
        for (var entry : rules.fish.entrySet()) {
          var f = entry.getValue();
          int amount = a.basket.getOrDefault(entry.getKey(), 0);
          int slot = rules.fish.size() == 3 ? slots[index] : 9 + index + (index >= 15 ? 3 : 0);
          index++;
          var icon = f.rare() ? Items.TROPICAL_FISH
              : entry.getKey().equals("robalo") ? Items.SALMON : Items.COD;
          page.add(slot, icon, number(amount) + " × " + f.name() + " • " + f.rarity(),
              tokens(f.value()) + " cada • " + tokens((long) amount * f.value()) + " no total",
              null, f.rare() ? GOLD : amount == 0 ? 0x99AABB : AQUA);
          if (amount > 1 && amount <= 64) page.items.getItem(slot).setCount(amount);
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
        page.add(25, Items.EMERALD, "Vender na loja", "Vender ou trocar", () -> go("loja"), GREEN);
      }
      case "vara" -> {
        if (rod == null) {
          page.add(4, Items.FISHING_ROD, "Equipe a Vara do Porto",
              "Segure a vara na mão principal e use Shift + clique direito para ver suas melhorias.", null);
        } else {
          page.add(4, Items.FISHING_ROD, rod.progress(rules), tokens(a.tokens) + " • +1 XP por ciclo", null);
        }
        int tiers = rules.upgrades.entrySet().stream().filter(e -> !e.getKey().equals("size"))
            .mapToInt(e -> e.getValue().costs().length).max().orElse(0);
        String ranks = Arrays.stream(rules.unlock).limit(tiers).distinct()
            .mapToObj(Integer::toString).collect(java.util.stream.Collectors.joining(", "));
        page.add(6, Items.EXPERIENCE_BOTTLE, tiers == 0 ? "Sem melhorias" : "Compras nos níveis "
            + (ranks.length() > 70 ? ranks.substring(0, ranks.lastIndexOf(',', 70)) + "…" : ranks),
            tiers == 0 ? "Nenhuma melhoria configurada." :
                "O nível libera melhorias. Só a compra com fichas dá o bônus.", null);
        if (rod != null) {
          int slot = 11;
          page.add(8, Items.ANVIL, "Velocidade reduz a espera",
              "Extra pode dar +1 peixe. Sorte favorece os raros.", null);
          for (String key : List.of("speed", "extra", "luck")) {
            var up = rules.upgrades.get(key);
            int level = rod.level(key), old = rod.effect(rules, key);
            boolean max = level >= up.costs().length;
            int next = old + (max ? 0 : up.step());
            String effect = switch (key) {
              case "speed" -> rod.period(rules) + " s" + (max ? "" : " → "
                  + Math.max(rules.floorSeconds, rules.seconds - next) + " s");
              case "extra" -> old + "%" + (max ? "" : " → " + next + "%") + " de +1 peixe";
              default -> "+" + old + "%" + (max ? "" : " → +" + next + "%") + " no peso dos raros";
            };
            boolean unlocked = !max && rod.rank(rules) >= rules.unlock[level];
            boolean buy = unlocked && a.tokens >= up.costs()[level];
            String requirement = max ? "Máximo" : "Nível " + rules.unlock[level] + " • " + tokens(up.costs()[level]);
            String label = up.label() + " " + level + "/" + up.costs().length;
            String detail = effect + " • " + requirement;
            Item icon = switch (key) {
              case "speed" -> Items.CLOCK;
              case "extra" -> Items.COD;
              default -> Items.RABBIT_FOOT;
            };
            page.add(slot, icon, label, detail,
                buy ? () -> confirm(key, label + " • " + detail, "vara") : null, buy ? GREEN : GOLD);
            var card = page.cards.removeLast();
            String shortEffect = switch (key) {
              case "speed" -> effect.replace(" s", "s").replace(" → ", "→");
              default -> old + "→" + next + "%";
            };
            String caption = buy ? up.label() + " " + shortEffect + " • " + tokens(up.costs()[level])
                : label + " • " + (max ? "Máximo" : "Nv. " + rules.unlock[level] + " • " + tokens(up.costs()[level]));
            page.cards.add(Map.of("id", card.get("id"), "label", caption,
                "description", buy ? label + " • " + detail : effect, "icon", card.get("icon")));
            slot++;
          }
        }
      }
      case "loja" -> {
        page.add(4, Items.CHEST, total + " • " + sale, balances, null, GOLD);
        if (priced) {
          var header = page.cards.removeLast();
          page.cards.add(Map.of("id", header.get("id"), "label", total + " • Venda: " + tokens(proceeds),
              "description", proceeds > 0 ? "Saldo: " + number(a.tokens) + " • " + after : wallet,
              "icon", header.get("icon")));
        }
        if (a.pending != null) {
          page.add(
              13,
              Items.CLOCK,
              "Consultar entrega",
              Rules.Offer.destination(a.pending.offer()) + " • " + a.pending.receipt(),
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
            page.add(26, Items.ARROW, "Pesca", "Menu principal", () -> go("menu"));
            return page;
          }
          if (count > 0) {
            String value = total + " por " + tokens(proceeds) + " • " + balances;
            page.add(10, Items.SUNFLOWER, "Vender tudo por " + tokens(proceeds), value,
                () -> confirm("tokens", "Vender " + value, "loja"), GREEN);
            if (shop.open("money")) {
              String cash = total + " por " + number(proceeds) + " coins";
              page.add(11, Items.GOLD_INGOT, "Vender por dinheiro", cash,
                  () -> confirm("money", cash, "loja"));
            }
          }
          int free = (int) p.getInventory().items.stream().filter(ItemStack::isEmpty).count();
          int[] positions = {12, 14, 15, 18, 19, 20, 21, 22, 23};
          int index = 0;
          for (var entry : rules.catalog()) {
            int slot = positions[index++];
            boolean physical = entry.provider().equals("dungeon");
            var icon = physical ? Items.BOOK : Items.MAP;
            int qty = entry.quantity();
            String pack = entry.pack();
            String use = physical
                ? "Use na mão principal para obter a chave • Exige acesso à Dungeon"
                : "Entrada virtual em /safari";
            String price = pack + " • " + tokens(entry.cost());
            if (!entry.enabled() || !shop.open(entry.provider())) {
              page.add(slot, icon, price, "Indisponível • " + use, null, CORAL);
              continue;
            }
            var info = shop.availability(a, entry, free);
            String why = "";
            if (info.remaining() < qty) why = "Limite diário atingido";
            else if (info.missing() > 0)
              why = "§4Saldo insuficiente§r • " + (info.missing() == 1 ? "Falta " : "Faltam ") + tokens(info.missing());
            else if (info.noRoom()) why = "Libere " + qty + (qty == 1 ? " vaga" : " vagas");
            String detail = (why.isEmpty() ? "Pode comprar agora: " + number(info.units()) : why)
                + " • Hoje " + number(info.daily() - info.remaining()) + "/" + number(info.daily()) + " • " + use;
            boolean canBuy = info.units() >= qty;
            String quote = "Comprar " + pack + " por " + tokens(entry.cost())
                + (physical ? " • Requer espaço no inventário" : "") + " • " + use
                + " • Saldo após a compra: " + tokens(Math.max(0, a.tokens - entry.cost()));
            page.add(slot, icon, price, detail, canBuy ? () -> confirm(entry.id(), quote, "loja") : null,
                canBuy ? GREEN : CORAL);
            // Phone buttons hide their description until hovered. Keep the quote visible.
            if (canBuy) {
              var card = page.cards.removeLast();
              page.cards.add(Map.of("id", "info_" + slot, "label", price, "description", detail,
                  "icon", card.get("icon")));
              page.cards.add(Map.of("id", card.get("id"), "label", "Comprar " + pack,
                  "description", quote, "icon", card.get("icon")));
            }
          }
        }

      }
      default -> {
        boolean active = game.casts.containsKey(p);
        page.add(2, Items.BARREL, total + " no cesto", basket, null, count >= limitNow ? CORAL : AQUA);
        page.add(6, Items.SUNFLOWER, sale, balances, null, GOLD);
        String hint = rod == null ? "Pegue ou equipe a Vara do Porto" : "Botão direito na água do píer";
        page.add(4, Items.CLOCK, active ? game.status(p) : "Pesca parada",
            active ? "Use Parar para recolher" : hint, null, active ? GREEN : AQUA);
        page.add(
            10,
            active ? Items.FISHING_ROD : Items.ENDER_PEARL,
            active ? "Parar pesca" : "Ir ao píer de pesca",
            active ? "Recolher a boia" : "Usar /warp pesca • Siga pelo píer após a curva",
            () -> {
              if (active) {
                game.toggle(p, false);
                go("menu");
              } else if (game.casts.containsKey(p)) {
                go("menu");
              } else {
                visitPier();
              }
            });
        page.add(12, Items.CHEST, "Ver cesto", "Peixes por espécie", () -> go("cesto"));
        page.add(14, Items.EMERALD, "Loja", "Vender ou trocar", () -> go("loja"), GREEN);
        page.add(
            16,
            Items.ANVIL,
            "Evoluir vara",
            rod == null ? "Segure a vara" : rod.progress(rules),
            () -> go("vara"));
        page.add(
            22,
            Items.FISHING_ROD,
            "Nova vara grátis",
            "Grátis • nova série, sem XP",
            () -> {
              Fishing.tell(p, RodItems.give(game.db, p));
              go("menu");
            });
        page.add(20, Items.COMPASS, "Atualizar", "Ver o saldo de agora", () -> go("menu"));
      }
    }
    if (!name.equals("menu")) {
      page.add(26, Items.ARROW, "Pesca", "Menu principal", () -> go("menu"));
      // Long catalogs can paginate. Keep the return action with the summary.
      if (page.cards.size() > 8) page.cards.add(1, page.cards.removeLast());
    }
    return page;
  }
}
