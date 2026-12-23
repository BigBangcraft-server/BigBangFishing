package com.bigbangcraft.fishing;

import java.util.*;

final class Account {
  record Order(UUID receipt, String offer, long amount, long cost, String date) {}

  long revision, tokens;
  // Old saves start at zero. Only differences since a menu opened are used.
  long catchCycles;
  // Legacy 0.1 values are preserved for audit only. Only size is used on the account.
  Long xp;
  Map<String, Integer> basket = new TreeMap<>(), levels = new TreeMap<>();
  String day = "";
  int paid, tickets, expeditionTickets;
  UUID lastReceipt;
  Order pending;

  int count() {
    return basket.values().stream().mapToInt(i -> i).sum();
  }

  int level(String key) {
    return levels.getOrDefault(key, 0);
  }

  int effect(Rules r, String key) {
    var u = r.upgrades.get(key);
    return Math.min(level(key), u.costs().length) * u.step();
  }

  int capacity(Rules r, Set<String> groups) {
    return BasketLimits.base(r, groups) + effect(r, "size");
  }

  long value(Rules r) {
    long sum = 0;
    for (var e : basket.entrySet())
      sum += Math.multiplyExact((long) e.getValue(), r.fish.get(e.getKey()).value());
    return sum;
  }
}
