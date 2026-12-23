package com.bigbangcraft.fishing;

import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;

final class Store {
  static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
  final Path dir;
  private final Map<UUID, Account> cache = new HashMap<>();

  Store(Path dir) {
    this.dir = dir;
    pending = dir.resolve("commit.json");
    replay(read(pending, Commit.class, null));
  }

  private final Path pending;
  private boolean blocked;
  private final Map<UUID, Rod> rods =
      new LinkedHashMap<>(128, 0.75f, true) {
        protected boolean removeEldestEntry(Map.Entry<UUID, Rod> e) {
          return size() > 1024;
        }
      };

  record Commit(UUID player, Account account, Rod rod) {}

  private void replay(Commit c) {
    if (c == null) return;
    blocked = true;
    save(dir.resolve(c.player() + ".json"), c.account());
    save(rodPath(c.rod().id), c.rod());
    try {
      Files.delete(pending);
      try (var channel = java.nio.channels.FileChannel.open(dir, StandardOpenOption.READ)) {
        channel.force(true);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    cache.put(c.player(), c.account());
    rods.put(c.rod().id, c.rod());
    blocked = false;
  }

  private void check() {
    if (blocked)
      throw new IllegalStateException("Gravação interrompida. Reinicie para reaplicar o diário.");
  }

  private Path rodPath(UUID id) {
    return dir.resolve("rods").resolve(id + ".json");
  }

  Rod rod(UUID id) {
    check();
    if (id == null) return null;
    return rods.computeIfAbsent(
        id,
        k -> {
          Rod r = read(rodPath(k), Rod.class, null);
          if (r != null
              && (!k.equals(r.id)
                  || r.seal == null
                  || r.xp < 0
                  || r.revision < 1
                  || r.levels == null
                  || r.levels.values().stream().anyMatch(v -> v < 0 || v > 20)))
            throw new IllegalStateException("Registro inválido " + k);
          return r;
        });
  }

  Rod createRod() {
    check();
    var r = new Rod();
    do {
      r.id = UUID.randomUUID();
    } while (Files.exists(rodPath(r.id)));
    r.seal = UUID.randomUUID();
    r.revision = 1;
    save(rodPath(r.id), r);
    rods.put(r.id, r);
    return r;
  }

  private Rod updated(Rod expected) {
    Rod current = rod(expected.id);
    if (current == null
        || current.revision != expected.revision
        || !current.seal.equals(expected.seal)) throw new IllegalStateException("Vara mudou");
    Rod next = JSON.fromJson(JSON.toJson(current), Rod.class);
    next.revision = Math.incrementExact(next.revision);
    return next;
  }

  void rotate(Rod expected, UUID seal) {
    Rod next = updated(expected);
    next.seal = seal;
    save(rodPath(next.id), next);
    rods.put(next.id, next);
  }

  // The durable redo record is the commit point for catches and upgrades.
  void pair(UUID id, Rod expected, java.util.function.BiConsumer<Account, Rod> change) {
    Rod next = updated(expected);
    Account a = JSON.fromJson(JSON.toJson(get(id)), Account.class);
    change.accept(a, next);
    a.revision = Math.incrementExact(a.revision);
    Commit c = new Commit(id, a, next);
    save(pending, c);
    replay(c);
  }

  static void save(Path file, Object data) {
    try {
      Files.createDirectories(file.getParent());
      Path temp = file.resolveSibling(file.getFileName() + ".tmp");
      Files.writeString(
          temp,
          JSON.toJson(data),
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.SYNC);
      Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
      try (var channel =
          java.nio.channels.FileChannel.open(file.getParent(), StandardOpenOption.READ)) {
        channel.force(true);
      } catch (IOException error) {
        org.slf4j.LoggerFactory.getLogger("bigbangfishing")
            .warn("Sincronização do diretório", error);
      }
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  static <T> T read(Path file, Class<T> type, T initial) {
    try {
      return Objects.requireNonNull(JSON.fromJson(Files.readString(file), type));
    } catch (NoSuchFileException missing) {
      return initial;
    } catch (IOException ex) {
      throw new UncheckedIOException(ex);
    }
  }

  Account get(UUID id) {
    check();
    return cache.computeIfAbsent(
        id,
        k -> {
          Path file = dir.resolve(k + ".json");
          JsonObject raw = read(file, JsonObject.class, new JsonObject());
          if (raw.size() == 0 && Files.notExists(file)) return new Account();
          for (String field :
              List.of("revision", "tokens", "basket", "levels", "day", "paid", "tickets")) {
            if (!raw.has(field) || raw.get(field).isJsonNull())
              throw new IllegalStateException("Conta incompleta " + file);
          }
          Account a = JSON.fromJson(raw, Account.class);
          if (a.revision < 1 || a.catchCycles < 0 || a.catchCycles > a.revision
              || (a.xp != null && a.xp < 0)
              || a.tokens < 0
              || a.paid < 0
              || a.tickets < 0
              || a.expeditionTickets < 0
              || a.basket.values().stream().anyMatch(v -> v < 0 || v > 1002000)
              || a.levels.values().stream().anyMatch(v -> v < 0 || v > 20))
            throw new IllegalStateException("Conta inválida " + file);
          if (a.pending != null) {
            var order = a.pending;
            if (order.receipt() == null
                || order.date() == null
                || order.amount() < 1
                || order.cost() < 0
                || order.cost() > a.tokens
                || !(order.offer().equals("money")
                        && order.cost() == 0
                        && order.amount() <= Integer.MAX_VALUE
                        && a.count() > 0
                    || (order.offer().equals("safari") || order.offer().equals("dungeon"))
                        && order.cost() > 0
                        && order.amount() <= 36))
              throw new IllegalStateException("Reserva inválida " + file);
          }
          return a;
        });
  }

  void release(UUID id) {
    cache.remove(id);
  }

  // Single server thread. Never mutate the published snapshot.
  void edit(UUID id, Consumer<Account> change) {
    Account next = JSON.fromJson(JSON.toJson(get(id)), Account.class);
    change.accept(next);
    next.revision = Math.incrementExact(next.revision);
    save(dir.resolve(id + ".json"), next);
    cache.put(id, next);
  }
}
