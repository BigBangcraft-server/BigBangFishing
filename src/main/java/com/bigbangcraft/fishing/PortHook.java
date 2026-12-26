package com.bigbangcraft.fishing;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Vanilla wire type and flight. At the surface we never run the vanilla fishing timer. */
final class PortHook extends FishingHook {
  final UUID serial;
  long manualAt;
  private BlockPos water;

  PortHook(ServerPlayer player, UUID serial) {
    super(player, player.level(), 0, 0);
    this.serial = serial;
  }

  boolean landed() { return water != null; }

  @Override protected boolean canHitEntity(Entity target) { return false; }

  @Override protected void onHitBlock(net.minecraft.world.phys.BlockHitResult hit) {
    discard();
  }

  @Override public int retrieve(ItemStack stack) {
    discard();
    return 0;
  }

  @Override public void tick() {
    if (!landed()) {
      super.tick();
      if (isRemoved()) return;
      if (onGround() || horizontalCollision || verticalCollision || tickCount > 80) {
        discard();
        return;
      }
      if (!level().getFluidState(blockPosition()).is(FluidTags.WATER)) return;
      water = blockPosition();
    }
    var fluid = level().getFluidState(water);
    if (!fluid.is(FluidTags.WATER)
        || !level().getBlockState(water).getCollisionShape(level(), water).isEmpty()
        || !level().getBlockState(water.above()).getCollisionShape(level(), water.above()).isEmpty()
        || !level().getFluidState(water.above()).isEmpty()) {
      discard();
      return;
    }
    setDeltaMovement(Vec3.ZERO);
    setPos(getX(), water.getY() + fluid.getHeight(level(), water) - 0.08, getZ());
  }
}
