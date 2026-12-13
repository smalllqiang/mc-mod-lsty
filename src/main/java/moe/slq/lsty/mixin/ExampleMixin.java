package moe.slq.lsty.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 示例 Mixin：证明 Mixin 基础设施可用，什么也不做。
 * 不需要的话可以删掉，并同步移除 lsty.mixins.json 里的 "ExampleMixin"。
 */
@Mixin(MinecraftServer.class)
public class ExampleMixin {
	@Inject(at = @At("HEAD"), method = "loadLevel")
	private void lsty$onLoadLevel(CallbackInfo info) {
	}
}
