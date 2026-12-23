package com.bigbangcraft.fishing;

import java.util.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

public final class FishingGameTest implements FabricGameTest {
  record Checkpoint(UUID player, UUID rod, String stack) {}

  @GameTest(template = EMPTY_STRUCTURE, timeoutTicks = 1600)
  public void pier(GameTestHelper h) {
    if (Boolean.getBoolean("shopLab")) {
      ShopLab.run(h);
      return;
    }
    var g = Fishing.live;
    var p = h.makeMockServerPlayerInLevel();
    var other = h.makeMockServerPlayerInLevel();
    p.setPos(p.getX(), p.getY() + 6, p.getZ());
    var pos = p.blockPosition();
    var level = h.getLevel();
    for (int x = -2; x <= 2; ++x)
      for (int z = 0; z <= 6; ++z)
        for (int y = -2; y <= 2; ++y) {
          var block = y == -2 || (y == -1 && z == 0)
              ? net.minecraft.world.level.block.Blocks.STONE
              : y == -1 ? net.minecraft.world.level.block.Blocks.WATER
                        : net.minecraft.world.level.block.Blocks.AIR;
          level.setBlockAndUpdate(pos.offset(x,y,z), block.defaultBlockState());
        }
    p.setYRot(0);
    p.setXRot(50);
    other.setYRot(0);
    other.setXRot(50);
    var id = p.getUUID();
    var r = g.rules;
    r.area =
        new Rules.Area(
            true,
            p.level().dimension().location().toString(),
            pos.getX(),
            -1000,
            pos.getZ(),
            pos.getX(),
            1000,
            pos.getZ());
    r.floorSeconds = r.seconds = 1;
    r.capacity = 4;
    p.setNoGravity(true);
    other.setNoGravity(true);
    other.setPos(p.position());
    var start = p.position();
    var frames = new ArrayList<String>();
    if (Boolean.getBoolean("testPilot")) {
      PilotLab.run(h, p);
      return;
    }
    var messages = new ArrayList<String>();
    var original = g.actionBar;
    g.actionBar =
        (player, text) -> {
          if (player == p) {
            if (text.startsWith("Pescando")) frames.add(text);
            else messages.add(text);
          }
          original.accept(player, text);
        };
    var cmd = g.server.getCommands();
    java.util.function.Consumer<String> run =
        line -> cmd.performPrefixedCommand(p.createCommandSourceStack(), line);
    var hand = InteractionHand.MAIN_HAND;
    var inv = p.getInventory();
    Runnable useRod = () -> p.gameMode.useItem(p, p.level(), p.getMainHandItem(), hand);
    String started = "Você iniciou a pesca automática.";
    String stopped = "Você parou a pesca automática.";
    var checkpoint = g.db.dir.resolve("gametest-checkpoint.json");
    var previous = Store.read(checkpoint, Checkpoint.class, null);
    if (previous != null) {
      try {
        var tag = net.minecraft.nbt.TagParser.parseTag(previous.stack());
        inv.setItem(0, ItemStack.parseOptional(p.registryAccess(), tag));
        var restored = RodItems.selected(g.db, p);
        h.assertTrue(
            restored != null
                && restored.id.equals(previous.rod())
                && restored.xp == 6
                && restored.level("speed") == 1,
            "vara após reinício");
        var account = g.db.get(previous.player());
        h.assertTrue(
            account.count() == 4 && account.tokens == 50 && g.sessions.isEmpty(),
            "conta após reinício");
        Fishing.LOG.info("RESTART OK • XP=6 velocidade=1 cesto=4 fichas=50 sessões=0");
        inv.setItem(0, ItemStack.EMPTY);
      } catch (Exception ex) {
        throw new AssertionError(ex);
      }
    }
    Rod[] rods = new Rod[2];
    ItemStack[] saved = new ItemStack[2];
    run.accept("pesca");
    h.assertTrue(p.containerMenu instanceof ChestMenu, "menu vanilla");
    h.runAfterDelay(
        6,
        () -> {
          var menu = p.containerMenu;
          menu.clicked(22, 0, ClickType.PICKUP, p);
          menu.clicked(22, 0, ClickType.PICKUP, p);
          rods[0] = RodItems.selected(g.db, p);
          h.assertTrue(rods[0] != null && inv.getFreeSlot() == 1, "item único via menu");
          saved[0] = p.getMainHandItem().copy();
          h.assertTrue(
              saved[0].is(Items.FISHING_ROD)
                  && saved[0].get(DataComponents.CUSTOM_MODEL_DATA).value() == 731301,
              "vara vanilla");
          p.closeContainer();
        });
    h.runAfterDelay(
        12,
        () -> {
          run.accept("pesca pegar");
          inv.selected = 1;
          rods[1] = RodItems.selected(g.db, p);
          h.assertTrue(rods[1] != null && !rods[0].id.equals(rods[1].id), "séries distintas");
          inv.selected = 0;
        });
    h.runAfterDelay(
        18,
        () -> {
          p.setShiftKeyDown(true);
          var use = UseItemCallback.EVENT.invoker();
          h.assertTrue(
              use.interact(p, p.level(), hand).getResult().consumesAction() && p.fishing == null,
              "atalho sem anzol");
          var menu = p.containerMenu;
          h.assertTrue(
              menu instanceof ChestMenu
                  && menu.getSlot(4).getItem().getHoverName().getString().contains("Nível 1"),
              "evolução");
          use.interact(p, p.level(), InteractionHand.OFF_HAND);
          h.assertTrue(p.containerMenu == menu, "sem disparo duplo");
          p.closeContainer();
          p.setShiftKeyDown(false);
          h.assertTrue(!g.sessions.containsKey(p), "atalho não pesca");
          var special = inv.getItem(0);
          inv.setItem(0, new ItemStack(Items.FISHING_ROD));
          useRod.run();
          h.assertTrue(p.fishing != null && g.sessions.isEmpty(), "vara comum no píer");
          useRod.run();
          h.assertTrue(p.fishing == null, "recolher vanilla");
          inv.setItem(0, special);
        });
    PortHook[] bobber = new PortHook[1];
    h.runAfterDelay(
        20,
        () -> {
          int damage = p.getMainHandItem().getDamageValue();
          useRod.run();
          bobber[0] = g.casts.get(p);
          h.assertTrue(bobber[0] != null && p.fishing == bobber[0] && g.sessions.isEmpty()
              && frames.isEmpty() && messages.isEmpty(), "voo sem sessão");
          useRod.run();
          UseItemCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.OFF_HAND);
          h.assertTrue(g.casts.get(p) == bobber[0] && messages.isEmpty()
              && damage == p.getMainHandItem().getDamageValue(), "sem duplicar, desgastar ou parar");
        });
    h.runAfterDelay(25, () -> {
          Fishing.LOG.info("BOIA pos={} hook={} água={} ativa={}", p.position(), p.fishing,
              bobber[0].landed(), g.sessions.containsKey(p));
          h.assertTrue(bobber[0].landed() && p.fishing == bobber[0] && messages.equals(List.of(started)),
              "início ao pousar");
          Fishing.LOG.info("AFK t=0 saldo={} xp={}", g.db.get(id).count(), g.db.rod(rods[0].id).xp);
          other.setItemInHand(hand, saved[0].copy());
          h.assertTrue(RodItems.selected(g.db, other) == null, "selo antigo recusado");
          other.setItemInHand(hand, p.getMainHandItem().copy());
          g.command(other, "iniciar");
          h.assertTrue(!g.sessions.containsKey(other), "sem segunda sessão com cópia");
        });
    for (int i = 1; i <= 5; i++) {
      int cycle = i;
      h.runAfterDelay(
          25 + 20 * i,
          () -> {
            long total = Math.min(4, cycle);
            h.assertTrue(bobber[0] == p.fishing && bobber[0].landed() && !bobber[0].isRemoved()
                && (cycle > 2 || frames.isEmpty()), "boia única e aviso prioritário");
            h.assertTrue(p.position().equals(start), "imóvel");
            h.assertTrue(
                g.db.get(id).count() == total
                    && g.db.rod(rods[0].id).xp == total
                    && g.db.rod(rods[1].id).xp == 0,
                "ciclo " + cycle);
            h.assertTrue(
                inv.getFreeSlot() == 2 && g.db.get(other.getUUID()).count() == 0,
                "sem itens nem duplicação");
            Fishing.LOG.info(
                "AFK t={} ticks saldo={} XP A={} XP B={} cheio={}",
                cycle * 20,
                g.db.get(id).count(),
                g.db.rod(rods[0].id).xp,
                g.db.rod(rods[1].id).xp,
                g.sessions.get(p).full);
          });
    }
    h.runAfterDelay(114, () -> {
      run.accept("pesca cesto");
      var menu = p.containerMenu;
      var header = menu.getSlot(4).getItem().getHoverName();
      h.assertTrue(header.getString().equals("4 peixes no cesto")
          && header.getStyle().getColor().getValue() == Menus.CORAL, "total e aviso de lotação");
      h.assertTrue(menu.getSlot(6).getItem().getHoverName().getString().contains("Total do cesto")
          && menu.getSlot(11).getItem().is(Items.COD)
          && menu.getSlot(13).getItem().is(Items.SALMON)
          && menu.getSlot(15).getItem().is(Items.TROPICAL_FISH), "valor e espécies");
      var bar = Fishing.bar("Pescando...", 1234);
      h.assertTrue(bar.getString().contains("1.234 peixes")
          && bar.getStyle().getColor().getValue() == Menus.AQUA, "barra e total");
      h.assertTrue(Menus.room(19999, 10000).equals("9.999 acima do limite")
          && Menus.fishCount(1).equals("1 peixe"), "excedente e singular");
      p.closeContainer();
    });
    h.runAfterDelay(
        128,
        () -> {
          h.assertTrue(
              frames.equals(List.of("Pescando.", "Pescando..", "Pescando...")) && messages.equals(List.of(started, Session.FULL)), "apenas transições");
          run.accept("pesca loja");
          var page = p.containerMenu;
          h.assertTrue(!g.shop.open("safari") && !g.shop.open("dungeon"), "sem provedores");
          page.clicked(14, 0, ClickType.PICKUP, p);
          page.clicked(12, 0, ClickType.PICKUP, p);
          h.assertTrue(
              p.containerMenu == page && g.db.get(id).pending == null, "sem API não abre compra");
        });
    h.runAfterDelay(134, () -> p.containerMenu.clicked(10, 0, ClickType.PICKUP, p));
    h.runAfterDelay(
        140,
        () -> {
          var menu = p.containerMenu;
          menu.clicked(11, 0, ClickType.PICKUP, p);
          menu.clicked(11, 0, ClickType.PICKUP, p);
          h.assertTrue(g.db.get(id).count() == 0 && g.db.get(id).tokens > 0, "venda única");
          p.closeContainer();
        });
    h.runAfterDelay(
        169,
        () -> {
          h.assertTrue(
              g.db.get(id).count() == 1
                  && g.db.rod(rods[0].id).xp == 5
                  && messages.getLast().equals(Session.RESUME),
              "retomada");
          saved[1] = inv.getItem(0);
          inv.setItem(0, ItemStack.EMPTY);
          inv.selected = 1;
        });
    h.runAfterDelay(
        175,
        () -> {
          h.assertTrue(
              p.fishing == null && !g.sessions.containsKey(p) && messages.getLast().equals(stopped), "troca encerra");
          run.accept("pesca pegar");
          h.assertTrue(inv.getItem(0).is(Items.FISHING_ROD), "nova após perda");
          inv.selected = 0;
          h.assertTrue(RodItems.selected(g.db, p).xp == 0, "sem cópia de XP");
          inv.selected = 1;
        });
    h.runAfterDelay(181, () -> {
      var hit = new net.minecraft.world.phys.BlockHitResult(p.position(),
          net.minecraft.core.Direction.UP, p.blockPosition(), false);
      UseBlockCallback.EVENT.invoker().interact(p, p.level(), hand, hit);
      useRod.run();
      h.assertTrue(g.casts.get(p).serial.equals(rods[1].id) && p.fishing != null,
          "segunda vara via bloco e uso simultâneos");
    });
    h.runAfterDelay(186, () -> {
      useRod.run();
      useRod.run();
      h.assertTrue(!g.sessions.containsKey(p) && p.fishing == null &&
          messages.subList(3, messages.size()).equals(List.of(stopped, started, stopped)),
          "recolher uma única vez");
    });
    h.runAfterDelay(190, () -> run.accept("pesca iniciar"));
    h.runAfterDelay(
        235,
        () -> {
          h.assertTrue(
              g.db.get(id).count() == 3 && g.db.rod(rods[1].id).xp == 2, "B soma ao mesmo cesto");
          inv.setItem(2, saved[1]);
          inv.selected = 2;
          h.assertTrue(RodItems.selected(g.db, p).xp == 5, "reencontro A");
          for (int i = 3; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE, 64));
          run.accept("pesca pegar");
          h.assertTrue(
              inv.getFreeSlot() == -1 && RodItems.selected(g.db, p).xp == 5, "cheio preserva vara");
        });
    h.runAfterDelay(240, useRod);
    h.runAfterDelay(
        265,
        () -> {
          h.assertTrue(
              g.db.get(id).count() == 4 && g.db.rod(rods[0].id).xp == 6,
              "pesca com inventário cheio");
          p.setPos(pos.getX() + 5, pos.getY(), pos.getZ());
        });
    h.runAfterDelay(
        268,
        () -> {
          run.accept("pesca iniciar");
          h.assertTrue(
              p.fishing == null && !g.sessions.containsKey(p) && messages.getLast().equals(stopped) && Collections.frequency(messages, stopped) == 4, "fora do píer");
          useRod.run();
          h.assertTrue(p.fishing != null, "anzol vanilla");
          var hook = p.fishing;
          p.setShiftKeyDown(true);
          UseItemCallback.EVENT.invoker().interact(p, p.level(), hand);
          h.assertTrue(p.fishing == hook, "atalho não recolhe");
          p.closeContainer();
          p.setShiftKeyDown(false);
          other.setItemInHand(hand, inv.removeItemNoUpdate(1));
          h.assertTrue(RodItems.selected(g.db, other).xp == 2, "transferência física de B");
          other.gameMode.useItem(other, other.level(), other.getMainHandItem(), hand);
        });
    h.runAfterDelay(
        293,
        () -> {
          h.assertTrue(
              g.db.get(other.getUUID()).count() == 1 && g.db.rod(rods[1].id).xp == 3,
              "cesto pessoal");
          ServerPlayConnectionEvents.DISCONNECT
              .invoker()
              .onPlayDisconnect(other.connection, g.server);
          h.assertTrue(other.fishing == null && !g.sessions.containsKey(other), "desconexão");
        });
    h.runAfterDelay(
        294,
        () -> {
          g.db.edit(id, a -> a.tokens = 100);
          run.accept("pesca vara");
        });
    h.runAfterDelay(300, () -> p.containerMenu.clicked(11, 0, ClickType.PICKUP, p));
    h.runAfterDelay(
        306,
        () -> {
          inv.selected = 0;
          p.containerMenu.clicked(11, 0, ClickType.PICKUP, p);
          h.assertTrue(
              g.db.get(id).tokens == 100 && g.db.rod(rods[0].id).level("speed") == 0,
              "confirmação com outra vara");
          inv.selected = 2;
        });
    h.runAfterDelay(312, () -> run.accept("pesca vara"));
    h.runAfterDelay(318, () -> p.containerMenu.clicked(11, 0, ClickType.PICKUP, p));
    h.runAfterDelay(
        324,
        () -> {
          var menu = p.containerMenu;
          menu.clicked(11, 0, ClickType.PICKUP, p);
          menu.clicked(11, 0, ClickType.PICKUP, p);
          h.assertTrue(
              g.db.get(id).tokens == 50
                  && g.db.rod(rods[0].id).level("speed") == 1
                  && g.db.rod(rods[1].id).level("speed") == 0,
              "compra na vara A");
          Store.save(
              checkpoint,
              new Checkpoint(
                  id, rods[0].id, p.getMainHandItem().save(p.registryAccess()).toString()));
        });
    h.runAfterDelay(
        333,
        () -> {
          var disk = new Store(g.db.dir);
          h.assertTrue(
              disk.get(id).count() == 4 && disk.get(other.getUUID()).count() == 1,
              "saldos após reabrir");
          h.assertTrue(
              disk.rod(rods[0].id).xp == 6
                  && disk.rod(rods[1].id).xp == 3
                  && RodItems.selected(disk, other) != null,
              "sem XP offline");
          g.command(other, "iniciar");
          h.assertTrue(g.casts.containsKey(other), "novo arremesso");
          other.kill();
          h.assertTrue(!g.sessions.containsKey(other), "morte");
          Fishing.LOG.info("AFK final A=6 B=3 cestos=4/1 avisos={}", messages);
          h.assertTrue(frames.size() == 3, "sem indicador após parada ou pausa");
          g.actionBar = original;
          var vip = h.makeMockServerPlayerInLevel();
          var key = vip.getUUID();
          vip.setPos(start);
          vip.setXRot(50);
          vip.setYRot(0);
          vip.setNoGravity(true);
          r.capacity = 10000;
          var groups = new HashSet<String>();
          groups.add("bmc_vip_aurora_v1");
          var old = g.groups;
          g.groups = uuid -> uuid.equals(key) ? groups : Set.of();
          g.db.edit(key, n -> n.basket.put("sardinha", 19998));
          RodItems.give(g.db, vip);
          var rod = RodItems.selected(g.db, vip);
          g.command(vip, "iniciar");
          h.runAfterDelay(
              26,
              () -> {
                h.assertTrue(
                    g.db.get(key).count() == 19999 && g.db.rod(rod.id).xp == 1,
                    "captura com Aurora");
                groups.clear();
              });
          h.runAfterDelay(
              48,
              () -> {
                h.assertTrue(
                    g.sessions.get(vip).full
                        && g.capacity(key) == 10000
                        && g.db.get(key).count() == 19999
                        && g.db.rod(rod.id).xp == 1,
                    "expiração sem perda");
                g.command(vip, "menu");
                h.assertTrue(
                    vip.containerMenu
                        .getSlot(2)
                        .getItem()
                        .get(net.minecraft.core.component.DataComponents.LORE)
                        .lines()
                        .getFirst()
                        .getString()
                        .contains("Limite: 10.000"),
                    "UI acima do limite");
                groups.add("bmc_vip_aurora_v1");
              });
          h.runAfterDelay(
              85,
              () -> {
                h.assertTrue(
                    g.db.get(key).count() == 20000 && g.db.rod(rod.id).xp == 2, "reativação");
                groups.clear();
                g.command(vip, "loja");
              });
          h.runAfterDelay(92, () -> vip.containerMenu.clicked(10, 0, ClickType.PICKUP, vip));
          h.runAfterDelay(98, () -> vip.containerMenu.clicked(11, 0, ClickType.PICKUP, vip));
          h.runAfterDelay(
              104,
              () -> {
                h.assertTrue(
                    g.db.get(key).count() == 0 && g.db.get(key).tokens >= 20000,
                    "venda após expiração");
                Fishing.LOG.info(
                    "VIP simulado • 19999/10000 em pausa, reativou 20000/20000, venda 0/10000");
                g.groups = old;
                g.command(vip, "parar");
                h.assertTrue(vip.fishing == null && g.casts.isEmpty(), "comando recolhe");
                vip.setXRot(-60);
                vip.gameMode.useItem(vip, level, vip.getMainHandItem(), hand);
                h.assertTrue(vip.fishing == null && g.casts.isEmpty(), "céu não inicia");
                // Cover the water immediately ahead so the native projectile cannot
                // overshoot the deck edge and actually land in water.
                level.setBlockAndUpdate(pos.offset(0,-1,1),
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                vip.setXRot(88);
              });
          h.runAfterDelay(110, () -> vip.gameMode.useItem(vip, level, vip.getMainHandItem(), hand));
          h.runAfterDelay(120, () -> {
            Fishing.LOG.info("PISO pos={} boia={} xp={} ativas={}",vip.position(),vip.fishing,g.db.rod(rod.id).xp,g.casts.size());
            h.assertTrue(vip.fishing == null && g.casts.isEmpty()
                && g.db.rod(rod.id).xp == 2, "chão sem captura");
            level.setBlockAndUpdate(pos.offset(0,-1,1),
                net.minecraft.world.level.block.Blocks.WATER.defaultBlockState());
            vip.setXRot(50);
            r.seconds = 90;
            vip.gameMode.useItem(vip, level, vip.getMainHandItem(), hand);
            var floating = g.casts.get(vip);
            h.assertTrue(floating != null, "novo arremesso");
            h.runAfterDelay(10, () -> checkBite(h, floating, 158));
            h.runAfterDelay(800, () -> {
              h.assertTrue(floating == vip.fishing && floating.landed() && !floating.isRemoved()
                  && floating.getHookedIn() == null && g.db.rod(rod.id).xp == 2
                  && g.db.get(key).count() == 0, "boia estável durante 800 ticks");
              h.assertTrue(floating.retrieve(vip.getMainHandItem()) == 0 && vip.fishing == null,
                  "recolhimento alternativo sem recompensa nem desgaste");
              Fishing.LOG.info("BOIA 800 ticks • estável, sem loot, sem XP, céu e chão recusados");
              h.runAfterDelay(4, () -> {
                h.assertTrue(g.casts.isEmpty() && g.sessions.isEmpty(), "sem sessão órfã");
                var demo = h.makeMockServerPlayerInLevel();
                demo.setPos(start);
                RodItems.give(g.db, demo);
                g.groups = uuid -> Set.of("bmc_vip_mare_v1");
                g.db.edit(demo.getUUID(), a -> {
                  a.basket.put("sardinha", 29);
                  a.basket.put("robalo", 5);
                  a.basket.put("dourado", 1);
                });
                for (String keyName : List.of("menu", "cesto")) {
                  var view = new Menus(g, demo).build(keyName);
                  h.assertTrue(view.title.contains("35 peixes")
                      && view.cards.getFirst().get("label").equals("35 peixes no cesto")
                      && view.cards.stream().anyMatch(card -> card.containsValue("Saldo: 0 fichas • Após vender: 45 fichas"))
                      && view.cards.stream().anyMatch(card -> card.containsValue("Total do cesto: 45 fichas")),
                      "total, saldo e valor separados");
                  snapshot(view, keyName);
                }
                var real = g.shop;
                g.rules = new Rules();
                g.shop = new Shop(g.db, g.rules, new Shop.Gateway() {
                  public boolean supports(String key) { return true; }
                  public java.util.concurrent.CompletableFuture<Shop.Result> send(UUID u, Account.Order order) {
                    throw new AssertionError("a prévia não deve comprar");
                  }
                }, Runnable::run);
                var locked = new Menus(g, demo).build("loja");
                h.assertTrue(!locked.actions.containsKey("slot_12") && !locked.actions.containsKey("slot_14")
                    && locked.cards.toString().contains("Faltam 300 fichas")
                    && locked.cards.toString().contains("Faltam 600 fichas"), "fichas insuficientes");
                h.assertTrue(locked.cards.stream().filter(c -> c.get("description").contains("§4Saldo insuficiente")).count() == 2
                    && !locked.actions.containsKey("slot_16"), "loja com aviso nas duas ofertas");
                snapshot(locked, "loja");
                var previewRod = RodItems.selected(g.db, demo);
                previewRod.xp = 35;
                var rodPage = new Menus(g, demo).build("vara");
                h.assertTrue(rodPage.cards.toString().contains("Nível 3")
                    && rodPage.cards.toString().contains("1, 5, 10, 15")
                    && rodPage.actions.keySet().equals(Set.of("back"))
                    && !rodPage.cards.toString().contains("cesto"), "nível, compras e saldo da vara");
                snapshot(rodPage, "vara");
                demo.getInventory().selected = 1;
                var empty = new Menus(g, demo).build("vara");
                h.assertTrue(empty.cards.toString().contains("Equipe a Vara")
                    && empty.actions.keySet().equals(Set.of("back")), "apenas instruções sem vara");
                snapshot(empty, "sem-vara");
                demo.getInventory().selected = 0;
                g.db.edit(demo.getUUID(), a -> a.tokens = 50);
                var partial = new Menus(g, demo).build("vara");
                h.assertTrue(partial.actions.keySet().equals(Set.of("back", "slot_11")),
                    "50 fichas só compram velocidade");
                snapshot(partial, "vara-parcial");
                g.db.edit(demo.getUUID(), a -> a.tokens = 300);
                var half = new Menus(g, demo).build("loja");
                h.assertTrue(half.actions.keySet().contains("slot_12") && !half.actions.containsKey("slot_14")
                    && half.cards.toString().contains("Faltam 300 fichas"), "saldo para Safári apenas");
                snapshot(half, "loja-parcial");
                g.db.edit(demo.getUUID(), a -> a.tokens = 900);
                var rich = new Menus(g, demo).build("loja");
                h.assertTrue(rich.actions.containsKey("slot_12") && rich.actions.containsKey("slot_14")
                    && rich.cards.toString().contains("Venda: 45 fichas")
                    && rich.cards.toString().contains("Saldo: 900 • Após vender: 945 fichas")
                    && g.db.get(demo.getUUID()).tokens == 900
                    && rich.cards.toString().contains("Pode comprar agora: 1"), "ofertas disponíveis");
                snapshot(rich, "loja-com-saldo");
                var funded = new Menus(g, demo).build("vara");
                h.assertTrue(funded.actions.keySet().containsAll(List.of("slot_11", "slot_12", "slot_13")),
                    "três melhorias disponíveis");
                snapshot(funded, "vara-com-saldo");
                g.shop = real;
                g.rules = r;
                g.groups = old;
                int[] visits = {0};
                cmd.getDispatcher().register(net.minecraft.commands.Commands.literal("warp")
                    .then(net.minecraft.commands.Commands.literal("pesca").executes(context -> {
                      if (context.getSource().getEntity() == demo) visits[0]++;
                      return 1;
                    })));
                cmd.performPrefixedCommand(demo.createCommandSourceStack(), "pesca");
                var travel = demo.containerMenu;
                h.assertTrue(travel instanceof ChestMenu && travel.getSlot(10).getItem()
                    .getHoverName().getString().equals("Ir ao píer de pesca"), "atalho para o píer");
                h.runAfterDelay(5, () -> {
                  travel.clicked(10, 0, ClickType.PICKUP, demo);
                  travel.clicked(10, 0, ClickType.PICKUP, demo);
                  h.assertTrue(visits[0] == 1 && demo.containerMenu == demo.inventoryMenu
                      && demo.fishing == null && g.casts.isEmpty() && g.sessions.isEmpty(),
                      "warp pesca como jogador uma vez, sem arremessar");
                  purchasesDuringCatches(h, demo);
                });
              });
            });
              });
        });
  }

  private void purchasesDuringCatches(GameTestHelper h, net.minecraft.server.level.ServerPlayer player) {
    var game = Fishing.live;
    var id = player.getUUID();
    var rod = RodItems.selected(game.db, player);
    var originalRules = game.rules;
    var originalShop = game.shop;
    game.rules = new Rules();
    game.shop = new Shop(game.db, game.rules, originalShop.gateway, Runnable::run);
    var session = new Session(rod.id);
    var rng = new Random(8);
    var keys = List.of("speed", "extra", "luck");
    long[] balances = {850, 785, 705};
    for (int i = 0; i < keys.size(); i++) {
      int index = i, slot = 11 + i;
      String key = keys.get(i);
      h.runAfterDelay(5 + 15 * i, () ->
          game.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pesca vara"));
      h.runAfterDelay(10 + 15 * i, () -> {
        var menu = player.containerMenu;
        h.assertTrue(menu instanceof ChestMenu, "menu de evolução");
        menu.clicked(slot, 0, ClickType.PICKUP, player);
        h.assertTrue(player.containerMenu != menu, "confirmação da melhoria " + key);
      });
      h.runAfterDelay(15 + 15 * i, () -> {
        var confirm = player.containerMenu;
        session.elapsed = game.db.rod(rod.id).period(game.rules) - 1;
        session.advance(game.db, game.rules, id, rng, 10000);
        confirm.clicked(11, 0, ClickType.PICKUP, player);
        confirm.clicked(11, 0, ClickType.PICKUP, player);
        var current = RodItems.selected(game.db, player);
        var name = player.containerMenu.getSlot(slot).getItem().getHoverName().getString();
        var disk = new Store(game.db.dir);
        Fishing.LOG.info("COMPRA {} XP={} saldo={} menu={} disco={}", key, current.xp,
            game.db.get(id).tokens, name, disk.rod(rod.id).levels);
        h.assertTrue(current.id.equals(rod.id) && current.seal.equals(rod.seal)
            && current.xp == 36 + index && current.level(key) == 1 && name.contains("1/4")
            && disk.rod(rod.id).levels.equals(current.levels) && disk.rod(rod.id).xp == current.xp
            && disk.get(id).tokens == balances[index] && game.db.get(id).tokens == balances[index],
            "uma confirmação após captura " + key);
      });
    }
    h.runAfterDelay(50, () -> {
      game.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "pesca vara");
      for (int slot = 11; slot <= 13; slot++)
        h.assertTrue(player.containerMenu.getSlot(slot).getItem().getHoverName().getString().contains("1/4"),
            "melhoria ao reabrir");
      game.rules = originalRules;
      game.shop = originalShop;
      h.succeed();
    });
  }

  private void snapshot(Menus.Page view, String key) {
    for (var card : view.cards) {
      if (card.get("label").length() > 96 || card.get("description").length() > 240
          || card.values().stream().anyMatch(value -> value.contains("\n") || value.contains("\r")))
        throw new AssertionError("Cartão incompatível com o celular: " + key);
    }
    Store.save(java.nio.file.Path.of("../build/" + key + ".json"),
        Map.of("title", view.title, "cards", view.cards, "actions", view.actions.keySet()));
  }

  // Development names only. Schedule one check at a time to avoid growing the
  // GameTest scheduler's map while it iterates the current tick's tasks.
  private void checkBite(GameTestHelper h, PortHook hook, int remaining) {
    try {
      var type = net.minecraft.world.entity.projectile.FishingHook.class;
      for (String name : List.of("nibble", "timeUntilLured", "timeUntilHooked", "biting")) {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        h.assertTrue(field.getType() == boolean.class ? !field.getBoolean(hook)
            : field.getInt(hook) == 0, "fisgada vanilla " + name);
      }
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
    if (remaining > 1) h.runAfterDelay(5, () -> checkBite(h, hook, remaining - 1));
  }
}
