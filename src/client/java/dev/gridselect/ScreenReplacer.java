package dev.gridselect;

import dev.gridselect.config.GridConfig;
import dev.gridselect.gui.server.ServerGridScreen;
import dev.gridselect.gui.world.WorldGridScreen;
import dev.gridselect.mixin.JoinMultiplayerScreenAccessor;
import dev.gridselect.mixin.SelectWorldScreenAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

public final class ScreenReplacer {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");

	/** Vanilla screen instances the player explicitly asked to see ("Classic view"); never replaced. */
	private static final Set<Screen> KEEP_VANILLA = Collections.newSetFromMap(new WeakHashMap<>());

	private ScreenReplacer() {
	}

	public static Screen replace(Screen screen) {
		if (screen == null || KEEP_VANILLA.contains(screen)) {
			return screen;
		}
		GridConfig config = GridConfig.get();
		try {
			// Exact class checks: subclasses belong to other mods and are left alone.
			if (config.replaceWorldList && screen.getClass() == SelectWorldScreen.class) {
				return new WorldGridScreen(((SelectWorldScreenAccessor) screen).gridselect$getLastScreen());
			}
			if (config.replaceServerList && screen.getClass() == JoinMultiplayerScreen.class) {
				return new ServerGridScreen(((JoinMultiplayerScreenAccessor) screen).gridselect$getLastScreen());
			}
		} catch (RuntimeException e) {
			LOGGER.error("Grid Select could not replace {}, falling back to vanilla", screen.getClass().getName(), e);
		}
		return screen;
	}

	/** Opens the untouched vanilla world list. */
	public static void openVanillaWorlds(Screen lastScreen) {
		openVanilla(new SelectWorldScreen(lastScreen));
	}

	/** Opens the untouched vanilla server list. */
	public static void openVanillaServers(Screen lastScreen) {
		openVanilla(new JoinMultiplayerScreen(lastScreen));
	}

	private static void openVanilla(Screen screen) {
		KEEP_VANILLA.add(screen);
		Minecraft.getInstance().gui.setScreen(screen);
	}
}
