package com.bigbangcraft.fishing;

import java.util.UUID;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

final class PilotLab {
  static void run(GameTestHelper h, ServerPlayer other) {
    var g = Fishing.live;
    var profile = new com.mojang.authlib.GameProfile(
        UUID.fromString("137ecf64-e08e-4b4e-b7ee-e7e04112f399"), "PilotTest");
    var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false);
    var p = new ServerPlayer(g.server, h.getLevel(), profile, cookie.clientInformation());
    var connection = new net.minecraft.network.Connection(
        net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
    new io.netty.channel.embedded.EmbeddedChannel(connection);
    g.server.getPlayerList().placeNewPlayer(connection, p, cookie);
    p.setPos(other.position());
    p.setNoGravity(true);
    p.setXRot(50);
    p.setYRot(0);
    int before = g.db.get(p.getUUID()).count();
    p.getInventory().clearContent();
    var root = g.server.getCommands().getDispatcher().getRoot().getChild("pesca");
    h.assertTrue(root.canUse(p.createCommandSourceStack())
        && !root.canUse(other.createCommandSourceStack())
        && g.command(other, "pegar") == 0, "piloto exclusivo");
    var hand = InteractionHand.MAIN_HAND;
    g.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), "pesca pegar");
    other.setItemInHand(hand, p.getMainHandItem().copy());
    other.gameMode.useItem(other, other.level(), other.getMainHandItem(), hand);
    h.assertTrue(other.fishing != null && !(other.fishing instanceof PortHook)
        && g.casts.isEmpty(), "outra conta continua vanilla");
    other.gameMode.useItem(other, other.level(), other.getMainHandItem(), hand);
    p.gameMode.useItem(p, p.level(), p.getMainHandItem(), hand);
    h.assertTrue(p.fishing instanceof PortHook && g.sessions.isEmpty(), "piloto em voo");
    h.runAfterDelay(30, () -> {
      h.assertTrue(g.db.get(p.getUUID()).count() == before + 1 && g.sessions.size() == 1,
          "piloto captura");
      g.clearCasts(false);
      h.assertTrue(p.fishing == null && g.sessions.isEmpty() && g.casts.isEmpty(), "limpeza");
      Fishing.LOG.info("PILOTO OK • autorizado pescou, outra conta vanilla e limpeza concluída");
      h.succeed();
    });
  }
}
