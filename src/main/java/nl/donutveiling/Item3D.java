package nl.donutveiling;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.entity.state.EntityRenderState;
import nl.donutveiling.mixin.InventoryScreenInvoker;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Tekent een item scherp en echt 3D (draaibaar) door het op het hoofd van een
 * onzichtbare armor stand te zetten en die als "entity" in de GUI te tekenen.
 * Als dat uitstaat of mislukt, valt het terug op een scherpe 2D-versie.
 */
public final class Item3D {
    private Item3D() {}

    private static ArmorStandEntity stand;
    private static ClientWorld standWorld;
    private static boolean failed = false;

    private static ArmorStandEntity stand(ItemStack stack) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world == null) return null;
        if (stand == null || standWorld != mc.world) {
            stand = new ArmorStandEntity(mc.world, 0, 0, 0);
            stand.setInvisible(true);
            standWorld = mc.world;
        }
        if (!ItemStack.areEqual(stand.getEquippedStack(EquipmentSlot.HEAD), stack)) {
            stand.equipStack(EquipmentSlot.HEAD, stack.copy());
        }
        stand.setYaw(0);
        stand.setBodyYaw(0);
        stand.setHeadYaw(0);
        stand.setPitch(0);
        return stand;
    }

    /**
     * @param size  ongeveer de breedte van het item in GUI-pixels
     * @param yaw   draaiing om de verticale as (radialen)
     */
    public static void draw(DrawContext ctx, ItemStack stack, int cx, int cy, int size, float yaw, float tilt) {
        draw(ctx, stack, cx, cy, size, yaw, tilt, 0f);
    }

    /** @param offsetY smooth (sub-pixel) vertical offset in GUI pixels */
    public static void draw(DrawContext ctx, ItemStack stack, int cx, int cy, int size, float yaw, float tilt, float offsetY) {
        if (stack.isEmpty()) return;
        if (VeilingConfig.INSTANCE.render3D && !failed) {
            try {
                ArmorStandEntity e = stand(stack);
                if (e != null) {
                    int half = (int) (size * 0.95f) + 2 + (int) Math.ceil(Math.abs(offsetY));
                    float pxPerBlock = size / 0.62f * VeilingConfig.INSTANCE.item3DScale;
                    Quaternionf rot = new Quaternionf().rotateZ((float) Math.PI).rotateX(tilt).rotateY((float) Math.PI + yaw);
                    Vector3f tr = new Vector3f(0, VeilingConfig.INSTANCE.item3DHeadY + offsetY / pxPerBlock, 0);
                    EntityRenderState st = InventoryScreenInvoker.donutveiling$renderState(e);
                    ctx.addEntity(st, pxPerBlock, tr, rot, null, cx - half, cy - half, cx + half, cy + half);
                    return;
                }
            } catch (Throwable t) {
                failed = true;
                System.err.println("[DonutAuction] 3D item rendering failed, using 2D: " + t);
            }
        }
        draw2D(ctx, stack, cx, cy + offsetY, size, yaw);
    }

    /** Scherpe 2D-versie: alleen hele schaal-getallen, niet uitgerekt. */
    public static void draw2D(DrawContext ctx, ItemStack stack, float cx, float cy, int size, float yaw) {
        int scale = Math.max(1, Math.round(size / 16f));
        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(cx, cy);
        if (yaw != 0) m.rotate(yaw);
        m.scale(scale, scale);
        ctx.drawItem(stack, -8, -8);
        m.popMatrix();
    }
}
