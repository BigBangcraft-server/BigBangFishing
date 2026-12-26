package com.bigbangcraft.fishing;

import java.util.*;

final class Rules {
  record Area(boolean enabled, String dimension, int x1, int y1, int z1, int x2, int y2, int z2) {
    boolean contains(String world, int x, int y, int z) {
      return enabled
          && dimension.equals(world)
          && x >= x1
          && x <= x2
          && y >= y1
          && y <= y2
          && z >= z1
          && z <= z2;
    }
  }

  record Fish(String name, String rarity, int weight, int value, boolean rare) {}

  record Upgrade(String label, int step, int[] costs) {}

  Area area = new Area(false, "minecraft:overworld", 0, 0, 0, 0, 0, 0);
  int seconds = 15, capacity = 10000, floorSeconds = 7;
  int[] xpCurve = {10, 25, 45, 70, 100, 140, 190, 250, 320, 400, 500, 620, 760, 920};
  int[] unlock = {1, 5, 10, 15};
  Map<String, Fish> fish = new LinkedHashMap<>();
  Map<String, Upgrade> upgrades = new LinkedHashMap<>();
  int mareCapacity = 12500, farolCapacity = 15000, auroraCapacity = 20000;
  boolean money = false, safari = true, dungeon = true;
  int dungeonDaily = 1;
  Integer dungeonCost, safariCost; // only read when loading an older file without offers
  static final String TICKET = "bigminecraftaddons:ticket_de_expedicao";

  record Offer(String id, boolean enabled, String type, String item, int quantity, int cost) {
    String provider() {
      return "item".equals(type) ? "dungeon" : "safari";
    }

    String pack() {
      return quantity + (quantity == 1 ? " Ingresso" : " Ingressos") + " de " + destination(provider());
    }

    static String destination(String provider) {
      return switch (provider) {
        case "dungeon" -> "Dungeon";
        case "safari" -> "Safári";
        default -> provider;
      };
    }
  }

  List<Offer> offers;

  List<Offer> catalog() {
    if (offers == null)
      offers =
          List.of(
              new Offer("safari", true, "safari", null, 1, safariCost == null ? 300 : safariCost),
              new Offer(
                  "dungeon", true, "item", TICKET, 1, dungeonCost == null ? 600 : dungeonCost));
    return offers;
  }

  Offer offer(String id) {
    return catalog().stream().filter(o -> o.id().equals(id)).findFirst().orElse(null);
  }

  static Rules load(java.nio.file.Path file) {
    var json = Store.read(file, com.google.gson.JsonObject.class, null);
    if (json == null) return new Rules();
    for (String key :
        List.of(
            "capacity",
            "mareCapacity",
            "farolCapacity",
            "auroraCapacity",
            "dungeonDaily",
            "safariDaily",
            "safariCost",
            "dungeonCost")) {
      if (json.has(key)) {
        require(json.getAsJsonPrimitive(key).isNumber());
        json.get(key).getAsBigDecimal().intValueExact();
      }
    }
    for (String key : List.of("safari", "dungeon", "money"))
      if (json.has(key)) require(json.getAsJsonPrimitive(key).isBoolean());
    if (json.has("offers")) {
      var allowed = Set.of("id", "enabled", "type", "item", "quantity", "cost");
      for (var entry : json.getAsJsonArray("offers")) {
        var row = entry.getAsJsonObject();
        require(
            allowed.containsAll(row.keySet())
                && row.has("enabled")
                && row.getAsJsonPrimitive("enabled").isBoolean());
        for (String key : List.of("id", "type"))
          require(row.has(key) && row.getAsJsonPrimitive(key).isString());
        for (String key : List.of("quantity", "cost")) {
          require(row.has(key) && row.getAsJsonPrimitive(key).isNumber());
          row.get(key).getAsBigDecimal().intValueExact();
        }
      }
    }
    var result = Store.JSON.fromJson(json, Rules.class);
    if (!json.has("mareCapacity")
        && !json.has("farolCapacity")
        && !json.has("auroraCapacity")
        && result.capacity == 20) result.capacity = 10000;
    return result;
  }

