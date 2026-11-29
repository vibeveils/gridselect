package dev.gridselect.gui.world;

import dev.gridselect.ScreenReplacer;
import dev.gridselect.config.GridConfig;
import dev.gridselect.config.WorldFilters;
import dev.gridselect.util.Reflect;
import net.minecraft.SharedConstants;
import net.minecraft.world.level.GameType;
import dev.gridselect.gui.GridScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Grid replacement for the vanilla "Select World" screen. */
public class WorldGridScreen extends GridScreen<WorldTile> {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");

	private @Nullable Button playButton;
	private @Nullable Button editButton;
	private @Nullable Button deleteButton;
	private @Nullable Button createButton;
	private int loadGeneration;

	public WorldGridScreen(Screen lastScreen) {
		super(Component.translatable("selectWorld.title"), lastScreen);
	}

	@Override
	protected Component gridName() {
		return Component.translatable("gridselect.grid.worlds");
	}

	@Override
	protected Component searchHint() {
		return Component.translatable("selectWorld.search");
	}

	@Override
	protected void addFooterButtons(int row1Y, int row2Y) {
		List<Button> row1 = this.footerButtons(row1Y, List.of(
				Button.builder(Component.translatable("selectWorld.select"), b -> this.play()),
				Button.builder(Component.translatable("selectWorld.create"), b -> this.create())
		));
		this.playButton = row1.get(0);
		this.createButton = row1.get(1);
		List<Button> row2 = this.footerButtons(row2Y, List.of(
				Button.builder(Component.translatable("selectWorld.edit"), b -> this.edit()),
				Button.builder(Component.translatable("selectWorld.delete"), b -> this.confirmDelete()),
				Button.builder(CommonComponents.GUI_BACK, b -> this.onClose())
		));
		this.editButton = row2.get(0);
		this.deleteButton = row2.get(1);
	}

	@Override
	protected void updateButtons(@Nullable WorldTile selected) {
		if (this.playButton == null || this.editButton == null || this.deleteButton == null) {
			return;
		}
		LevelSummary summary = selected != null ? selected.summary() : null;
		this.playButton.active = summary != null && summary.primaryActionActive();
		this.playButton.setMessage(summary != null ? summary.primaryActionMessage() : Component.translatable("selectWorld.select"));
		this.editButton.active = summary != null && summary.canEdit();
		this.deleteButton.active = summary != null && summary.canDelete();
	}

	@Override
	protected boolean matchesSearch(WorldTile tile, String search) {
		return super.matchesSearch(tile, search) || tile.summary().getLevelId().toLowerCase(Locale.ROOT).contains(search);
	}

	// ---------------------------------------------------------------------------------------------
	// Loading

	@Override
	protected void reload() {
		int generation = ++this.loadGeneration;
		if (this.grid != null) {
			this.grid.setPlaceholder(Component.translatable("gridselect.loading"));
		}
		LevelStorageSource source = this.minecraft.getLevelSource();
		try {
			LevelStorageSource.LevelCandidates candidates = source.findLevelCandidates();
			source.loadLevelSummaries(candidates).whenComplete((summaries, error) -> this.minecraft.execute(() -> {
				if (generation == this.loadGeneration) {
					this.onLoaded(summaries, error);
				}
			}));
		} catch (Exception e) {
			this.onLoaded(null, e);
		}
	}

	private void onLoaded(@Nullable List<LevelSummary> summaries, @Nullable Throwable error) {
		if (error != null || summaries == null) {
			LOGGER.error("Couldn't load level list", error);
			if (this.grid != null) {
				this.grid.setPlaceholder(Component.translatable("gridselect.world.loadFailed"));
			}
			this.setAllTiles(List.of());
			return;
		}
		// Start from vanilla's order (most recently played first); the grid applies the chosen sort on top.
		List<LevelSummary> sorted = new ArrayList<>(summaries);
		sorted.sort(Comparator.comparingLong(LevelSummary::getLastPlayed).reversed().thenComparing(LevelSummary::getLevelId));
		List<WorldTile> tiles = new ArrayList<>();
		for (int i = 0; i < sorted.size(); i++) {
			try {
				tiles.add(new WorldTile(this.minecraft, sorted.get(i), i));
			} catch (RuntimeException e) {
				LOGGER.warn("Skipping world {} in the grid", sorted.get(i).getLevelId(), e);
			}
		}
		if (this.grid != null) {
			this.grid.setPlaceholder(Component.translatable("gridselect.world.empty"));
		}
		this.setAllTiles(tiles);
		// Read play time, world age, size... in the background; the view re-sorts/filters as results arrive.
		java.nio.file.Path baseDir = this.minecraft.getLevelSource().getBaseDir();
		for (WorldTile tile : tiles) {
			LevelSummary summary = tile.summary();
			WorldStatsLoader.request(baseDir.resolve(summary.getLevelId()), summary.getLevelId(), summary.getLastPlayed(),
					id -> this.markViewDirty());
		}
		if (tiles.isEmpty() && this.createButton != null) {
			this.setFocused(this.createButton);
		}
	}

