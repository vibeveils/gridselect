package dev.gridselect.compat;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.gridselect.config.GridConfigScreen;

/** Only loaded by Mod Menu, so Mod Menu stays an optional dependency. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return GridConfigScreen::new;
	}
}
