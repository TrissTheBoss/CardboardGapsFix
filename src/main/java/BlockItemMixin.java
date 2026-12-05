package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import compat.cardboard.PlacementDispatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockPlaceEvent;
import org.cardboardpowered.bridge.world.level.LevelBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BlockItem.class, remap = false)
abstract class BlockItemMixin {
    @WrapMethod(method = "place", require = 1)
    private InteractionResult compat$scopePlacement(BlockPlaceContext context, Operation<InteractionResult> original) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null
                || !((LevelBridge) level).isCaptureBlockStates_BF()) {
            return original.call(context);
        }
        try (var placement = new PlacementDispatch(context)) {
            return original.call(context);
        }
    }

    @WrapOperation(method = "place", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean compat$beginPlacement(BlockItem item, BlockPlaceContext context, BlockState state,
            Operation<Boolean> original) {
        PlacementDispatch.begin(context);
        return original.call(item, context, state);
    }

    @Inject(method = "place", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/Block;setPlacedBy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;)V", shift = At.Shift.AFTER),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/level/block/state/BlockState;getSoundType()Lnet/minecraft/world/level/block/SoundType;")
    }, cancellable = true, require = 2)
    private void compat$finishPlacement(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> callback) {
        if (!PlacementDispatch.finish()) callback.setReturnValue(InteractionResult.FAIL);
    }
}

@Mixin(value = Level.class, remap = false)
abstract class PlacementSnapshotMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At("HEAD"), require = 1)
    private void compat$snapshot(BlockPos pos, BlockState state, int flags, int recursion,
            CallbackInfoReturnable<Boolean> callback) {
        if ((Object) this instanceof ServerLevel level) PlacementDispatch.capture(level, pos);
    }
}

@Mixin(value = CraftEventFactory.class, remap = false)
abstract class BlockPlaceEventMixin {
    @WrapOperation(method = "callBlockPlaceEvent(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lorg/bukkit/block/BlockState;Lnet/minecraft/core/BlockPos;)Lorg/bukkit/event/block/BlockPlaceEvent;",
            at = @At(value = "INVOKE", target = "Lorg/bukkit/event/block/BlockPlaceEvent;callEvent()Z"), require = 1)
    private static boolean compat$dispatchOutsideCapture(BlockPlaceEvent event, Operation<Boolean> original,
            ServerLevel level, Player player) {
        if (PlacementDispatch.deferEvent(level, player)) {
            // Cardboard's early event is provisional until vanilla finishes placing all blocks.
            event.setBuild(true);
            return true;
        }
        var bridge = (LevelBridge) level;
        boolean capturing = bridge.isCaptureBlockStates_BF();
        bridge.setCaptureBlockStates_BF(false);
        try {
            return original.call(PlacementDispatch.combineEvent(event));
        } finally {
            bridge.setCaptureBlockStates_BF(capturing);
        }
    }
}
