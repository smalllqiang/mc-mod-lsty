package moe.slq.lsty.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 示例客户端 Mixin：证明客户端源集的 Mixin 可用，什么也不做。
 * 不需要的话可以删掉，并同步移除 lsty.client.mixins.json 里的 "ExampleClientMixin"。
 */
@Mixin(Minecraft.class)
public class ExampleClientMixin {
	@Inject(at = @At("HEAD"), method = "run")
	private void lsty$onRun(CallbackInfo info) {
	}
}