	// ---------------------------------------------------------------------------------------------
	// Sorting

	@Override
	protected boolean hasSorting() {
		return true;
	}

	@Override
	protected Component sortName() {
		return GridConfig.get().worldSort.displayName();
	}

	@Override
	protected Component orderLabel() {
		GridConfig c = GridConfig.get();
		return c.worldSort.orderName(c.worldSortDescending);
	}

	@Override
	protected boolean sortDescending() {
		return GridConfig.get().worldSortDescending;
	}

	@Override
	protected void cycleSort(boolean backwards) {
		GridConfig c = GridConfig.get();
		c.worldSort = c.worldSort.cycle(backwards);
		c.worldSortDescending = c.worldSort.defaultDescending;
	}

	@Override
	protected void toggleOrder() {
		GridConfig c = GridConfig.get();
		c.worldSortDescending = !c.worldSortDescending;
	}

	@Override
	protected Comparator<WorldTile> comparator() {
		GridConfig c = GridConfig.get();
		boolean desc = c.worldSortDescending;
		Comparator<WorldTile> byName = Comparator.comparing((WorldTile t) -> t.title().getString(), String.CASE_INSENSITIVE_ORDER)
				.thenComparing(t -> t.summary().getLevelId());
		java.util.function.Function<WorldTile, Long> key = switch (c.worldSort) {
			case NAME -> null;
			case CREATED -> t -> t.stats().createdMillis();
			case PLAY_TIME -> t -> t.stats().playTimeTicks();
			case WORLD_AGE -> t -> t.stats().worldAgeTicks();
			case SIZE -> t -> t.stats().sizeBytes();
			case GAME_MODE -> t -> (long) gameModeRank(t);
			case DIFFICULTY -> t -> t.isHardcore() ? 4L : t.difficulty() == null ? null : (long) t.difficulty().ordinal();
			case VERSION -> t -> t.stats().dataVersion() == null ? null : t.stats().dataVersion().longValue();
			default -> t -> t.summary().getLastPlayed();
		};
		if (key == null) {
			return desc ? byName.reversed() : byName;
		}
		// Snapshot the keys first: stats can arrive from another thread mid-sort, which would upset the sort.
		java.util.Map<WorldTile, Long> keys = new java.util.IdentityHashMap<>();
		for (WorldTile tile : this.allTiles()) {
			keys.put(tile, key.apply(tile));
		}
		return (a, b) -> {
			Long x = keys.get(a);
			Long y = keys.get(b);
			if (x == null || y == null) {
				// Unknown values always go last, whichever direction is chosen
				return x == null && y == null ? byName.compare(a, b) : x == null ? 1 : -1;
			}
			int result = desc ? Long.compare(y, x) : Long.compare(x, y);
			return result != 0 ? result : byName.compare(a, b);
		};
	}

	private static int gameModeRank(WorldTile tile) {
		if (tile.isHardcore()) {
			return 1;
		}
		return switch (tile.gameType()) {
			case SURVIVAL -> 0;
			case CREATIVE -> 2;
			case ADVENTURE -> 3;
			default -> 4;
		};
	}

	// ---------------------------------------------------------------------------------------------
	// Filters

	@Override
	protected boolean hasFilters() {
		return true;
	}

	@Override
	protected int activeFilterCount() {
		return GridConfig.get().worldFilters.activeCount();
	}

	@Override
	protected void openFilters() {
		this.minecraft.gui.setScreen(new WorldFilterScreen(this));
	}

	@Override
	protected void clearFilters() {
		GridConfig.get().worldFilters.reset();
	}

