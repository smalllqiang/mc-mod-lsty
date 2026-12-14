package moe.slq.lsty.client.mixin;

import moe.slq.lsty.client.highlight.HighlightManager;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 原版实体描边颜色取自 {@link Entity#getTeamColor()}；查询命中时替换成查询颜色。
 * 这个方法在客户端只被实体描边使用，所以不会影响队伍颜色显示。
 */
@Mixin(Entity.class)
public abstract class EntityGlowMixin {
	@Inject(method = "getTeamColor", at = @At("RETURN"), cancellable = true)
	private void lsty$getTeamColor(CallbackInfoReturnable<Integer> cir) {
		Integer color = HighlightManager.getInstance().getEntityGlowColor((Entity) (Object) this);
		if (color != null) {
			cir.setReturnValue(color);
		}
	}
}
