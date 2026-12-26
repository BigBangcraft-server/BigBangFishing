package com.bigbangcraft.fishing;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

final class Shop {
  enum Result {
    OK,
    REFUSED,
    FULL,
    UNKNOWN
  }

  interface Gateway {
    boolean supports(String offer);

    CompletableFuture<Result> send(UUID id, Account.Order order);
  }

  final Store db;
  final Rules rules;
  final Gateway gateway;
  final Executor thread;
  final Set<UUID> busy = new HashSet<>();

  Shop(Store db, Rules rules, Gateway gateway, Executor thread) {
    this.db = db;
    this.rules = rules;
    this.gateway = gateway;
    this.thread = thread;
  }

  static String today() {
    return LocalDate.now(ZoneId.of("America/Sao_Paulo")).toString();
  }

  boolean open(String offer) {
    return switch (offer) {
      case "money" -> rules.money && gateway.supports(offer);
      case "dungeon" -> rules.dungeon && gateway.supports(offer);
      case "safari" -> rules.safari && gateway.supports(offer);
      default -> false;
    };
  }

  record Availability(int units, int remaining, int daily, long missing, boolean noRoom) {}

  int remaining(Account account, Rules.Offer offer, String date) {
    if (date.compareTo(account.day) < 0) return 0;
    boolean ticket = offer.provider().equals("dungeon");
    int used = ticket ? account.expeditionTickets : account.tickets;
    int cap = ticket ? rules.dungeonDaily : rules.safariDaily;
    return Math.max(0, cap - (date.equals(account.day) ? used : 0));
  }

  Availability availability(Account account, Rules.Offer offer, int free) {
    boolean ticket = offer.provider().equals("dungeon");
    int daily = ticket ? rules.dungeonDaily : rules.safariDaily;
    int left = remaining(account, offer, today());
    int size = offer.quantity();
    int batches = (int) Math.min(account.tokens / offer.cost(), left / size);
    if (ticket) batches = Math.min(batches, free / size);
    int units = account.pending == null && offer.enabled() && open(offer.provider()) ? batches * size : 0;
    return new Availability(units, left, daily, Math.max(0L, offer.cost() - account.tokens),
        ticket && free < size);
  }

  // Only productive cycles may occur between quoting and paying a fixed price.
  // Selling the basket still requires the exact contents the player confirmed.
  String buyQuoted(UUID id, Account quoted, String key, Rod before, Consumer<String> tell) {
    Account current = db.get(id);
    if (key.equals("tokens") || key.equals("money")) {
      if (current.revision != quoted.revision)
        return "O cesto mudou. Confira o novo total antes de vender.";
      return buy(id, quoted.revision, key, before, tell);
    }
    long catches = current.catchCycles - quoted.catchCycles;
    if (catches < 0 || current.revision - quoted.revision != catches
        || current.tokens != quoted.tokens || quoted.pending != null || current.pending != null)
      return "Oferta alterada. Nenhuma ficha cobrada.";
    if (rules.upgrades.containsKey(key) && !key.equals("size")) {
      Rod rod = before == null ? null : db.rod(before.id);
      if (rod == null || !before.seal.equals(rod.seal) || !before.levels.equals(rod.levels)
          || rod.xp - before.xp != catches || rod.revision - before.revision != catches)
        return "Vara alterada. Confira a melhoria novamente.";
      return buy(id, current.revision, key, rod, tell);
    }
    return buy(id, current.revision, key, before, tell);
  }