  int moneyDaily = 100, safariDaily = 1;

  Rules() {
    fish.put("sardinha", new Fish("Sardinha", "Comum", 80, 1, false));
    fish.put("robalo", new Fish("Robalo", "Incomum", 18, 2, false));
    fish.put("dourado", new Fish("Dourado", "Raro", 2, 6, true));
    upgrades.put("speed", new Upgrade("Velocidade", 2, new int[] {50, 125, 300, 650}));
    upgrades.put("extra", new Upgrade("Captura extra", 4, new int[] {65, 160, 380, 800}));
    upgrades.put("size", new Upgrade("Capacidade", 5, new int[] {40, 100, 250}));
    upgrades.put("luck", new Upgrade("Sorte", 10, new int[] {80, 200, 500, 950}));
  }

  void validate() {
    require(
        area.dimension != null && area.x1 <= area.x2 && area.y1 <= area.y2 && area.z1 <= area.z2);
    require(
        seconds <= 86400
            && capacity > 0
            && capacity <= mareCapacity
            && mareCapacity <= farolCapacity
            && farolCapacity <= auroraCapacity
            && auroraCapacity <= 1000000
            && dungeonDaily > 0
            && moneyDaily > 0
            && safariDaily > 0);
    var seen = new HashSet<String>(List.of("speed", "extra", "luck", "size", "tokens", "money"));
    require(catalog().size() <= 9);
    for (var o : catalog()) {
      require(o != null && o.id != null && o.id.matches("[a-z0-9_-]{1,32}") && seen.add(o.id));
      require(
          ("item".equals(o.type) && TICKET.equals(o.item))
              || ("safari".equals(o.type) && o.item == null));
      require(o.cost > 0 && o.quantity > 0 && o.quantity <= 36);
      require(!o.enabled || o.quantity <= ("safari".equals(o.type) ? safariDaily : dungeonDaily));
    }
    require(fish.size() > 0 && fish.size() <= 24);
    fish.forEach((k, f) ->
        require(
            k.matches("[a-z0-9_]+")
                && f.name != null
                && f.rarity != null
                && f.weight > 0
                && f.weight <= 100000
                && f.value > 0
                && f.value <= 10000));
    upgrades.putIfAbsent("extra", new Upgrade("Captura extra", 4, new int[] {65, 160, 380, 800}));
    require(upgrades.keySet().equals(Set.of("speed", "size", "luck", "extra")));
    require(fish.values().stream().anyMatch(f -> !f.rare));
    require(xpCurve.length > 0 && unlock.length > 0);
    int last = 0;
    for (int x : xpCurve) {
      require(x > last);
      last = x;
    }
    last = 1;
    for (int x : unlock) {
      require(x >= last && x <= xpCurve.length + 1);
      last = x;
    }
    for (String key : List.of("speed", "extra", "luck"))
      require(upgrades.get(key).costs.length <= unlock.length);
    for (String key : List.of("extra", "luck")) {
      var u = upgrades.get(key);
      require(u.step * u.costs.length <= (key.equals("extra") ? 50 : 100));
    }
    upgrades
        .values()
        .forEach(u ->
            require(
                u.label != null
                    && u.step > 0
                    && u.step <= 100
                    && u.costs.length <= 20
                    && Arrays.stream(u.costs).allMatch(v -> v > 0)));
    var speed = upgrades.get("speed");
    require(floorSeconds >= 1 && seconds >= floorSeconds + speed.step * speed.costs.length);
  }

  static void require(boolean ok) {
    if (!ok) throw new IllegalArgumentException("Configuração de pesca inválida");
  }

  String draw(Rod a, java.util.random.RandomGenerator random) {
    double total = 0;
    String chosen = null;
    for (var e : fish.entrySet()) {
      Fish f = e.getValue();
      double w = f.weight * (f.rare ? 1 + a.effect(this, "luck") / 100.0 : 1);
      total += w;
      if (random.nextDouble() * total < w) chosen = e.getKey();
    }
    return chosen;
  }
}
