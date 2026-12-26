package com.bigbangcraft.fishing;

import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

/** Only called in the isolated run-shop-lab. No provider data is fabricated. */
final class ShopLab {
  static int tickets(Fishing g, UUID id) {
    var file = g.db.dir.resolveSibling("bigbangsafari").resolve("safari.sqlite");
    try (var c =
            DriverManager.getConnection("jdbc:sqlite:file:" + file.toAbsolutePath() + "?mode=ro");
        var q = c.prepareStatement("SELECT count(*) FROM tickets WHERE player=? AND run IS NULL")) {
      q.setString(1, id.toString());
      try (var rs = q.executeQuery()) {
        rs.next();
        return rs.getInt(1);
      }
    } catch (SQLException ex) {
      throw new IllegalStateException(ex);
    }
  }

  static void click(ServerPlayer p, int slot) {
    var menu = p.containerMenu;
    menu.clicked(slot, 0, ClickType.PICKUP, p);
    menu.clicked(slot, 0, ClickType.PICKUP, p);
  }

  static void run(GameTestHelper h) {
    var g = Fishing.live;
    var checkpoint = g.db.dir.resolve("shop-lab-restart.json");
    var previous = Store.read(checkpoint, UUID.class, null);
    if (previous != null && g.db.get(previous).pending != null) {
      var profile = new com.mojang.authlib.GameProfile(previous, "test-mock-player");
      var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
      var returning = new ServerPlayer(g.server, h.getLevel(), profile, cookie.clientInformation());
      var connection =
          new net.minecraft.network.Connection(
              net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
      new io.netty.channel.embedded.EmbeddedChannel(connection);
      g.server.getPlayerList().placeNewPlayer(connection, returning, cookie);
      var item =
          BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(Rules.TICKET)).orElseThrow();
      var receipt = g.db.get(previous).pending.receipt();
      h.runAfterDelay(
          10,
          () -> {
            h.assertTrue(
                returning.getInventory().countItem(item) == 1 && g.db.get(previous).tokens == 688,
                "inventário e reserva restaurados");
            g.server
                .getCommands()
                .performPrefixedCommand(returning.createCommandSourceStack(), "pesca loja");
          });
      h.runAfterDelay(16, () -> click(returning, 13));
      h.runAfterDelay(
          23,
          () -> {
            var a = g.db.get(previous);
            h.assertTrue(
                a.pending == null
                    && a.lastReceipt.equals(receipt)
                    && a.tokens == 611
                    && a.expeditionTickets == 3,
                "baixa única após reinício");
            h.assertTrue(
                returning.getInventory().countItem(item) == 1 && tickets(g, previous) == 2,
                "sem nova emissão");
            Fishing.LOG.info(
                "LOJA RESTART OK • recibo={} Safári=2 Dungeon=3 fichas=611 inventário=1", receipt);
            h.succeed();
          });
      return;
    }
    var p = h.makeMockServerPlayerInLevel();
    var id = p.getUUID();
    var inv = p.getInventory();
    var cmd = g.server.getCommands();
    var ticket =
        BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(Rules.TICKET)).orElseThrow();
    h.assertTrue(ticket.getDefaultInstance().getMaxStackSize() == 1, "oficial unitário");
    var r = new Rules();
    r.dungeonDaily = r.safariDaily = 3;
    r.capacity = 11000;
    r.offers =
        List.of(
            new Rules.Offer("pesca_safari", true, "safari", null, 2, 101),
            new Rules.Offer("bilhete", true, "item", Rules.TICKET, 2, 211),
            new Rules.Offer("unitario", true, "item", Rules.TICKET, 1, 77));
    var first = h.makeMockServerPlayerInLevel();
    var buyer = first.getUUID();
    g.db.edit(buyer, n -> n.tokens = 312);
    RodItems.give(g.db, first);
    var active = RodItems.selected(g.db, first);
    Runnable catchFish = () -> {
      var session = new Session(active.id);
      session.elapsed = g.db.rod(active.id).period(g.rules) - 1;
      session.advance(g.db, g.rules, buyer, new Random(17), 11000);
    };
    h.runAfterDelay(14, () -> cmd.performPrefixedCommand(first.createCommandSourceStack(), "pesca loja"));
    h.runAfterDelay(20, () -> { catchFish.run(); click(first, 14); });
    h.runAfterDelay(26, () -> { catchFish.run(); click(first, 11); });
    h.runAfterDelay(32, () -> {
      h.assertTrue(first.getInventory().countItem(ticket) == 2 && g.db.get(buyer).tokens == 101
          && g.db.get(buyer).pending == null, "primeira compra Dungeon durante captura");
      cmd.performPrefixedCommand(first.createCommandSourceStack(), "pesca loja");
    });
    h.runAfterDelay(38, () -> click(first, 12));
    h.runAfterDelay(44, () -> { catchFish.run(); click(first, 11); });
    h.runAfterDelay(50, () -> {
      var state = new Store(g.db.dir).get(buyer);
      h.assertTrue(state.tokens == 0 && state.catchCycles == 3 && state.pending == null
          && state.tickets == 2 && state.expeditionTickets == 2 && tickets(g, buyer) == 2
          && first.getInventory().countItem(ticket) == 2, "entregas únicas durante capturas");
      cmd.performPrefixedCommand(first.createCommandSourceStack(), "pesca loja");
      Fishing.LOG.info("LOJA PRIMEIRA OK • 3 ciclos, 312 → 101 → 0, Dungeon 2, Safári 2");
    });
    h.runAfterDelay(56, () -> {
      var menu = first.containerMenu;
      click(first, 15);
      h.assertTrue(menu == first.containerMenu && g.db.get(buyer).pending == null
          && g.db.get(buyer).tokens == 0 && first.getInventory().countItem(ticket) == 2,
          "oferta unitária sem saldo não reserva nem emite");
    });
    var before = g.rules;
    g.server
        .getPlayerList()
        .getOps()
        .add(new net.minecraft.server.players.ServerOpListEntry(p.getGameProfile(), 4, false));
    g.db.edit(id, n -> n.tokens = 1000);
    h.runAfterDelay(
        8,
        () -> {
          Store.save(g.config, r);
          cmd.performPrefixedCommand(p.createCommandSourceStack(), "pesca recarregar");
          h.assertTrue(
              before != g.rules && g.capacity(id) == 11000 && g.rules.catalog().size() == 3,
              "reload de teto e pacotes");
          h.assertTrue(g.shop.open("safari") && g.shop.open("dungeon"), "APIs instaladas");
          Fishing.LOG.info(
              "LOJA real • ticket={} Safári={} teto={}", ticket, tickets(g, id), g.capacity(id));
          for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.STONE, 64));
          inv.setItem(34, ItemStack.EMPTY);
          inv.setItem(35, ItemStack.EMPTY);
        });
    h.runAfterDelay(
        14,
        () -> {
          // Joining mods may deliver a starter item after the inventory setup.
          inv.setItem(34, ItemStack.EMPTY);
          inv.setItem(35, ItemStack.EMPTY);
          var cards = new Menus(g, p).build("loja").cards;
          Fishing.LOG.info("LOJA celular • {}", cards);
          for (var label : List.of("2 Ingressos de Safári", "2 Ingressos de Dungeon", "1 Ingresso de Dungeon")) {
            h.assertTrue(cards.stream().anyMatch(card -> card.get("label").equals("Comprar " + label)
                && card.get("description").contains(label)), "celular: " + label);
          }
          cmd.performPrefixedCommand(p.createCommandSourceStack(), "pesca loja");
          h.assertTrue(p.containerMenu instanceof ChestMenu, "menu");
          h.assertTrue(
              p.containerMenu.getSlot(15).getItem().getHoverName().getString().contains("1 Ingresso de Dungeon"),
              "nova oferta");
        });
    h.runAfterDelay(20, () -> {
      var menu = p.containerMenu;
      click(p, 14);
      h.assertTrue(menu != p.containerMenu, "confirmação aberta com duas vagas");
      inv.setItem(34, new ItemStack(Items.STONE, 64));
      inv.setItem(35, new ItemStack(Items.STONE, 64));
    });
    h.runAfterDelay(26, () -> click(p, 11));
    h.runAfterDelay(
        32,
        () -> {
          var a = g.db.get(id);
          h.assertTrue(
              a.tokens == 1000 && a.pending == null && inv.countItem(ticket) == 0,
              "lote recusado sem cobrança nem entrega parcial");
          Fishing.LOG.info(
              "LOJA inventário cheio ao confirmar lote de 2 • fichas={} itens={}", a.tokens, inv.countItem(ticket));
          inv.setItem(35, new ItemStack(Items.STONE, 64));
          // Drop the first successful response of each service, after the real provider commits.
          var live = g.shop.gateway;
          var lost = new HashSet<String>();
          g.shop =
              new Shop(
                  g.db,
                  g.rules,
                  new Shop.Gateway() {
                    public boolean supports(String kind) {
                      return live.supports(kind);
                    }

                    public CompletableFuture<Shop.Result> send(UUID owner, Account.Order o) {
                      return live.send(owner, o)
                          .thenApply(result -> {
                            Fishing.LOG.info(
                                "LOJA API {} {} x{} -> {}",
                                o.offer(),
                                o.receipt(),
                                o.amount(),
                                result);
                            if (owner.equals(id) && result == Shop.Result.OK && lost.add(o.offer() + o.amount()))
                              return Shop.Result.UNKNOWN;
                            return result;
                          });
                    }
                  },
                  g.server);
          cmd.performPrefixedCommand(p.createCommandSourceStack(), "pesca loja");
        });
    h.runAfterDelay(38, () -> click(p, 12));
    h.runAfterDelay(44, () -> click(p, 11));
    h.runAfterDelay(
        50,
        () -> {
          var a = g.db.get(id);
          h.assertTrue(
              a.tokens == 1000 && a.pending != null && tickets(g, id) == 2,
              "Safári virtual entregue com resposta perdida");
          g.db.release(id);
          click(p, 13);
        });
    h.runAfterDelay(
        56,
        () -> {
          var a = g.db.get(id);
          h.assertTrue(
              a.tokens == 899 && a.pending == null && a.tickets == 2 && tickets(g, id) == 2,
              "Safári confirmado uma vez");
          inv.setItem(34, ItemStack.EMPTY);
          inv.setItem(35, ItemStack.EMPTY);
          cmd.performPrefixedCommand(p.createCommandSourceStack(), "pesca loja");
        });
    h.runAfterDelay(62, () -> click(p, 14));
    h.runAfterDelay(68, () -> click(p, 11));
    h.runAfterDelay(
        74,
        () -> {
          var a = g.db.get(id);
          h.assertTrue(
              a.pending != null && a.tokens == 899 && inv.countItem(ticket) == 2,
              "ticket entregue com resposta perdida");
          g.db.release(id);
          click(p, 13);
        });
    h.runAfterDelay(
        80,
        () -> {
          var a = g.db.get(id);
          h.assertTrue(
              a.tokens == 688
                  && a.expeditionTickets == 2
                  && a.pending == null
                  && inv.countItem(ticket) == 2,
              "2 tickets, um débito");
          first.closeContainer();
          var bag = first.getInventory();
          for (int slot = 0; slot < 36; slot++) {
            if (!bag.getItem(slot).is(ticket)) continue;
            var held = bag.getItem(bag.selected);
            bag.setItem(bag.selected, bag.getItem(slot));
            bag.setItem(slot, held);
            break;
          }
          try {
            var api = Class.forName("com.bigbangcraft.dungeon.DungeonApi");
            var redeem = api.getMethod("redeemTicket", ServerPlayer.class, String.class);
            h.assertTrue(!(boolean) redeem.invoke(null, first, "inexistente")
                && bag.countItem(ticket) == 2, "mapa inválido preserva ingresso");
            h.assertTrue((boolean) redeem.invoke(null, first, "farol")
                && bag.countItem(ticket) == 1 && tickets(g, buyer) == 2, "chave sem gastar Safári");
            Fishing.LOG.info("LOJA troca confirmada • {}", first.getMainHandItem().getHoverName().getString());
          } catch (ReflectiveOperationException error) {
            throw new IllegalStateException(error);
          }
          // No receipt may be reissued even if the item is no longer in the inventory.
          inv.setItem(34, ItemStack.EMPTY);
          inv.setItem(35, ItemStack.EMPTY);
          var replay = new Account.Order(a.lastReceipt, "dungeon", 2, 211, Shop.today());
          h.assertTrue(
              g.shop.gateway.send(id, replay).join() == Shop.Result.OK
                  && inv.countItem(ticket) == 0,
              "replay após retirada");
          cmd.performPrefixedCommand(p.createCommandSourceStack(), "pesca loja");
        });
    h.runAfterDelay(86, () -> click(p, 15));
    h.runAfterDelay(92, () -> click(p, 11));
    h.runAfterDelay(
        98,
        () -> {
          var a = g.db.get(id);
          h.assertTrue(
              a.pending != null
                  && a.tokens == 688
                  && inv.countItem(ticket) == 1
                  && a.expeditionTickets == 2,
              "perda de resposta antes do reinício");
          Store.save(checkpoint, id);
          Fishing.LOG.info(
              "LOJA antes do reinício • Safári={} Dungeon liquidado={} saldo={} último item={}",
              tickets(g, id),
              a.expeditionTickets,
              a.tokens,
              inv.countItem(ticket));
          var defaults = new Rules();
          defaults.validate();
          Store.save(g.config, defaults);
          cmd.performPrefixedCommand(p.createCommandSourceStack(), "pesca recarregar");
          g.server.getPlayerList().deop(p.getGameProfile());
          h.succeed();
        });
  }
}
