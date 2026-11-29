package dev.gridselect;

import dev.gridselect.config.GridConfig;
import net.fabricmc.api.ClientModInitializer;

public class GridSelectClient implements ClientModInitializer {
	public static final String MOD_ID = "gridselect";

	@Override
	public void onInitializeClient() {
		GridConfig.load();
	}
}