  String buy(UUID id, long revision, String offer, Rod rod, Consumer<String> tell) {
    var a = db.get(id);
    if (a.pending != null || a.revision != revision)
      return "Saldo alterado. Consulte a nova oferta.";
    if (rules.upgrades.containsKey(offer)) {
      boolean size = offer.equals("size");
      if (!size
          && (rod == null || db.rod(rod.id) == null || db.rod(rod.id).revision != rod.revision))
        return "Selecione a mesma vara e reabra o menu.";
      int level = size ? a.level(offer) : rod.level(offer);
      int[] costs = rules.upgrades.get(offer).costs();
      if (level >= costs.length || a.tokens < costs[level])
        return "Nível máximo ou fichas insuficientes.";
      if (!size) {
        if (rod.rank(rules) < rules.unlock[level]) return "Nível insuficiente.";
        db.pair(
            id,
            rod,
            (account, current) -> {
              account.tokens -= costs[level];
              current.levels.put(offer, level + 1);
            });
        return rules.upgrades.get(offer).label() + " " + (level + 1) + "/" + costs.length
            + " aplicada. Custo: " + costs[level] + " fichas. Saldo: " + db.get(id).tokens + ".";
      } else
        db.edit(
            id,
            n -> {
              n.tokens -= costs[level];
              n.levels.put(offer, level + 1);
            });
      return "Melhoria comprada.";
    }
    if (!rules.fish.keySet().containsAll(a.basket.keySet())) return "Catálogo incompleto.";
    long total = a.value(rules);
    if (offer.equals("tokens")) {
      if (total <= 0) return "Cesto vazio.";
      db.edit(
          id,
          n -> {
            n.tokens = Math.addExact(n.tokens, total);
            n.basket.clear();
          });
      return "Venda concluída. +" + total + " fichas.";
    }
    var selection = rules.offer(offer);
    if (selection == null && !offer.equals("money")) return "Oferta removida.";
    if (selection != null && !selection.enabled()) return "Oferta desativada.";
    String provider = selection == null ? "money" : selection.provider();
    if (!open(provider)) return "Integração desativada.";
    String date = today();
    if (date.compareTo(a.day) < 0) return "Confira o relógio do servidor.";
    boolean same = date.equals(a.day), money = offer.equals("money");
    if (money && (total <= 0 || total > rules.moneyDaily - (same ? a.paid : 0)))
      return "Cesto vazio ou limite diário excedido.";
    int price = money ? 0 : selection.cost();
    int quantity = money ? 0 : selection.quantity();
    if (!money && (a.tokens < price || quantity > remaining(a, selection, date)))
      return "Fichas insuficientes ou limite diário.";
    var order =
        new Account.Order(UUID.randomUUID(), provider, money ? total : quantity, price, date);
    db.edit(id, n -> n.pending = order);
    return retry(id, tell);
  }

  String retry(UUID id, Consumer<String> tell) {
    var order = db.get(id).pending;
    if (order == null) return "Sem pendências.";
    if (!open(order.offer()) || !busy.add(id))
      return "Pedido pendente. Aguarde ou consulte a administração.";
    try {
      gateway
          .send(id, order)
          .orTimeout(30, TimeUnit.SECONDS)
          .whenCompleteAsync(
              (result, error) -> {
                busy.remove(id);
                try {
                  if (!order.equals(db.get(id).pending)) return;
                  if (error != null || result == null || result == Result.UNKNOWN) {
                    tell.accept("Entrega incerta. Reconsulte em /pesca loja.");
                    return;
                  }
                  db.edit(
                      id,
                      n -> {
                        n.pending = null;
                        if (result != Result.OK) return;
                        n.lastReceipt = order.receipt();
                        if (!n.day.equals(order.date())) {
                          n.day = order.date();
                          n.paid = n.tickets = n.expeditionTickets = 0;
                        }
                        if (order.offer().equals("money")) {
                          n.paid += Math.toIntExact(order.amount());
                          n.basket.clear();
                        } else {
                          n.tokens -= order.cost();
                          if (order.offer().equals("dungeon"))
                            n.expeditionTickets += Math.toIntExact(order.amount());
                          else n.tickets += Math.toIntExact(order.amount());
                        }
                      });
                  tell.accept(
                      result == Result.OK
                          ? switch (order.offer()) {
                            case "dungeon" -> "Ingresso de Dungeon entregue. Use na mão principal para obter a chave.";
                            case "safari" -> "Ingresso de Safári creditado. Confira em /safari.";
                            default -> "Entrega confirmada.";
                          }
                          : result == Result.FULL
                              ? "Inventário cheio. Nenhuma ficha cobrada."
                              : "Entrega indisponível. Saldo preservado.");
                } catch (RuntimeException ex) {
                  org.slf4j.LoggerFactory.getLogger("bigbangfishing")
                      .error("Pedido " + order.receipt(), ex);
                  tell.accept("Erro ao salvar. Consulte o recibo.");
                }
              },
              thread);
    } catch (RuntimeException | LinkageError e) {
      busy.remove(id);
      return "Falha externa. Pedido reservado.";
    }
    return "Pedido registrado.";
  }
}
