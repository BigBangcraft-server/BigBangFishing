package com.bigbangcraft.fishing;

import java.lang.reflect.Method;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executor;

final class FishingRanks {
  private static final Method SUBMIT = lookup();

  private static Method lookup() {
    try {
      return Class.forName("com.bigbangcraft.leaderboards.Leaderboards", false,
              FishingRanks.class.getClassLoader())
          .getMethod("submit", String.class, String.class, String.class, UUID.class,
              long.class, long.class, String.class);
    } catch (ReflectiveOperationException | LinkageError | RuntimeException absent) {
      return null;
    }
  }

  static void publish(Executor server, UUID player, Session.Catch result) {
    if (SUBMIT == null) return;
    fish(server, player, result.cycle() + ":0", result.at(), result.rare());
    if (result.extraRare() != null)
      fish(server, player, result.cycle() + ":1", result.at(), result.extraRare());
  }

  private static void fish(Executor server, UUID player, String id, long at, boolean rare) {
    send(server, player, id, at, "catches", 0);
    if (rare) send(server, player, id, at, "rare_catches", 0);
  }

  private static void send(Executor server, UUID player, String id, long at,
      String metric, int attempt) {
    try {
      var result = (CompletableFuture<?>) SUBMIT.invoke(null, "fishing", metric, id, player, at, 1L, "");
      result.whenComplete((status, error) -> {
        if ("stored".equals(status) || "duplicate".equals(status)) return;
        if (error == null && "rejected".equals(status)) {
          if (attempt > 0) warn(player, id, at, metric, "rejected");
          return;
        }
        if (attempt >= 3) {
          warn(player, id, at, metric, "exhausted");
          return;
        }
        // Record the first interruption in case the server stops before a retry.
        if (attempt == 0) warn(player, id, at, metric, "pending");
        CompletableFuture.delayedExecutor(1L << attempt, TimeUnit.SECONDS, server)
            .execute(() -> {
              if (System.currentTimeMillis() - at < 300_000)
                send(server, player, id, at, metric, attempt + 1);
              else warn(player, id, at, metric, "expired");
            });
      });
    } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
      warn(player, id, at, metric, "error");
    }
  }

  private static void warn(UUID player, String id, long at, String metric, String reason) {
    org.slf4j.LoggerFactory.getLogger("bigbangfishing").warn(
        "BMC_FISH_V1 {} {} {} {} {}", player, metric, id, at, reason);
  }
}
