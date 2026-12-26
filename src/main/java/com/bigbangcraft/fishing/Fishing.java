package com.bigbangcraft.fishing;

import static net.minecraft.commands.Commands.literal;

import java.nio.file.*;
import java.util.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.storage.LevelResource;

public final class Fishing implements ModInitializer {
  static final String START = "Você iniciou a pesca automática.";
  static final String STOP = "Você parou a pesca automática.";
  static Fishing live;
  static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("bigbangfishing");
  final Map<ServerPlayer, PortHook> casts = new HashMap<>();
  final Map<ServerPlayer, Session> sessions = new HashMap<>();
  final Map<UUID, Integer> last = new HashMap<>();
  final Map<UUID, Integer> lastUse = new HashMap<>();
  final Random random = new Random();
  Rules rules;
  Store db;
  Shop shop;
  MinecraftServer server;
  final Path config = FabricLoader.getInstance().getConfigDir().resolve("bigbangfishing.json");

  private static final boolean PILOT = !"false".equals(FabricLoader.getInstance().getModContainer("bigbangfishing")
      .orElseThrow().getMetadata().getCustomValue("bigbangfishing:pilot").getAsString());
  private static final UUID pilot = readPilot();

  private static UUID readPilot() {
    if (!PILOT) return null;
    try {
      String text = Files.readString(FabricLoader.getInstance().getConfigDir()
          .resolve("bigbangfishing-pilot.txt")).trim();
      UUID id = UUID.fromString(text);
      if (id.toString().equals(text)) return id;
    } catch (java.io.IOException | IllegalArgumentException invalid) {
      LOG.warn("Erro na lista do piloto", invalid);
    }
    LOG.warn("Piloto bloqueado: UUID ausente ou inválido");
    return null;
  }

  static boolean admitted(ServerPlayer p) {
    return !PILOT || p.getUUID().equals(pilot);
  }

