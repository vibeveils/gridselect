package dev.gridselect.gui.world;

import com.mojang.serialization.Codec;
import dev.gridselect.config.GridConfig;
import dev.gridselect.config.WorldFilters;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Filters for the world grid, built from vanilla option widgets so it works with Tab / arrow keys and the narrator.
 * Each button cycles through its choices (Shift+click / Shift+Enter cycles backwards, as in vanilla).
 */
public class WorldFilterScreen extends OptionsSubScreen {
	public WorldFilterScreen(Screen lastScreen) {
		super(lastScreen, Minecraft.getInstance().options, Component.translatable("gridselect.filters.title"));
	}

	@Override
	protected void addOptions() {
		if (this.list == null) {
			return;
		}
		WorldFilters f = GridConfig.get().worldFilters;
		this.list.addSmall(
				choice("mode", WorldFilters.Mode.class, f.mode, v -> f.mode = v),
				choice("difficulty", WorldFilters.DifficultyChoice.class, f.difficulty, v -> f.difficulty = v),
				choice("cheats", WorldFilters.Toggle.class, f.cheats, v -> f.cheats = v),
				choice("experimental", WorldFilters.Toggle.class, f.experimental, v -> f.experimental = v),
				choice("playTime", WorldFilters.PlayTime.class, f.playTime, v -> f.playTime = v),
				choice("worldAge", WorldFilters.WorldAge.class, f.worldAge, v -> f.worldAge = v),
				choice("lastPlayed", WorldFilters.LastPlayed.class, f.lastPlayed, v -> f.lastPlayed = v),
				choice("size", WorldFilters.Size.class, f.size, v -> f.size = v),
				choice("version", WorldFilters.Version.class, f.version, v -> f.version = v)
		);
	}

	@Override
	public void removed() {
		GridConfig.save();
		super.removed();
	}

	private static <E extends Enum<E> & WorldFilters.Choice> OptionInstance<E> choice(String key, Class<E> type, E initial, Consumer<E> setter) {
		E[] values = type.getEnumConstants();
		Codec<E> codec = Codec.INT.xmap(i -> values[Math.floorMod(i, values.length)], Enum::ordinal);
		return new OptionInstance<>(
				"gridselect.filter." + key,
				OptionInstance.cachedConstantTooltip(Component.translatable("gridselect.filter." + key + ".tooltip")),
				(caption, value) -> value.displayName(),
				new OptionInstance.Enum<>(Arrays.asList(values), codec),
				initial,
				value -> setter.accept(value)
		);
	}
}
