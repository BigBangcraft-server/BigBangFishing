package com.bigbangcraft.fishing;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FishingRanksTest {
  @TempDir Path dir;

  @Test void onlyTheFirstSettledCycleCounts() {
    Store store = new Store(dir);
    var player = UUID.randomUUID();
    var rod = store.createRod();
    rod.levels.put("extra", 1);
    var session = new Session(rod.id);
    var rules = new Rules();
    rules.seconds = rules.floorSeconds = 1;
    rules.fish.keySet().retainAll(Set.of("dourado"));
    var random = new Random(42) {
      @Override public int nextInt(int bound) { return 0; }
    };
    session.manualAt = System.currentTimeMillis();
    assertEquals(Session.FULL, session.advance(store, rules, player, random, 2));
    var result = session.takeCatch();
    assertEquals(rod.id + ":1", result.cycle());
    assertTrue(result.rare());
    assertEquals(Boolean.TRUE, result.extraRare());
    assertEquals(2, new Store(dir).get(player).count());
    assertNull(session.takeCatch());
    assertEquals(Session.RESUME, session.advance(store, rules, player, random, 10));
    session.advance(store, rules, player, random, 10);
    assertEquals(2, store.get(player).catchCycles);
    assertNull(session.takeCatch());
  }

  @Test void commandExpiredAndPausedCastsDoNotScore() {
    Store store = new Store(dir);
    var player = UUID.randomUUID();
    var rod = store.createRod();
    var rules = new Rules();
    rules.seconds = rules.floorSeconds = 1;
    var random = new Random(1);
    for (long start : new long[]{0, System.currentTimeMillis() - 31_000}) {
      var session = new Session(rod.id);
      session.manualAt = start;
      session.advance(store, rules, player, random, 10);
      assertNull(session.takeCatch());
    }
    var session = new Session(rod.id);
    session.manualAt = System.currentTimeMillis();
    assertEquals(Session.FULL, session.advance(store, rules, player, random, 2));
    session.advance(store, rules, player, random, 10);
    session.advance(store, rules, player, random, 10);
    assertNull(session.takeCatch());
    assertEquals(3, store.get(player).catchCycles);
  }
}
