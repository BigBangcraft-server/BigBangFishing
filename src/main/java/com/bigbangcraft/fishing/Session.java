package com.bigbangcraft.fishing;

import java.util.*;
import java.util.random.RandomGenerator;

final class Session {
  final UUID rodId;

  Session(UUID rodId) {
    this.rodId = rodId;
  }

  int elapsed, ticks, indicator;
  static final String FULL = "Cesto cheio: pesca pausada";
  static final String RESUME = "Você voltou a pescar";
  boolean full;

  String advance(Store db, Rules rules, UUID id, RandomGenerator rng) {
    return advance(db, rules, id, rng, db.get(id).capacity(rules, Set.of()));
  }

  String advance(Store db, Rules rules, UUID id, RandomGenerator rng, int capacity) {
    Account a = db.get(id);
    Rod rod = db.rod(rodId);
    if (a.pending != null) return "";
    if (a.count() >= capacity) {
      elapsed = 0;
      if (full) return "";
      full = true;
      return FULL;
    }
    if (full) {
      full = false;
      return RESUME;
    }
    if (++elapsed < rod.period(rules)) return "";
    elapsed = 0;
    String key = rules.draw(rod, rng);
    boolean extra = a.count() + 1 < capacity && rng.nextInt(100) < rod.effect(rules, "extra");
    String bonus = extra ? rules.draw(rod, rng) : null;
    db.pair(
        id,
        rod,
        (n, current) -> {
          n.basket.merge(key, 1, Integer::sum);
          if (extra) n.basket.merge(bonus, 1, Integer::sum);
          n.catchCycles = Math.incrementExact(n.catchCycles);
          current.xp = Math.incrementExact(current.xp);
        });
    if (db.get(id).count() >= capacity) {
      full = true;
      return FULL;
    }
    return "";
  }
}
