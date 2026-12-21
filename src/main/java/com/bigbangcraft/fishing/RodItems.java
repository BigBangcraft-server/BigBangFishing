package com.bigbangcraft.fishing;

import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;

final class RodItems {
  static final int MODEL = 731301;
  private static final String ID = "bbf_id", SEAL = "bbf_seal";

  static void stamp(ItemStack stack, UUID id, UUID seal) {
    CustomData.update(
        DataComponents.CUSTOM_DATA,
        stack,
        t -> {
          t.putUUID(ID, id);
          t.putUUID(SEAL, seal);
        });
  }

  static boolean marked(ItemStack stack) {
    return stack.is(Items.FISHING_ROD)
        && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(ID);
  }

  static Rod selected(Store db, ServerPlayer p) {
    var stack = p.getMainHandItem();
    if (!stack.is(Items.FISHING_ROD) || stack.getCount() != 1) return null;
    var tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    if (!tag.hasUUID(ID) || !tag.hasUUID(SEAL)) return null;
    Rod rod = db.rod(tag.getUUID(ID));
    return rod != null && rod.seal.equals(tag.getUUID(SEAL)) ? rod : null;
  }

  static String give(Store db, ServerPlayer p) {
    if (!p.isAlive() || p.isSpectator() || p.hasDisconnected()) return "Jogador indisponível.";
    int slot = p.getInventory().getFreeSlot();
    if (slot < 0) return "Inventário cheio. Libere um espaço e tente novamente.";
    var stack = new ItemStack(Items.FISHING_ROD);
    stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(MODEL));
    stack.set(
        DataComponents.CUSTOM_NAME,
        Component.literal("Vara do Porto dos Sinos").withColor(0x56ead4));
    Rod rod = db.createRod();
    stamp(stack, rod.id, rod.seal);
    stack.set(
        DataComponents.LORE,
        new ItemLore(
            List.of(
                Component.literal(
                    "Série " + rod.id.toString().substring(0, 8) + " • /pesca vara"))));
    p.getInventory().setItem(slot, stack);
    p.getInventory().setChanged();
    p.containerMenu.broadcastChanges();
    return "Nova vara básica entregue. No píer, clique com o botão direito para iniciar ou parar.";
  }

  // A single server-thread operation. Copies made before activation retain a stale seal.
  static void activate(Store db, ServerPlayer player, Rod rod) {
    var stack = player.getMainHandItem();
    UUID next = UUID.randomUUID();
    stamp(stack, rod.id, next);
    try {
      db.rotate(rod, next);
    } catch (RuntimeException ex) {
      stamp(stack, rod.id, rod.seal);
      throw ex;
    }
    player.getInventory().setChanged();
    player.containerMenu.broadcastChanges();
  }
}
