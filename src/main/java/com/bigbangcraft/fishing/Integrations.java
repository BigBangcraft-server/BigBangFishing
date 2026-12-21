package com.bigbangcraft.fishing;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.server.MinecraftServer;

record Integrations(MinecraftServer server) implements Shop.Gateway {
  private Method safari() throws ReflectiveOperationException {
    return Class.forName("com.bigbangcraft.safari.SafariTickets")
        .getMethod("grant", MinecraftServer.class, UUID.class, UUID.class);
  }

  private Class<?> dungeon() throws ReflectiveOperationException {
    return Class.forName("com.bigbangcraft.dungeon.ExpeditionTickets");
  }

  private Method grantTicket() throws ReflectiveOperationException {
    return dungeon()
        .getMethod("grant", net.minecraft.server.level.ServerPlayer.class, UUID.class, int.class);
  }

  public boolean supports(String offer) {
    try {
      if (offer.equals("dungeon"))
        return grantTicket() != null
            && Boolean.TRUE.equals(dungeon().getMethod("available").invoke(null));
      if (offer.equals("safari")) return safari() != null;
      if (!offer.equals("money") || !Money.available()) return false;
      Class<?> manager =
          Class.forName("com.pedrodalben.bigbangessentials.economy.managers.EconomyManager");
      return Boolean.TRUE.equals(
          manager
              .getMethod("isDatabaseBacked")
              .invoke(manager.getMethod("getInstance").invoke(null)));
    } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
      return false;
    }
  }

  public CompletableFuture<Shop.Result> send(UUID id, Account.Order order) {
    if (order.offer().equals("money"))
      return Money.credit(id, Math.toIntExact(order.amount()), "bbf/" + order.receipt())
          .thenApply(r ->
              switch (r) {
                case CREDITED -> Shop.Result.OK;
                case REJECTED -> Shop.Result.REFUSED;
                case UNKNOWN -> Shop.Result.UNKNOWN;
              });
    try {
      if (!server.isSameThread()) return CompletableFuture.completedFuture(Shop.Result.UNKNOWN);
      Object result;
      if (order.offer().equals("dungeon")) {
        var player = server.getPlayerList().getPlayer(id);
        if (player == null) return CompletableFuture.completedFuture(Shop.Result.UNKNOWN);
        result =
            grantTicket().invoke(null, player, order.receipt(), Math.toIntExact(order.amount()));
      } else if (order.offer().equals("safari")) {
        // Each unit keeps the same receipt on retry. Preserve legacy single-ticket UUIDs.
        Method grant = safari();
        for (int i = 0; i < order.amount(); i++) {
          UUID receipt =
              i == 0
                  ? order.receipt()
                  : UUID.nameUUIDFromBytes(
                      (order.receipt() + "/" + i)
                          .getBytes(java.nio.charset.StandardCharsets.UTF_8));
          String status = String.valueOf(grant.invoke(null, server, id, receipt));
          if (!status.equals("GRANTED") && !status.equals("ALREADY_GRANTED"))
            return CompletableFuture.completedFuture(
                i == 0 && status.equals("RECEIPT_CONFLICT")
                    ? Shop.Result.REFUSED
                    : Shop.Result.UNKNOWN);
        }
        return CompletableFuture.completedFuture(Shop.Result.OK);
      } else return CompletableFuture.completedFuture(Shop.Result.UNKNOWN);
      return CompletableFuture.completedFuture(
          switch (String.valueOf(result)) {
            case "GRANTED", "ALREADY_GRANTED" -> Shop.Result.OK;
            case "FULL" -> Shop.Result.FULL;
            case "UNAVAILABLE", "RECEIPT_CONFLICT" -> Shop.Result.REFUSED;
            default -> Shop.Result.UNKNOWN;
          });
    } catch (ReflectiveOperationException error) {
      Fishing.LOG.warn("Entrega pendente {}", order.receipt(), error);
      return CompletableFuture.failedFuture(error);
    }
  }
}
