package moe.slq.lsty.client;

import moe.slq.lsty.client.highlight.HighlightManager;
import net.fabricmc.api.ClientModInitializer;

public class LstyModClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		HighlightManager.init();
	}
}
