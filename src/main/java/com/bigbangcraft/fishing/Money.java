package com.bigbangcraft.fishing;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.LoggerFactory;

final class Money {
  private static final String SOURCE = "bigbangfishing";
  private static final Api API = resolve();

  enum Result {
    CREDITED,
    REJECTED,
    UNKNOWN
  }

  private record Api(
      Method deposit,
      Method id,
      Method player,
      Method amount,
      Method status,
      Method before,
      Method after,
      Method key,
      Method currency,
      Method source,
      Method reference) {}

  record Receipt(
      UUID id,
      UUID player,
      BigDecimal amount,
      String status,
      BigDecimal before,
      BigDecimal after,
      String key,
      String currency,
      String source,
      String reference) {
    Result verify(UUID owner, BigDecimal coins, String expectedKey) {
      if (id == null
          || !owner.equals(player)
          || !expectedKey.equals(key)
          || !"money".equals(currency)
          || !SOURCE.equals(source)
          || !expectedKey.equals(reference)
          || amount == null
          || coins.compareTo(amount) != 0
          || before == null
          || after == null) return Result.UNKNOWN;
      int difference = after.subtract(before).compareTo(coins);
      if ("COMPLETED".equals(status) && difference == 0) return Result.CREDITED;
      return "REJECTED".equals(status) && after.compareTo(before) == 0
          ? Result.REJECTED
          : Result.UNKNOWN;
    }
  }

  private Money() {}

  static boolean available() {
    return API != null;
  }

  static CompletableFuture<Result> credit(UUID player, int coins, String key) {
    if (API == null) return CompletableFuture.completedFuture(Result.UNKNOWN);
    var amount = BigDecimal.valueOf(coins);
    try {
      var future =
          (CompletableFuture<?>)
              API.deposit.invoke(
                  null,
                  player,
                  amount,
                  key,
                  "Venda de pesca",
                  Map.of("source", SOURCE, "reference", key));
      return future.thenApply(raw -> read(raw, player, amount, key));
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      log(error);
      return CompletableFuture.completedFuture(Result.UNKNOWN);
    }
  }

  private static Result read(Object value, UUID player, BigDecimal amount, String key) {
    if (value == null) return Result.UNKNOWN;
    try {
      return new Receipt(
              (UUID) API.id.invoke(value),
              (UUID) API.player.invoke(value),
              (BigDecimal) API.amount.invoke(value),
              String.valueOf(API.status.invoke(value)),
              (BigDecimal) API.before.invoke(value),
              (BigDecimal) API.after.invoke(value),
              (String) API.key.invoke(value),
              (String) API.currency.invoke(value),
              (String) API.source.invoke(value),
              (String) API.reference.invoke(value))
          .verify(player, amount, key);
    } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
      log(error);
      return Result.UNKNOWN;
    }
  }

  private static Api resolve() {
    if (!FabricLoader.getInstance().isModLoaded("bigbangessentials")) return null;
    try {
      var loader = Money.class.getClassLoader();
      var economy =
          Class.forName("com.pedrodalben.bigbangessentials.api.EconomyAPI", false, loader);
      var receipt =
          Class.forName(
              "com.pedrodalben.bigbangessentials.api.economy.EconomyOperationReceipt",
              false,
              loader);
      return new Api(
          economy.getMethod(
              "depositAsync", UUID.class, BigDecimal.class, String.class, String.class, Map.class),
          receipt.getMethod("id"),
          receipt.getMethod("playerId"),
          receipt.getMethod("amount"),
          receipt.getMethod("status"),
          receipt.getMethod("balanceBefore"),
          receipt.getMethod("balanceAfter"),
          receipt.getMethod("idempotencyKey"),
          receipt.getMethod("currency"),
          receipt.getMethod("sourceModule"),
          receipt.getMethod("externalReference"));
    } catch (ReflectiveOperationException | LinkageError unavailable) {
      log(unavailable);
      return null;
    }
  }

  private static void log(Throwable error) {
    LoggerFactory.getLogger("bigbangfishing").debug("Could not credit the fishing sale", error);
  }
}
