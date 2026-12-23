package com.bigbangcraft.fishing;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class ShopTest {
  @TempDir Path dir;
  final UUID a = UUID.randomUUID(), b = UUID.randomUUID();
  final Rules r = new Rules();
  Store db;
  UUID rodId;
  Shop shop;
  final Set<UUID> delivered = new HashSet<>();
  int attempts;
  Shop.Result response = Shop.Result.OK;
  boolean loseResponse;
  Shop.Gateway external =
      new Shop.Gateway() {
        public boolean supports(String offer) {
          return true;
        }

        public CompletableFuture<Shop.Result> send(UUID id, Account.Order order) {
          attempts++;
          if (response == Shop.Result.OK) delivered.add(order.receipt());
          if (loseResponse) return CompletableFuture.failedFuture(new RuntimeException("offline"));
          return CompletableFuture.completedFuture(response);
        }
      };

  void restart() {
    db = new Store(dir);
    shop = new Shop(db, r, external, Runnable::run);
  }

  @BeforeEach
  void setup() {
    restart();
    rodId = db.createRod().id;
  }

  void buy(String offer) {
    shop.buy(a, db.get(a).revision, offer, db.rod(rodId), s -> {});
  }

  @Test
  void quoteSurvivesOnlyCatchesAndNeverRepeats() {
    db.edit(a, n -> n.tokens = 1042);
    var quote = db.get(a);
    Rod rod = db.rod(rodId);
    var session = new Session(rodId);
    for (int i = 0; i < r.seconds * 3; ++i) session.advance(db, r, a, new Random(5));
    restart();
    shop.buyQuoted(a, quote, "tokens", rod, s -> {});
    assertEquals(3, db.get(a).count());
    assertEquals(1042, db.get(a).tokens);
    for (int i = 0; i < 2; ++i) shop.buyQuoted(a, quote, "dungeon", rod, s -> {});
    assertEquals(442, db.get(a).tokens);
    assertEquals(1, attempts);
    assertEquals(1, delivered.size());
    assertEquals(1, db.get(a).expeditionTickets);
    var stale = db.get(a);
    db.edit(a, n -> n.tokens++);
    db.edit(a, n -> n.tokens--);
    shop.buyQuoted(a, stale, "safari", db.rod(rodId), s -> {});
    assertEquals(1, attempts);
    shop.buyQuoted(a, db.get(a), "dungeon", db.rod(rodId), s -> {});
    assertEquals(1, attempts);
  }

  @Test
  void staleSealOrOtherRodCannotSpendAfterCatch() {
    db.edit(a, n -> n.tokens = 500);
    var quote = db.get(a);
    var rod = db.rod(rodId);
    var other = db.createRod();
    var session = new Session(other.id);
    for (int i = 0; i < r.seconds; i++) session.advance(db, r, a, new Random(6));
    shop.buyQuoted(a, quote, "speed", rod, s -> {});
    assertEquals(500, db.get(a).tokens);
    db.rotate(rod, UUID.randomUUID());
    shop.buyQuoted(a, db.get(a), "extra", rod, s -> {});
    assertEquals(500, db.get(a).tokens);
    assertTrue(db.rod(rodId).levels.isEmpty());
  }

  @Test
  void isolatedOnlineTimeAndStorage() {
    var session = new Session(rodId);
    var rng = new Random(7);
    r.capacity = 1;
    for (int i = 0; i < 200; i++) session.advance(db, r, a, rng);
    assertEquals(1, db.get(a).count());
    assertTrue(session.full);
    assertEquals(0, db.get(b).count());
    db.release(a);
    var fish = db.get(a).basket;
    restart();
    assertEquals(fish, db.get(a).basket);
    assertEquals(1, db.rod(rodId).xp);
    buy("tokens");
    long earned = db.get(a).tokens;
    assertTrue(earned > 0);
    assertEquals(Session.RESUME, session.advance(db, r, a, rng));
    for (int i = 0; i < r.seconds - 1; i++) session.advance(db, r, a, rng);
    assertEquals(0, db.get(a).count());
    session.advance(db, r, a, rng);
    assertEquals(1, db.get(a).count());
    assertEquals(earned, db.get(a).tokens);
    assertEquals(0, db.get(b).tokens);
  }

  @Test
  void paidUpgradesAndStaleClick() {
    buy("speed");
    assertEquals(0, db.rod(rodId).level("speed"));
    db.edit(a, n -> n.tokens = 1000);
    long quote = db.get(a).revision;
    buy("speed");
    shop.buy(a, quote, "speed", db.rod(rodId), s -> {});
    assertEquals(950, db.get(a).tokens);
    assertEquals(13, db.rod(rodId).period(r));
    buy("size");
    buy("luck");
    assertEquals(10005, db.get(a).capacity(r, Set.of()));
    assertEquals(10, db.rod(rodId).effect(r, "luck"));
    buy("speed");
    assertEquals(1, db.rod(rodId).level("speed"));
    db.pair(a, db.rod(rodId), (n, rod) -> rod.xp = 500);
    buy("speed");
    buy("speed");
    buy("speed");
    assertEquals(3, db.rod(rodId).level("speed"));
    assertEquals(405, db.get(a).tokens);
  }

  @Test
  void unknownDeliverySurvivesRestart() {
    r.safari = true;
    db.edit(a, n -> n.tokens = 1000);
    loseResponse = true;
    buy("safari");
    assertEquals(1000, db.get(a).tokens);
    assertNotNull(db.get(a).pending);
    buy("size");
    restart();
    loseResponse = false;
    shop.retry(a, s -> {});
    shop.retry(a, s -> {});
    buy("safari");
    assertEquals(700, db.get(a).tokens);
    assertEquals(1, db.get(a).tickets);
    assertEquals(1, delivered.size());
    assertEquals(2, attempts);
  }

  @Test
  void closedAndRefused() {
    r.safari = r.dungeon = false;
    db.edit(
        a,
        n -> {
          n.tokens = 500;
          n.basket.put("robalo", 5);
        });
    for (String offer : List.of("safari", "money", "raid", "dungeon")) buy(offer);
    assertEquals(0, attempts);
    r.safari = r.money = true;
    response = Shop.Result.REFUSED;
    buy("money");
    buy("safari");
    assertNull(db.get(a).pending);
    assertEquals(500, db.get(a).tokens);
    assertEquals(5, db.get(a).count());
    assertEquals(0, delivered.size());
  }

  @Test
  void moneyCapAndRecovery() {
    r.money = true;
    db.edit(a, n -> n.basket.put("robalo", 50));
    loseResponse = true;
    buy("money");
    restart();
    assertEquals(50, db.get(a).count());
    loseResponse = false;
    shop.retry(a, s -> {});
    assertEquals(0, db.get(a).count());
    assertEquals(100, db.get(a).paid);
    db.edit(a, n -> n.basket.put("robalo", 1));
    buy("money");
    assertEquals(1, db.get(a).count());
    assertEquals(1, delivered.size());
  }

  @Test
  void overnightPaceAndLegacyConfig() throws Exception {
    var example = Rules.load(Path.of("docs/bigbangfishing.json"));
    example.validate();
    r.validate();
    assertEquals(1920, 8 * 3600 / db.rod(rodId).period(example));
    assertEquals(15, db.rod(rodId).period(r));
    assertEquals(7, example.floorSeconds);
    var file = dir.resolve("old.json");
    java.nio.file.Files.writeString(file, "{\"seconds\":90,\"floorSeconds\":30}");
    var old = Rules.load(file);
    old.validate();
    assertEquals(90, db.rod(rodId).period(old));
  }

  @Test
  void rulesAndBounds() {
    r.validate();
    assertFalse(r.area.contains("minecraft:overworld", 0, 0, 0));
    r.area = new Rules.Area(true, "test", 1, 2, 3, 4, 5, 6);
    assertTrue(r.area.contains("test", 4, 5, 6));
    assertFalse(r.area.contains("other", 4, 5, 6));
    assertFalse(r.area.contains("test", 0, 5, 6));
    r.seconds = 10;
    assertThrows(IllegalArgumentException.class, r::validate);
  }

  @Test
  void visibleStockUsesWalletSharedDailyLimitsAndInventory() {
    var account = new Account();
    var safari = r.offer("safari");
    var ticket = r.offer("dungeon");
    assertEquals(300, shop.availability(account, safari, 0).missing());
    assertEquals(600, shop.availability(account, ticket, 36).missing());
    account.tokens = 45;
    assertEquals(255, shop.availability(account, safari, 0).missing());
    assertEquals(555, shop.availability(account, ticket, 36).missing());
    account.tokens = 1500;
    assertEquals(1, shop.availability(account, safari, 0).units());
    assertEquals(0, shop.availability(account, ticket, 0).units());
    assertEquals(1, shop.availability(account, ticket, 1).units());
    account.day = Shop.today();
    account.tickets = 1;
    assertEquals(0, shop.availability(account, safari, 0).units());
    r.dungeonDaily = 7;
    var pack = new Rules.Offer("par", true, "item", Rules.TICKET, 2, 400);
    assertEquals(6, shop.availability(account, pack, 10).units());
    assertEquals(2, shop.availability(account, pack, 3).units());
    account.expeditionTickets = 4;
    assertEquals(2, shop.availability(account, pack, 10).units());
    account.day = "2020-01-01";
    assertEquals(6, shop.availability(account, pack, 10).units());
    r.dungeon = false;
    assertEquals(0, shop.availability(account, pack, 10).units());
  }

  @Test
  void receiptMustMatchSale() {
    var before = java.math.BigDecimal.TEN;
    var amount = java.math.BigDecimal.ONE;
    var receipt =
        new Money.Receipt(
            UUID.randomUUID(),
            a,
            amount,
            "COMPLETED",
            before,
            before.add(amount),
            "k",
            "money",
            "bigbangfishing",
            "k");
    assertEquals(Money.Result.CREDITED, receipt.verify(a, amount, "k"));
    assertEquals(Money.Result.UNKNOWN, receipt.verify(b, amount, "k"));
    assertEquals(Money.Result.UNKNOWN, receipt.verify(a, amount, "other"));
    assertEquals(Money.Result.UNKNOWN, receipt.verify(a, before, "k"));
  }

  @Test
  void corruptSnapshotNeverPays() throws Exception {
    java.nio.file.Files.writeString(dir.resolve(a + ".json"), "{");
    assertThrows(RuntimeException.class, () -> buy("money"));
    assertEquals(0, attempts);
  }

  @Test
  void speedFloorAndIndependentRods() {
    var separate = db.createRod();
    db.edit(a, n -> n.tokens = 4000);
    db.pair(a, db.rod(rodId), (n, rod) -> rod.xp = 920);
    for (int i = 0; i < 5; i++) buy("speed");
    assertEquals(7, db.rod(rodId).period(r));
    var first = new Session(rodId);
    var second = new Session(separate.id);
    var rng = new Random(5);
    for (int i = 0; i < 7; i++) {
      first.advance(db, r, a, rng);
      second.advance(db, r, a, rng);
    }
    assertEquals(921, db.rod(rodId).xp);
    assertEquals(0, db.rod(separate.id).xp);
    assertEquals(1, db.get(a).count());
    r.floorSeconds = 7;
    r.validate();
    r.floorSeconds = 8;
    assertThrows(IllegalArgumentException.class, r::validate);
    assertEquals(8, db.rod(rodId).period(r));
  }

  @Test
  void extraCountsOneCycleEvenWithTwoFish() {
    db.edit(a, n -> n.tokens = 100);
    buy("extra");
    r.capacity = 3;
    var session = new Session(rodId);
    Random sure =
        new Random(1) {
          @Override
          public int nextInt(int limit) {
            return 3;
          }
        };
    for (int i = 0; i < r.seconds; i++) session.advance(db, r, a, sure);
    assertEquals(2, db.get(a).count());
    assertEquals(1, db.rod(rodId).xp);
    for (int i = 0; i < 2 * r.seconds; i++) session.advance(db, r, a, sure);
    restart();
    assertEquals(3, db.get(a).count());
    assertEquals(2, db.rod(rodId).xp);
    assertEquals(4, db.rod(rodId).effect(r, "extra"));
    assertEquals(35, db.get(a).tokens);
  }

  @Test
  void luckChangesActualDistributionButDoesNotGuaranteeRare() {
    Rod basic = db.createRod();
    db.edit(a, n -> n.tokens = 3000);
    db.pair(a, db.rod(rodId), (n, rod) -> rod.xp = 920);
    for (int i = 0; i < 5; i++) buy("luck");
    Rod lucky = db.rod(rodId);
    assertEquals(40, lucky.effect(r, "luck"));
    int low = 0, high = 0;
    var left = new Random(73);
    var right = new Random(73);
    for (int i = 0; i < 100000; i++) {
      if (r.draw(basic, left).equals("dourado")) low++;
      if (r.draw(lucky, right).equals("dourado")) high++;
    }
    System.out.println("100000 ciclos simulados • dourados " + low + " → " + high);
    assertTrue(low > 1800 && low < 2200 && high > 2500 && high < 3100);
    r.upgrades.put("luck", new Rules.Upgrade("Sorte", 60, new int[] {1, 2}));
    assertThrows(IllegalArgumentException.class, r::validate);
  }

  @Test
  void replayInterruptedCatchAndPreservePersonalCapacity() {
    db.edit(a, n -> n.tokens = 120);
    buy("size");
    Rod rod = db.rod(rodId);
    Account account = db.get(a);
    account.revision++;
    account.basket.put("robalo", 1);
    rod.revision++;
    rod.xp++;
    Store.save(dir.resolve("commit.json"), new Store.Commit(a, account, rod));
    Store.save(dir.resolve(a + ".json"), account);
    restart();
    restart();
    assertEquals(1, db.get(a).count());
    assertEquals(1, db.rod(rodId).xp);
    assertEquals(10005, db.get(a).capacity(r, Set.of()));
    assertEquals(10000, db.get(b).capacity(r, Set.of()));
    assertEquals(80, db.get(a).tokens);
    assertFalse(java.nio.file.Files.exists(dir.resolve("commit.json")));
  }

  @Test
  void staleRodCannotChargeAnotherPlayer() {
    Rod old = db.rod(rodId);
    db.edit(a, n -> n.tokens = 300);
    db.edit(b, n -> n.tokens = 300);
    buy("speed");
    shop.buy(b, db.get(b).revision, "speed", old, s -> {});
    assertEquals(300, db.get(b).tokens);
    assertEquals(1, db.rod(rodId).level("speed"));
    assertEquals(250, db.get(a).tokens);
  }

  @Test
  void capacitiesExpireAndResumeWithoutLoss() {
    Set<String> mare = Set.of("bmc_vip_mare_v1"),
        farol = Set.of("bmc_vip_mare_v1", "bmc_vip_farol_v1"),
        aurora = Set.of("bmc_vip_mare_v1", "bmc_vip_farol_v1", "bmc_vip_aurora_v1");
    assertEquals(10000, BasketLimits.base(r, Set.of("admin")));
    assertEquals(12500, BasketLimits.base(r, mare));
    assertEquals(15000, BasketLimits.base(r, farol));
    assertEquals(20000, BasketLimits.base(r, aurora));
    db.edit(a, n -> n.basket.put("sardinha", 19999));
    restart();
    var s = new Session(rodId);
    var rng = new Random(1);
    assertEquals(Session.FULL, s.advance(db, r, a, rng, db.get(a).capacity(r, Set.of())));
    for (int i = 0; i < 100; i++) s.advance(db, r, a, rng, db.get(a).capacity(r, farol));
    assertEquals(19999, db.get(a).count());
    assertEquals(0, db.rod(rodId).xp);
    assertEquals(Session.RESUME, s.advance(db, r, a, rng, db.get(a).capacity(r, aurora)));
    for (int i = 0; i < r.seconds; i++) s.advance(db, r, a, rng, db.get(a).capacity(r, aurora));
    assertEquals(20000, db.get(a).count());
    assertEquals(1, db.rod(rodId).xp);
    restart();
    long value = db.get(a).value(r);
    buy("tokens");
    assertEquals(0, db.get(a).count());
    assertEquals(value, db.get(a).tokens);
    assertEquals(Session.RESUME, s.advance(db, r, a, rng, 10000));
  }

  @Test
  void catalogRejectsUnknownCommandsAndInvalidPrices() throws Exception {
    var file = dir.resolve("config.json");
    String valid =
        "{\"id\":\"lote\",\"type\":\"item\",\"item\":\""
            + Rules.TICKET
            + "\",\"enabled\":true,\"cost\":125,\"quantity\":1}";
    for (String bad :
        List.of(
            valid.replace("125", "0"),
            valid.replace(Rules.TICKET, "minecraft:paper"),
            valid.replace("125", "1.5"),
            valid.replace("true", "1"),
            valid.replace("125", "125,\"command\":\"unsafe\""),
            valid.replace("\"type\":\"item\"", "\"type\":\"command\""),
            valid + "," + valid,
            valid.replace("quantity\":1", "quantity\":40"))) {
      java.nio.file.Files.writeString(file, "{\"offers\":[" + bad + "]}");
      assertThrows(RuntimeException.class, () -> Rules.load(file).validate(), bad);
    }
    java.nio.file.Files.writeString(file, "{\"offers\":[" + valid + "],\"capacity\":10500}");
    Rules cfg = Rules.load(file);
    cfg.validate();
    assertEquals(125, cfg.offer("lote").cost());
    assertEquals(10500, cfg.capacity);
    assertNull(cfg.offer("safari"));
    java.nio.file.Files.writeString(file, "{\"capacity\":20,\"safari\":false,\"safariCost\":345}");
    cfg = Rules.load(file);
    cfg.validate();
    assertEquals(10000, cfg.capacity);
    assertEquals(345, cfg.offer("safari").cost());
    assertFalse(cfg.safari);
  }

  @Test
  void sameProviderSharesQuotaAndRetryKeepsPrice() {
    r.dungeonDaily = 2;
    r.offers =
        List.of(
            new Rules.Offer("a", true, "item", Rules.TICKET, 2, 240),
            new Rules.Offer("b", true, "item", Rules.TICKET, 1, 160));
    db.edit(a, n -> n.tokens = 1000);
    loseResponse = true;
    buy("a");
    restart();
    assertEquals(1000, db.get(a).tokens);
    r.offers = List.of(new Rules.Offer("b", true, "item", Rules.TICKET, 1, 800));
    loseResponse = false;
    shop.retry(a, s -> {});
    assertEquals(760, db.get(a).tokens);
    assertEquals(2, db.get(a).expeditionTickets);
    db.edit(a, n -> n.tokens = 1200);
    buy("b");
    buy("a");
    assertEquals(1200, db.get(a).tokens);
    assertEquals(1, delivered.size());
  }
}