	@Override
	protected boolean passesFilters(WorldTile tile) {
		WorldFilters f = GridConfig.get().worldFilters;
		if (f.activeCount() == 0) {
			return true;
		}
		LevelSummary summary = tile.summary();
		WorldStats stats = tile.stats();
		boolean modeOk = switch (f.mode) {
			case ANY -> true;
			case HARDCORE -> tile.isHardcore();
			case SURVIVAL -> !tile.isHardcore() && tile.gameType() == GameType.SURVIVAL;
			case CREATIVE -> tile.gameType() == GameType.CREATIVE;
			case ADVENTURE -> tile.gameType() == GameType.ADVENTURE;
			case SPECTATOR -> tile.gameType() == GameType.SPECTATOR;
		};
		boolean difficultyOk = f.difficulty.isAny() || tile.difficulty() == null
				|| tile.difficulty().name().equals(f.difficulty.name());
		boolean versionOk = true;
		if (f.version != WorldFilters.Version.ANY) {
			String current = currentVersionName();
			if (current != null) {
				boolean same = current.equals(tile.versionName());
				versionOk = f.version == WorldFilters.Version.CURRENT ? same : !same;
			}
		}
		return modeOk && difficultyOk && versionOk
				&& f.cheats.test(tile.cheats())
				&& f.experimental.test(summary.isExperimental())
				&& f.playTime.test(stats.playTimeTicks())
				&& f.worldAge.test(stats.worldAgeDays())
				&& f.lastPlayed.test(summary.getLastPlayed(), System.currentTimeMillis())
				&& f.size.test(stats.sizeBytes());
	}

	private static @Nullable String currentVersionName() {
		Object name = Reflect.call(SharedConstants.getCurrentVersion(), "name", "getName");
		return name instanceof String s ? s : null;
	}

	// ---------------------------------------------------------------------------------------------
	// Actions

	@Override
	public void activate(WorldTile tile) {
		this.play();
	}

	@Override
	public void delete(WorldTile tile) {
		this.confirmDelete();
	}

	private void play() {
		WorldTile tile = this.selectedTile();
		if (tile == null || !tile.summary().primaryActionActive()) {
			return;
		}
		String kind = tile.summary().getClass().getSimpleName();
		if (kind.contains("Symlink") || kind.contains("Corrupted")) {
			// Vanilla shows special warning screens for these; let it handle them.
			ScreenReplacer.openVanillaWorlds(this.lastScreen);
			return;
		}
		this.minecraft.createWorldOpenFlows().openWorld(tile.summary().getLevelId(), () -> this.minecraft.gui.setScreen(this));
	}

	private void create() {
		CreateWorldScreen.openFresh(this.minecraft, () -> this.minecraft.gui.setScreen(this));
	}

	private void edit() {
		WorldTile tile = this.selectedTile();
		if (tile == null || !tile.summary().canEdit()) {
			return;
		}
		String levelId = tile.summary().getLevelId();
		LevelStorageSource.LevelStorageAccess access;
		try {
			access = this.minecraft.getLevelSource().validateAndCreateAccess(levelId);
		} catch (Exception e) {
			LOGGER.warn("Couldn't access world {}; opening the vanilla list instead", levelId, e);
			ScreenReplacer.openVanillaWorlds(this.lastScreen);
			return;
		}
		try {
			this.minecraft.gui.setScreen(EditWorldScreen.create(this.minecraft, access, saved -> {
				access.safeClose();
				this.minecraft.gui.setScreen(this);
			}));
		} catch (Exception e) {
			access.safeClose();
			LOGGER.warn("Couldn't open the edit screen for {}", levelId, e);
		}
	}

	private void confirmDelete() {
		WorldTile tile = this.selectedTile();
		if (tile == null || !tile.summary().canDelete()) {
			return;
		}
		String levelId = tile.summary().getLevelId();
		this.minecraft.gui.setScreen(new ConfirmScreen(
				confirmed -> {
					if (confirmed) {
						this.deleteWorld(levelId);
					}
					this.minecraft.gui.setScreen(this);
				},
				Component.translatable("selectWorld.deleteQuestion"),
				Component.translatable("selectWorld.deleteWarning", tile.title()),
				Component.translatable("selectWorld.deleteButton"),
				CommonComponents.GUI_CANCEL));
	}

	private void deleteWorld(String levelId) {
		try (LevelStorageSource.LevelStorageAccess access = this.minecraft.getLevelSource().createAccess(levelId)) {
			access.deleteLevel();
		} catch (Exception e) {
			LOGGER.error("Failed to delete world {}", levelId, e);
		}
	}

	@Override
	protected void openClassic() {
		ScreenReplacer.openVanillaWorlds(this.lastScreen);
	}
}
