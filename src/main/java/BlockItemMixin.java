package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import compat.cardboard.PlacementDispatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.event.block.BlockPlaceEvent;
import org.cardboardpowered.bridge.world.level.LevelBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = BlockItem.class, remap = false)
abstract class BlockItemMixin {
    @WrapMethod(method = "place", require = 1)
    private InteractionResult compat$finishPlacement(BlockPlaceContext context,
            Operation<InteractionResult> original) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) {
            return original.call(context);
        }
        LevelBridge bridge = (LevelBridge) level;
        if (!bridge.isCaptureBlockStates_BF()) {
            return original.call(context);
        }
        try (PlacementDispatch placement = new PlacementDispatch(bridge, context.getPlayer(), context.replacingClickedOnBlock()
                        ? context.getClickedPos() : context.getClickedPos().relative(context.getClickedFace().getOpposite()))) {
            return original.call(context);
        }
    }
}

@Mixin(value = CraftEventFactory.class, remap = false)
abstract class BlockPlaceEventMixin {
    @Inject(method = "callBlockPlaceEvent(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lorg/bukkit/block/BlockState;Lnet/minecraft/core/BlockPos;)Lorg/bukkit/event/block/BlockPlaceEvent;",
            at = @At("HEAD"), require = 1)
    private static void compat$recordDispatch(ServerLevel level, Player player,
            InteractionHand hand, BlockState replaced, BlockPos against,
            CallbackInfoReturnable<BlockPlaceEvent> callback) {
        var block = replaced.getBlock();
        PlacementDispatch.beforeDispatch(level, player, new BlockPos(block.getX(), block.getY(), block.getZ()));
    }

    @ModifyVariable(method = "callBlockPlaceEvent(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lorg/bukkit/block/BlockState;Lnet/minecraft/core/BlockPos;)Lorg/bukkit/event/block/BlockPlaceEvent;",
            at = @At("HEAD"), argsOnly = true, require = 1)
    private static BlockPos compat$clickedBlock(BlockPos original, ServerLevel level, Player player) {
        return PlacementDispatch.clickedBlock(level, player, original);
    }

    @WrapOperation(method = "callBlockPlaceEvent(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;Lorg/bukkit/block/BlockState;Lnet/minecraft/core/BlockPos;)Lorg/bukkit/event/block/BlockPlaceEvent;",
            at = @At(value = "INVOKE", target = "Lorg/bukkit/event/block/BlockPlaceEvent;callEvent()Z"), require = 1)
    private static boolean compat$dispatchOutsideCapture(BlockPlaceEvent event, Operation<Boolean> original,
            ServerLevel level) {
        var bridge = (LevelBridge) level;
        boolean capturing = bridge.isCaptureBlockStates_BF();
        bridge.setCaptureBlockStates_BF(false);
        try {
            return original.call(event);
        } finally {
            bridge.setCaptureBlockStates_BF(capturing);
        }
    }
}
