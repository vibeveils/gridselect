package dev.gridselect.config;

import com.mojang.serialization.Codec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.Arrays;
import java.util.function.Consumer;

/**
 * Vanilla-style options screen (same widgets as Video Settings), so it is fully usable with Tab / arrow keys
 * and the narrator out of the box. Changes apply immediately and are saved when the screen closes.
 */
public class GridConfigScreen extends OptionsSubScreen {
	private static final String P = "gridselect.option.";

	public GridConfigScreen(Screen lastScreen) {
		super(lastScreen, Minecraft.getInstance().options, Component.translatable("gridselect.config.title"));
	}

	@Override
	protected void addOptions() {
		if (this.list == null) {
			return;
		}
		GridConfig c = GridConfig.get();

		this.list.addSmall(
				bool("replaceWorldList", c.replaceWorldList, v -> c.replaceWorldList = v),
				bool("replaceServerList", c.replaceServerList, v -> c.replaceServerList = v)
		);
		this.list.addSmall(
				enumOption("tileStyle", TileStyle.class, c.tileStyle, TileStyle::displayName, v -> c.tileStyle = v),
				intRange("tileWidth", GridConfig.Limits.TILE_WIDTH_MIN, GridConfig.Limits.TILE_WIDTH_MAX, c.tileWidth,
						v -> Component.translatable("gridselect.value.pixels", v), v -> c.tileWidth = v),
				intRange("tileSpacing", 0, GridConfig.Limits.SPACING_MAX, c.tileSpacing,
						v -> Component.translatable("gridselect.value.pixels", v), v -> c.tileSpacing = v),
				intRange("columns", 0, GridConfig.Limits.COLUMNS_MAX, c.columns,
						v -> v == 0 ? Component.translatable("gridselect.value.auto") : Component.literal(Integer.toString(v)),
						v -> c.columns = v),
				bool("stretchTiles", c.stretchTiles, v -> c.stretchTiles = v)
		);
		int widthSteps = GridConfig.Limits.CONTENT_WIDTH_MAX / GridConfig.Limits.CONTENT_WIDTH_STEP;
		int minSteps = GridConfig.Limits.CONTENT_WIDTH_MIN / GridConfig.Limits.CONTENT_WIDTH_STEP;
		this.list.addSmall(
				intRange("sideMargin", 0, GridConfig.Limits.MARGIN_MAX, c.sideMarginPercent,
						v -> Component.translatable("gridselect.value.percent", v), v -> c.sideMarginPercent = v),
				// Dragging the slider all the way to the right means "unlimited".
				intRange("maxContentWidth", minSteps, widthSteps + 1,
						c.maxContentWidth == 0 ? widthSteps + 1 : c.maxContentWidth / GridConfig.Limits.CONTENT_WIDTH_STEP,
						v -> v > widthSteps
								? Component.translatable("gridselect.value.unlimited")
								: Component.translatable("gridselect.value.pixels", v * GridConfig.Limits.CONTENT_WIDTH_STEP),
						v -> c.maxContentWidth = v > widthSteps ? 0 : v * GridConfig.Limits.CONTENT_WIDTH_STEP),
				intRange("guiScale", 0, GridConfig.Limits.GUI_SCALE_MAX, c.guiScale,
						v -> v == 0 ? Component.translatable("gridselect.value.gameScale") : Component.literal(Integer.toString(v)),
						v -> c.guiScale = v)
		);
		this.list.addSmall(
				bool("showBadges", c.showBadges, v -> c.showBadges = v),
				bool("expandOnHover", c.expandOnHover, v -> c.expandOnHover = v),
				bool("showTooltips", c.showTooltips, v -> c.showTooltips = v),
				bool("showDetailsBar", c.showDetailsBar, v -> c.showDetailsBar = v),
				bool("showServerAddresses", c.showServerAddresses, v -> c.showServerAddresses = v),
				bool("animations", c.animations, v -> c.animations = v)
		);
	}

	@Override
	public void removed() {
		GridConfig.save();
		super.removed();
	}

	// --- Option builders ------------------------------------------------------------------------

	private static <T> OptionInstance.TooltipSupplier<T> typedTooltip(String key) {
		return OptionInstance.cachedConstantTooltip(Component.translatable(P + key + ".tooltip"));
	}

	private static OptionInstance<Boolean> bool(String key, boolean initial, Consumer<Boolean> setter) {
		return new OptionInstance<>(
				P + key,
				typedTooltip(key),
				(caption, value) -> value ? CommonComponents.OPTION_ON : CommonComponents.OPTION_OFF,
				OptionInstance.BOOLEAN_VALUES,
				initial,
				value -> setter.accept(value)
		);
	}

	private static <E extends Enum<E>> OptionInstance<E> enumOption(String key, Class<E> type, E initial,
			java.util.function.Function<E, Component> names, Consumer<E> setter) {
		E[] values = type.getEnumConstants();
		Codec<E> codec = Codec.INT.xmap(i -> values[Math.floorMod(i, values.length)], Enum::ordinal);
		return new OptionInstance<>(
				P + key,
				typedTooltip(key),
				(caption, value) -> names.apply(value),
				new OptionInstance.Enum<>(Arrays.asList(values), codec),
				initial,
				value -> setter.accept(value)
		);
	}

	private static OptionInstance<Integer> intRange(String key, int min, int max, int initial,
			java.util.function.IntFunction<Component> valueText, Consumer<Integer> setter) {
		return new OptionInstance<>(
				P + key,
				typedTooltip(key),
				(caption, value) -> Options.genericValueLabel(caption, valueText.apply(value)),
				new OptionInstance.IntRange(min, max),
				Math.max(min, Math.min(max, initial)),
				value -> setter.accept(value)
		);
	}
}
