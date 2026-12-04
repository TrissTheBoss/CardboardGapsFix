package compat.cardboard.mixin;

import java.util.HashMap;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.cardboardpowered.bridge.world.level.LevelBridge;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = ItemStack.class, remap = false)
@SuppressWarnings("removal")
abstract class ItemUseCaptureMixin {
    @WrapMethod(method = "useOn", require = 1)
    private InteractionResult compat$scopeCapture(UseOnContext context, Operation<InteractionResult> original) {
        if (context.getLevel().isClientSide()) {
            return original.call(context);
        }
        var level = (LevelBridge) context.getLevel();
        var captured = level.getCapturedBlockStates_BF();
        boolean wasCapturing = level.isCaptureBlockStates_BF();
        // A placement listener can re-enter while capture is temporarily paused.
                var parent = captured.isEmpty() ? null : new HashMap<>(captured);
        captured.clear();
        try {
            return original.call(context);
        } finally {
            captured.clear();
            if (parent != null) {
                captured.putAll(parent);
            }
            level.setCaptureBlockStates_BF(wasCapturing);
        }
    }
}
