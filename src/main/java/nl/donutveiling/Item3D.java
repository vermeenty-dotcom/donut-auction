package nl.donutveiling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import nl.donutveiling.mixin.DrawContextAccessor;
import org.joml.Matrix3x2fStack;

/** Draws a big item: sharp, same size + centred for every item, real 3D spin. Falls back to 2D. */
public final class Item3D {
    private Item3D() {}

    private static boolean failed = false;

    public static void draw(DrawContext ctx, ItemStack stack, int cx, int cy, int size, float yaw, float tilt) {
        draw(ctx, stack, cx, cy, size, yaw, tilt, 0f);
    }

    /** @param size item size in GUI pixels (16 = normal inventory size) */
    public static void draw(DrawContext ctx, ItemStack stack, int cx, int cy, int size, float yaw, float tilt, float offsetY) {
        if (stack.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (VeilingConfig.INSTANCE.render3D && !failed && mc.player != null) {
            try {
                ItemRenderState irs = new ItemRenderState();
                mc.getItemModelManager().updateForNonLivingEntity(irs, stack, ItemDisplayContext.GUI, mc.player);
                int half = (int) Math.ceil(size * 0.78f + Math.abs(offsetY)) + 2;
                int x1 = cx - half, y1 = cy - half, x2 = cx + half, y2 = cy + half;
                ScreenRect bounds = SpecialGuiElementRenderState.createBounds(x1, y1, x2, y2, null);
                ((DrawContextAccessor) ctx).donutveiling$state().addSpecialElement(
                        new SpinItemState(irs, yaw, tilt, offsetY, x1, y1, x2, y2, size, null, bounds));
                return;
            } catch (Throwable t) {
                failed = true;
                System.err.println("[DonutAuction] 3D item failed, using 2D: " + t);
            }
        }
        draw2D(ctx, stack, cx, cy + offsetY, size, yaw);
    }

    /** 2D fallback: whole-number scale only, never stretched. */
    public static void draw2D(DrawContext ctx, ItemStack stack, float cx, float cy, int size, float yaw) {
        int scale = Math.max(1, Math.round(size / 16f));
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(cx, cy);
        m.scale(scale, scale);
        ctx.drawItem(stack, -8, -8);
        m.popMatrix();
    }
}
