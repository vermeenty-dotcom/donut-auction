package nl.donutveiling.mixin;

import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Gives access to the (private) method that turns an entity into a render state. */
@Mixin(InventoryScreen.class)
public interface InventoryScreenInvoker {
    @Invoker("drawEntity")
    static EntityRenderState donutveiling$renderState(LivingEntity entity) {
        throw new AssertionError();
    }
}
