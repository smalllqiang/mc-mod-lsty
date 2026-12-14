package moe.slq.lsty.client.mixin;

import moe.slq.lsty.client.highlight.HighlightManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 客户端方块变化（服务端 BlockUpdate、预测放置等）后让相关查询尽快重扫。
 */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@Inject(
			method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
			at = @At("HEAD")
	)
	private void lsty$onSetBlock(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
		HighlightManager.getInstance().onBlockChanged((ClientLevel) (Object) this, pos);
	}
}
