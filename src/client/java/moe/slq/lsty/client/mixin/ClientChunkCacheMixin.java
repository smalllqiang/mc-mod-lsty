package moe.slq.lsty.client.mixin;

import moe.slq.lsty.client.highlight.HighlightManager;
import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 服务端重发整块区块数据时，旧结果可能已经过期，需要重扫。
 */
@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {
	@Inject(
			method = "replaceWithPacketData(IILnet/minecraft/network/protocol/game/ClientboundLevelChunkPacketData;)Lnet/minecraft/world/level/chunk/LevelChunk;",
			at = @At("RETURN")
	)
	private void lsty$afterReplaceWithPacketData(
			int chunkX,
			int chunkZ,
			ClientboundLevelChunkPacketData data,
			CallbackInfoReturnable<LevelChunk> cir
	) {
		if (cir.getReturnValue() != null) {
			HighlightManager.getInstance().onChunkDataReplaced(chunkX, chunkZ);
		}
	}
}
