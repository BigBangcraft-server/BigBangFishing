package com.bigbangcraft.fishing;

import java.util.*;

final class Rod {
  UUID id, seal;
  long revision, xp;
  Map<String, Integer> levels = new TreeMap<>();

  int level(String key) {
    return levels.getOrDefault(key, 0);
  }

  int effect(Rules r, String key) {
    var u = r.upgrades.get(key);
    return Math.min(level(key), u.costs().length) * u.step();
  }

  int period(Rules r) {
    return Math.max(r.floorSeconds, r.seconds - effect(r, "speed"));
  }

  int rank(Rules r) {
    int n = 1;
    for (int threshold : r.xpCurve) if (xp >= threshold) n++;
    return n;
  }

  String progress(Rules r) {
    int n = rank(r);
    return "Nível "
        + n
        + " • "
        + xp
        + (n > r.xpCurve.length
            ? " XP • máximo"
            : "/" + r.xpCurve[n - 1] + " XP → nível " + (n + 1));
  }
}
