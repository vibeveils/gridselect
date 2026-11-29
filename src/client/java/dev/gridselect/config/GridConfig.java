package dev.gridselect.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * All user-adjustable settings. Stored as JSON in config/gridselect.json.
 * Fields are public so Gson can (de)serialise them directly; always call {@link #sanitize()} after edits.
 */
public final class GridConfig {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("gridselect.json");

	private static GridConfig instance = new GridConfig();

	// --- Where the grid is used -------------------------------------------------------------
	public boolean replaceWorldList = true;
	public boolean replaceServerList = true;

	// --- Tiles ---------------------------------------------------------------------------------
	public TileStyle tileStyle = TileStyle.CARD;
	/** Preferred tile width in (scaled) GUI pixels. */
	public int tileWidth = 150;
	/** Gap between tiles in GUI pixels. */
	public int tileSpacing = 6;
	/** 0 = as many columns as fit, otherwise a fixed column count. */
	public int columns = 0;
	/** Grow tiles so each row fills the available width. */
	public boolean stretchTiles = true;

	// --- Page layout ---------------------------------------------------------------------------
	/** Empty space on each side of the page, as a percentage of the screen width. */
	public int sideMarginPercent = 4;
	/** Maximum width of the grid, in GUI pixels. 0 = unlimited. Stops tiles spreading across ultrawide screens. */
	public int maxContentWidth = 960;
	/** GUI scale used by these screens only. 0 = same as the game's GUI scale. */
	public int guiScale = 0;

	// --- Information ---------------------------------------------------------------------------
	public boolean showBadges = true;
	/** Reveal extra details on a tile while it is hovered or selected. */
	public boolean expandOnHover = true;
	/** Show a full-detail tooltip after hovering a tile briefly. */
	public boolean showTooltips = true;
	/** Show a details bar for the selected tile above the buttons. */
	public boolean showDetailsBar = true;
	/** Show server addresses in details (off by default so streams/screenshots don't leak them). */
	public boolean showServerAddresses = false;
	/** Smooth hover/selection animations. */
	public boolean animations = true;

	// --- Sorting -------------------------------------------------------------------------------
	public WorldSort worldSort = WorldSort.LAST_PLAYED;
	public boolean worldSortDescending = true;
	public ServerSort serverSort = ServerSort.CUSTOM;
	public boolean serverSortDescending = false;

	// --- Filters (worlds) ------------------------------------------------------------------------
	public WorldFilters worldFilters = new WorldFilters();

	public static GridConfig get() {
		return instance;
	}

	public static void load() {
		if (Files.isRegularFile(FILE)) {
			try (Reader reader = Files.newBufferedReader(FILE)) {
				GridConfig loaded = GSON.fromJson(reader, GridConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			} catch (IOException | JsonParseException e) {
				LOGGER.warn("Could not read {}, using defaults", FILE, e);
			}
		}
		instance.sanitize();
		save();
	}

	public static void save() {
		instance.sanitize();
		try {
			Files.createDirectories(FILE.getParent());
			try (Writer writer = Files.newBufferedWriter(FILE)) {
				GSON.toJson(instance, writer);
			}
		} catch (IOException e) {
			LOGGER.warn("Could not save {}", FILE, e);
		}
	}

	public void sanitize() {
		if (tileStyle == null) tileStyle = TileStyle.CARD;
		if (worldSort == null) worldSort = WorldSort.LAST_PLAYED;
		if (serverSort == null) serverSort = ServerSort.CUSTOM;
		if (worldFilters == null) worldFilters = new WorldFilters();
		worldFilters.sanitize();
		tileWidth = clamp(tileWidth, Limits.TILE_WIDTH_MIN, Limits.TILE_WIDTH_MAX);
		tileSpacing = clamp(tileSpacing, 0, Limits.SPACING_MAX);
		columns = clamp(columns, 0, Limits.COLUMNS_MAX);
		sideMarginPercent = clamp(sideMarginPercent, 0, Limits.MARGIN_MAX);
		maxContentWidth = maxContentWidth <= 0 ? 0 : clamp(maxContentWidth, Limits.CONTENT_WIDTH_MIN, Limits.CONTENT_WIDTH_MAX);
		guiScale = clamp(guiScale, 0, Limits.GUI_SCALE_MAX);
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}

	public static final class Limits {
		public static final int TILE_WIDTH_MIN = 80;
		public static final int TILE_WIDTH_MAX = 320;
		public static final int SPACING_MAX = 20;
		public static final int COLUMNS_MAX = 12;
		public static final int MARGIN_MAX = 30;
		public static final int CONTENT_WIDTH_MIN = 320;
		public static final int CONTENT_WIDTH_MAX = 4000;
		/** Slider step for the max content width option. */
		public static final int CONTENT_WIDTH_STEP = 40;
		public static final int GUI_SCALE_MAX = 8;

		private Limits() {
		}
	}
}
