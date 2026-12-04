package compat.cardboard.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.bukkit.craftbukkit.entity.CraftFirework;
import org.bukkit.inventory.ItemType;
import org.bukkit.inventory.meta.ItemMeta;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = CraftFirework.class, remap = false)
abstract class FireworkMixin {
    @WrapOperation(method = "getFireworkMeta", at = @At(value = "INVOKE",
            target = "Lorg/bukkit/craftbukkit/inventory/CraftItemStack;getItemMeta(Lnet/minecraft/world/item/ItemStack;Lorg/bukkit/inventory/ItemType;)Lorg/bukkit/inventory/meta/ItemMeta;"), require = 1)
    private ItemMeta compat$getFireworkMeta(ItemStack stack, ItemType type, Operation<ItemMeta> original) {
        ItemMeta meta = original.call(stack, type);
        // The entity API requires a mutable firework meta, even for an unmodified rocket.
        return meta != null ? meta : FireworkMetaInvoker.compat$fromComponents(stack.getComponentsPatch(), null);
    }

    @WrapOperation(method = "applyFireworkEffect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/FireworkRocketEntity;getItem()Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private ItemStack compat$ensureRocketItem(FireworkRocketEntity rocket, Operation<ItemStack> original) {
        ItemStack stack = original.call(rocket);
        // CraftFirework applies the meta and syncs this stack after the call.
        return stack.isEmpty() ? new ItemStack(Items.FIREWORK_ROCKET) : stack;
    }
}
