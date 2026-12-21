package nl.donutveiling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.render.SpecialGuiElementRenderer;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Quaternionf;

/** Draws an item like in the inventory (same size and centre for every item), but big, sharp and in 3D. */
public class SpinItemRenderer extends SpecialGuiElementRenderer<SpinItemState> {
    public SpinItemRenderer(VertexConsumerProvider.Immediate vertexConsumers) {
        super(vertexConsumers);
    }

    @Override
    public Class<SpinItemState> getElementClass() {
        return SpinItemState.class;
    }

    @Override
    protected String getName() {
        return "donutauction_spin_item";
    }

    /** Put the item in the middle of its box (default is the bottom, made for entities). */
    @Override
    protected float getYOffset(int height, int windowScaleFactor) {
        return height / 2f;
    }

    @Override
    protected void render(SpinItemState s, MatrixStack matrices) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (s.offsetY() != 0) matrices.translate(0f, -s.offsetY() / s.scale(), 0f); // up/down float
        // half turn so the front faces you (like in the inventory)
        matrices.multiply(new Quaternionf().rotateY((float) Math.PI).rotateX(-s.tilt()).rotateY(s.yaw()));
        mc.gameRenderer.getDiffuseLighting().setShaderLights(
                s.item().isSideLit() ? DiffuseLighting.Type.ITEMS_3D : DiffuseLighting.Type.ITEMS_FLAT);
        s.item().render(matrices, mc.gameRenderer.getEntityRenderCommandQueue(),
                LightmapTextureManager.MAX_LIGHT_COORDINATE, OverlayTexture.DEFAULT_UV, 0);
        mc.gameRenderer.getEntityRenderDispatcher().render();
        this.vertexConsumers.draw();
    }
}