  public void onInitialize() {
    live = this;
    UseItemCallback.EVENT.register((player, level, hand) ->
        shortcut(player, hand)
            ? InteractionResultHolder.success(player.getItemInHand(hand))
            : InteractionResultHolder.pass(player.getItemInHand(hand)));
    UseBlockCallback.EVENT.register((player, level, hand, hit) ->
        shortcut(player, hand) ? InteractionResult.SUCCESS : InteractionResult.PASS);
    ServerLifecycleEvents.SERVER_STARTED.register(s -> {
      server = s;
      db = new Store(s.getWorldPath(LevelResource.ROOT).resolve("bigbangfishing"));
      try {
        reload();
      } catch (RuntimeException e) {
        LOG.error("Pesca indisponível", e);
      }
    });
    ServerLifecycleEvents.SERVER_STOPPING.register(s -> clearCasts(false));
    ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
      sessions.clear();
      last.clear();
      lastUse.clear();
      rules = null;
    });
    ServerPlayConnectionEvents.DISCONNECT.register((handler, s) -> {
      ServerPlayer p = handler.player;
      stop(p, false);
      last.remove(p.getUUID());
      lastUse.remove(p.getUUID());
      db.release(p.getUUID());
    });
    ServerLivingEntityEvents.AFTER_DEATH.register((e, source) -> {
      if (e instanceof ServerPlayer p) stop(p, true);
    });
    ServerTickEvents.END_SERVER_TICK.register(s -> tick());
    CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
      var root =
          literal("pesca").requires(s -> !PILOT || s.getEntity() instanceof ServerPlayer p && admitted(p)).executes(c -> command(c.getSource().getPlayerOrException(), "menu"));
      for (String name :
          List.of("iniciar", "parar", "cesto", "loja", "vara", "estado", "pegar", "recarregar"))
        root.then(literal(name).executes(c -> command(c.getSource().getPlayerOrException(), name)));
      dispatcher.register(root);
    });
  }

  boolean shortcut(net.minecraft.world.entity.player.Player player, InteractionHand hand) {
    if (hand != InteractionHand.MAIN_HAND
        || !(player instanceof ServerPlayer p)
        || !admitted(p)
        || !p.isAlive()
        || p.isSpectator()) return false;
    if (!RodItems.marked(p.getMainHandItem())) return false;
    boolean menu = p.isShiftKeyDown();
    // Keep an existing vanilla hook retrievable, including when entering the pier.
    if (!menu && !casts.containsKey(p) && (rules == null || !inside(p) || p.fishing != null)) return false;
    try {
      if (!menu) {
        // A block interaction and the item use can arrive together for the same click.
        int now = server.getTickCount();
        if (now - lastUse.getOrDefault(p.getUUID(), now - 4) < 4) return true;
        lastUse.put(p.getUUID(), now);
        if (casts.containsKey(p)) toggle(p, false);
        else if (allowed(p, "usar", 0)) {
          toggle(p, true);
          var hook = casts.get(p);
          if (hook != null && !PILOT && !p.isCreative() && !p.hasPermissions(2))
            hook.manualAt = System.currentTimeMillis();
        }
        else tell(p, "Sem permissão.");
        return true;
      }
      if (RodItems.selected(db, p) == null) {
        if (ready(p)) tell(p, "Vara sem registro válido. Use /pesca pegar.");
      } else command(p, "vara");
    } catch (RuntimeException ex) {
      failure(p, ex);
    }
    return true;
  }

  java.util.function.BiConsumer<ServerPlayer, String> actionBar =
      (p, msg) -> p.displayClientMessage(bar(msg, msg.startsWith("Pescando.") ? db.get(p.getUUID()).count() : 0), true);

  static Component bar(String msg, int count) {
    if (msg.startsWith("Pescando.")) {
      return Component.literal("Pescando").withColor(Menus.AQUA)
          .append(Component.literal(msg.substring("Pescando".length())).withColor(Menus.GOLD))
          .append(Component.literal("   •   ").withColor(0x94ACBC))
          .append(Component.literal(Menus.fishCount(count)).withColor(0xFFFFFF));
    }
    int color = msg.equals(Session.FULL) ? Menus.GOLD : msg.equals(STOP) ? Menus.CORAL : Menus.GREEN;
    return Component.literal(msg).withColor(color);
  }

  void notifyPlayer(ServerPlayer p, String msg) {
    if (!p.hasDisconnected()) actionBar.accept(p, msg);
  }

  boolean available(ServerPlayer p, Rod rod) {
    return casts.entrySet().stream()
        .noneMatch(e -> e.getKey() != p && e.getValue().serial.equals(rod.id));
  }

  java.util.function.Function<UUID, Set<String>> groups = BasketLimits::current;

  int capacity(UUID id) {
    return db.get(id).capacity(rules, groups.apply(id));
  }

  void reload() {
    Rules next = Rules.load(config);
    next.validate();
    if (Files.notExists(config)) Store.save(config, next);
    if (shop != null && !shop.busy.isEmpty())
      throw new IllegalStateException("Há entregas em curso");
    rules = next;
    shop = new Shop(db, rules, new Integrations(server), server);
    clearCasts(true);
    LOG.info("Área de pesca {}", rules.area);
  }

  static void tell(ServerPlayer p, String text) {
    p.sendSystemMessage(Component.literal(text));
  }

  static boolean allowed(ServerPlayer p, String node, int level) {
    if (!admitted(p)) return false;
    try {
      var api = Class.forName("me.lucko.fabric.api.permissions.v0.Permissions");
      return (boolean)
          api.getMethod("check", Entity.class, String.class, int.class)
              .invoke(null, p, "bigbangfishing." + node, level);
    } catch (ClassNotFoundException absent) {
      return p.hasPermissions(level);
    } catch (ReflectiveOperationException | LinkageError error) {
      return false;
    }
  }

  boolean inside(ServerPlayer p) {
    var pos = p.blockPosition();
    return rules.area.contains(
        p.level().dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ());
  }

  String reason(ServerPlayer p) {
    if (!p.isAlive() || p.isSpectator() || p.hasDisconnected()) return "Jogador indisponível.";
    if (!rules.area.enabled()) return "Píer desativado.";
    if (!inside(p)) return "Fora do píer.";
    var hook = casts.get(p);
    if (hook != null && (hook.isRemoved() || hook.level() != p.level()
        || p.fishing != hook || p.distanceToSqr(hook) > 1024)) return "Arremesso encerrado.";
    if (hook == null && p.fishing != null) return "Recolha o anzol.";
    Rod current = RodItems.selected(db, p);
    if (hook != null && (current == null || !hook.serial.equals(current.id)))
      return "Trocou de vara.";
    if (current == null) return "Segure a Vara do Porto dos Sinos. Use /pesca pegar.";
    return "";
  }

  void clearCasts(boolean notify) {
    for (var p : List.copyOf(casts.keySet())) stop(p, notify);
  }

  void stop(ServerPlayer p, boolean notify) {
    var hook = casts.remove(p);
    if (hook != null && !hook.isRemoved()) hook.discard();
    if (sessions.remove(p) != null && notify) notifyPlayer(p, STOP);
  }

  void toggle(ServerPlayer p, boolean start) {
    if (!start) {
      stop(p, true);
      return;
    }
    String why = reason(p);
    if (!why.isEmpty()) {
      tell(p, why);
      return;
    }
    if (casts.containsKey(p)) {
      tell(p, status(p));
      return;
    }
    var rod = RodItems.selected(db, p);
    if (!available(p, rod)) {
      tell(p, "Vara em uso.");
      return;
    }
    if (p.getXRot() < 0) {
      tell(p, "Mire na água do píer.");
      return;
    }
    var hook = new PortHook(p, rod.id);
    try {
      if (!p.serverLevel().addFreshEntity(hook)) {
        tell(p, "Arremesso indisponível.");
        return;
      }
      casts.put(p, hook);
    } finally {
      if (casts.get(p) != hook) hook.discard();
    }
  }

  void begin(ServerPlayer p) {
    var rod = RodItems.selected(db, p);
    RodItems.activate(db, p, rod);
    var session = new Session(rod.id);
    sessions.put(p, session);
    var cast = casts.get(p);
    if (cast != null) session.manualAt = cast.manualAt;
    var a = db.get(p.getUUID());
    session.full = a.count() >= capacity(p.getUUID());
    notifyPlayer(p, session.full ? Session.FULL : START);
  }

  String status(ServerPlayer p) {
    Account a = db.get(p.getUUID());
    var session = sessions.get(p);
    if (a.pending != null) return "Reserva pendente " + a.pending.receipt();
    if (session == null && casts.containsKey(p)) return "Aguardando a boia na água.";
    if (session == null) return "Parada. " + reason(p);
    if (a.count() >= capacity(p.getUUID())) return "Pausa • cesto cheio";
    return "Pescando • " + session.elapsed + "/" + db.rod(session.rodId).period(rules) + " s";
  }

  void tick() {
    boolean second = server.getTickCount() % 20 == 0;
    for (var p : List.copyOf(casts.keySet())) {
      try {
        var hook = casts.get(p);
        if (!reason(p).isEmpty() || (second && !allowed(p, "usar", 0))) {
          stop(p, true);
          continue;
        }
        if (!hook.landed()) continue;
        var session = sessions.get(p);
        if (session == null) {
          if (allowed(p, "usar", 0)) begin(p);
          else stop(p, false);
          continue;
        }
        if (++session.ticks == 20) {
          session.ticks = 0;
          String msg = session.advance(db, rules, p.getUUID(), random, capacity(p.getUUID()));
          var catchResult = session.takeCatch();
          if (catchResult != null && !p.isCreative() && !p.hasPermissions(2))
            FishingRanks.publish(server, p.getUUID(), catchResult);
          if (!msg.isEmpty()) {
            session.indicator = 0;
            notifyPlayer(p, msg);
            continue;
          }
        }
        if (session.full || db.get(p.getUUID()).pending != null) continue;
        int frame = ++session.indicator;
        if (frame >= 50 && frame % 10 == 0)
          notifyPlayer(p, "Pescando" + ".".repeat(1 + (frame / 10 - 5) % 3));
      } catch (RuntimeException error) {
        stop(p, true);
        failure(p, error);
      }
    }
  }

  void failure(ServerPlayer p, RuntimeException e) {
    LOG.error("Pesca " + p.getUUID(), e);
    tell(p, "Falha na pesca. Consulte a administração e o registro do servidor.");
  }

  boolean ready(ServerPlayer p) {
    int now = server.getTickCount();
    if (now - last.getOrDefault(p.getUUID(), now - 10) < 4) return false;
    last.put(p.getUUID(), now);
    return true;
  }

  int command(ServerPlayer p, String action) {
    if (!admitted(p)) return 0;
    try {
      if (action.equals("parar")) {
        if (casts.containsKey(p)) toggle(p, false);
        return 1;
      }
      boolean admin = action.equals("recarregar");
      if (!ready(p)) return 0;
      if (!allowed(p, admin ? "admin" : "usar", admin ? 2 : 0)) {
        tell(p, "Sem permissão.");
        return 0;
      }
      if (admin) {
        reload();
        tell(
            p,
            "Área "
                + rules.area
                + " • dinheiro "
                + shop.open("money")
                + " • Safári "
                + shop.open("safari")
                + " • Dungeon "
                + shop.open("dungeon")
                + " • "
                + rules.catalog().size()
                + " ofertas • cesto "
                + capacity(p.getUUID()));
        return 1;
      }
      if (rules == null) {
        tell(p, "Configuração indisponível.");
        return 0;
      }
      switch (action) {
        case "pegar" -> tell(p, RodItems.give(db, p));
        case "iniciar" -> toggle(p, true);
        case "estado" ->
            tell(
                p,
                status(p)
                    + " • "
                    + db.get(p.getUUID()).count()
                    + "/"
                    + capacity(p.getUUID())
                    + " peixes");
        default -> new Menus(this, p).open(action);
      }
      return 1;
    } catch (RuntimeException e) {
      failure(p, e);
      return 0;
    }
  }
}
