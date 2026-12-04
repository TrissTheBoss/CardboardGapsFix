package compat.cardboard.mixin;

import java.util.Set;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import org.bukkit.craftbukkit.inventory.CraftMetaFirework;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = CraftMetaFirework.class, remap = false)
public interface FireworkMetaInvoker {
    @Invoker("<init>")
    static CraftMetaFirework compat$fromComponents(DataComponentPatch patch,
            Set<DataComponentType<?>> extraComponents) {
        throw new AssertionError("Mixin invoker was not applied");
    }
}
