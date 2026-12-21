package nl.donutveiling;

import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.special.SpecialGuiElementRenderState;
import net.minecraft.client.render.item.ItemRenderState;

/** One floating item to draw: rendered sharp at full resolution, rotatable in 3D. */
public record SpinItemState(ItemRenderState item, float yaw, float tilt, float offsetY,
                            int x1, int y1, int x2, int y2, float scale,
                            ScreenRect scissorArea, ScreenRect bounds) implements SpecialGuiElementRenderState {
}
