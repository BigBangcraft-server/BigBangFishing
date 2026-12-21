import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomModelData;

public final class RodPreview extends Screen implements ClientModInitializer {
  boolean cast;
  final boolean visual = Boolean.getBoolean("preview.visual");
  int frames;

  public RodPreview() {
    super(Component.literal("Vara do Porto dos Sinos"));
  }

  public void onInitializeClient() {
    ClientTickEvents.END_CLIENT_TICK.register(mc -> {
      if (mc.getOverlay() == null && mc.screen != this && mc.level == null) {
        ItemProperties.register(
            Items.FISHING_ROD,
            ResourceLocation.withDefaultNamespace("cast"),
            (stack, world, entity, seed) -> cast ? 1f : 0f);
        mc.setScreen(this);
      }
    });
  }

  @Override
  public void render(GuiGraphics gfx, int mx, int my, float delta) {
    gfx.fill(0, 0, width, height, 0xff102431);
    gfx.drawCenteredString(
        font,
        visual ? "Vara do Porto dos Sinos" : "Sem recursos do Addons",
        width / 2,
        9,
        0xffffd482);
    var stack = new ItemStack(Items.FISHING_ROD);
    stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(731301));
    for (int i = 0; i < 4; i++) {
      cast = i % 2 == 1;
      int x = width * (i * 2 + 1) / 8, y = height / 2;
      gfx.fill(
          x - width / 8 + 2, 27, x + width / 8 - 2, height - 20, i < 2 ? 0xff28485a : 0xff1d3847);
      var render = minecraft.getItemRenderer();
      var model = render.getModel(stack, null, null, 0);
      String actual = model.getParticleIcon().contents().name().toString();
      String expected =
          (visual ? "bigminecraftaddons:item/fishing/porto" : "minecraft:item/fishing_rod")
              + (cast ? "_cast" : "");
      if (!actual.equals(expected)) throw new AssertionError(actual + " != " + expected);
      var pose = gfx.pose();
      pose.pushPose();
      pose.translate(x, y, 120);
      if (i < 2) {
        float size = Math.min(width / 5, height / 2) / 16f;
        pose.scale(size, size, 1);
        gfx.renderItem(stack, -8, -8);
      } else {
        float size = Math.min(width / 4, height / 2);
        pose.scale(size, -size, size);
        pose.translate(-0.035, -0.09, 0);
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(48));
        var buffers = minecraft.renderBuffers().bufferSource();
        render.render(
            stack,
            ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
            false,
            pose,
            buffers,
            15728880,
            OverlayTexture.NO_OVERLAY,
            model);
        buffers.endBatch();
      }
      pose.popPose();
      gfx.drawCenteredString(font, i < 2 ? "Inventário" : "Mão direita", x, 33, 0xffe7ffff);
      gfx.drawCenteredString(font, cast ? "Arremessada" : "Recolhida", x, height - 15, 0xff6fe9d6);
    }
    gfx.flush();
    if (++frames == 6) {
      try (var pixels = Screenshot.takeScreenshot(minecraft.getMainRenderTarget())) {
        pixels.writeToFile(Path.of("../docs/" + (visual ? "cliente" : "vanilla") + ".png"));
      } catch (Exception e) {
        throw new RuntimeException(e);
      }
      minecraft.stop();
    }
  }
}
