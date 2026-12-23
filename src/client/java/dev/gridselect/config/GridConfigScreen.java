package dev.gridselect.config;

import java.util.List;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Settings: what the grids show, and how they are laid out. Changes apply immediately. */
public class GridConfigScreen extends OptionsMenu<GridConfig> {
	private static final String P = "gridselect.option.";
	/** Slider position after the widest page width; stored as 0. */
	private static final int UNLIMITED = GridConfig.Limits.CONTENT_WIDTH_MAX + GridConfig.Limits.CONTENT_WIDTH_STEP;

	public static final int CONTENTS = 0;
	public static final int LAYOUT = 1;

	public GridConfigScreen(Screen lastScreen) {
		super(lastScreen, Component.translatable("gridselect.config.title"), GridConfig.get(), new GridConfig());
	}

	@Override
	protected void addPages() {
		this.page(t("tab.contents"))
				.section(t("section.use"))
				.toggle(name("replaceWorldList"), tip("replaceWorldList"), c -> c.replaceWorldList, (c, v) -> c.replaceWorldList = v)
				.toggle(name("replaceServerList"), tip("replaceServerList"), c -> c.replaceServerList, (c, v) -> c.replaceServerList = v)
				.section(t("section.tiles"))
				.toggle(name("showBadges"), tip("showBadges"), c -> c.showBadges, (c, v) -> c.showBadges = v)
				.toggle(name("expandOnHover"), tip("expandOnHover"), c -> c.expandOnHover, (c, v) -> c.expandOnHover = v)
				.toggle(name("showTooltips"), tip("showTooltips"), c -> c.showTooltips, (c, v) -> c.showTooltips = v)
				.toggle(name("showDetailsBar"), tip("showDetailsBar"), c -> c.showDetailsBar, (c, v) -> c.showDetailsBar = v)
				.toggle(name("showServerAddresses"), tip("showServerAddresses"), c -> c.showServerAddresses, (c, v) -> c.showServerAddresses = v)
				.toggle(name("animations"), tip("animations"), c -> c.animations, (c, v) -> c.animations = v);

		this.page(t("tab.layout"))
				.section(t("section.tileLayout"))
				.choice(name("tileStyle"), tip("tileStyle"), List.of(TileStyle.values()), TileStyle::displayName, c -> c.tileStyle, (c, v) -> c.tileStyle = v)
				.slider(name("tileWidth"), tip("tileWidth"), range(GridConfig.Limits.TILE_WIDTH_MIN, GridConfig.Limits.TILE_WIDTH_MAX, 5),
						v -> value("pixels", v), c -> c.tileWidth, (c, v) -> c.tileWidth = v)
				.slider(name("columns"), tip("columns"), range(0, GridConfig.Limits.COLUMNS_MAX, 1),
						v -> v == 0 ? value("auto") : Component.literal(Integer.toString(v)), c -> c.columns, (c, v) -> c.columns = v)
				.slider(name("tileSpacing"), tip("tileSpacing"), range(0, GridConfig.Limits.SPACING_MAX, 1),
						v -> value("pixels", v), c -> c.tileSpacing, (c, v) -> c.tileSpacing = v)
				.toggle(name("stretchTiles"), tip("stretchTiles"), c -> c.stretchTiles, (c, v) -> c.stretchTiles = v)
				.section(t("section.page"))
				.slider(name("sideMargin"), tip("sideMargin"), range(0, GridConfig.Limits.MARGIN_MAX, 1),
						v -> value("percent", v), c -> c.sideMarginPercent, (c, v) -> c.sideMarginPercent = v)
				.slider(name("maxContentWidth"), tip("maxContentWidth"),
						range(GridConfig.Limits.CONTENT_WIDTH_MIN, UNLIMITED, GridConfig.Limits.CONTENT_WIDTH_STEP),
						v -> v >= UNLIMITED ? value("unlimited") : value("pixels", v),
						c -> c.maxContentWidth == 0 ? UNLIMITED : c.maxContentWidth,
						(c, v) -> c.maxContentWidth = v >= UNLIMITED ? 0 : v)
				.slider(name("guiScale"), tip("guiScale"), range(0, GridConfig.Limits.GUI_SCALE_MAX, 1),
						v -> v == 0 ? value("gameScale") : Component.literal(Integer.toString(v)), c -> c.guiScale, (c, v) -> c.guiScale = v);
	}

	@Override
	protected void save() {
		GridConfig.save();
	}

	private static Component t(String key) {
		return Component.translatable("gridselect.config." + key);
	}

	private static Component name(String key) {
		return Component.translatable(P + key);
	}

	private static Component tip(String key) {
		return Component.translatable(P + key + ".tooltip");
	}

	private static Component value(String key, Object... args) {
		return Component.translatable("gridselect.value." + key, args);
	}
}
