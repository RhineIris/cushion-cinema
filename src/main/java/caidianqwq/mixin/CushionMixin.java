package caidianqwq.mixin;

import net.minecraft.world.entity.decoration.Cushion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps only the display cushions stable while they intentionally overlap full blocks. */
@Mixin(Cushion.class)
public abstract class CushionMixin {
	@Inject(method = "survives", at = @At("HEAD"), cancellable = true)
	private void caidianqwq$keepEmbeddedDisplayPixels(CallbackInfoReturnable<Boolean> callback) {
		Cushion cushion = (Cushion) (Object) this;
		if (cushion.entityTags().contains("caidianqwq_palette")) {
			callback.setReturnValue(true);
		}
	}
}
