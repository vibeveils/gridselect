package dev.gridselect.gui;

import dev.gridselect.config.GridConfig;
import dev.gridselect.config.GridConfigScreen;
import dev.gridselect.mixin.GuiGraphicsExtractorAccessor;
import dev.gridselect.util.Reflect;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared layout for the world and server grid screens:
 * <pre>
 *   Title
 *   [ search box ] [layout] [classic]
 *   ======================================== (grid, scrolls)
 *   details bar for the selected tile
 *   [ primary ] [ secondary ]          (row 1)
 *   [  a  ] [  b  ] [  c  ] [ back ]   (row 2)
 * </pre>
 * <p>
 * Supports its own GUI scale: everything is laid out in a "virtual" coordinate space of {@code width / uiScale},
 * drawn through a scaled pose and fed scaled mouse coordinates, so the rest of the game keeps its own GUI scale.
 */
public abstract class GridScreen<T extends GridTile> extends Screen implements TileGrid.Actions<T> {
	protected static final int BUTTON_HEIGHT = 20;
	private static final int HEADER_HEIGHT = 48;
	private static final int FOOTER_HEIGHT = 56;
	private static final int DETAILS_HEIGHT = 24;

	protected final Screen lastScreen;
	protected @Nullable TileGrid<T> grid;
	protected @Nullable EditBox searchBox;
	private String searchText = "";
	private final List<T> allTiles = new ArrayList<>();
	/** True until the tiles have been (re)loaded for the current visit to this screen. */
	private boolean needsReload = true;
	/** Selection to restore after reloading (e.g. coming back from the edit screen). */
	private @Nullable String rememberedKey;

	private @Nullable Button sortButton;
	private @Nullable Button orderButton;
	private @Nullable Button clearFiltersButton;
	private int visibleCount;
	private volatile boolean viewDirty;
	private long lastRefresh;

	/** Ratio between the game's GUI scale and ours. 1 = unchanged. */
	private float uiScale = 1.0F;
	/** Layout size in our own scaled coordinates. */
	protected int layoutWidth;
	protected int layoutHeight;
	/** Horizontal page area after margins / max width. */
	protected int pageLeft;
	protected int pageWidth;

	protected GridScreen(Component title, Screen lastScreen) {
		super(title);
		this.lastScreen = lastScreen;
	}

	// ---------------------------------------------------------------------------------------------
	// Subclass hooks

	protected abstract Component gridName();

	protected abstract Component searchHint();

	/** Add the footer buttons. Row y positions are supplied; use {@link #footerButtons} to lay them out. */
	protected abstract void addFooterButtons(int row1Y, int row2Y);

	/** Called when the tile list should be refreshed from disk / network. */
	protected abstract void reload();

	/** Opens the untouched vanilla screen. */
	protected abstract void openClassic();

	/** Matches a tile against the search text (already lower-cased). */
	protected boolean matchesSearch(T tile, String search) {
		return tile.title().getString().toLowerCase(java.util.Locale.ROOT).contains(search);
	}

	protected abstract void updateButtons(@Nullable T selected);

	// ---------------------------------------------------------------------------------------------
	// Init / layout

	@Override
	protected void init() {
		try {
			this.initGrid();
		} catch (RuntimeException | LinkageError e) {
			// Never leave the player on a broken, empty screen: log it and fall back to the vanilla list.
			org.slf4j.LoggerFactory.getLogger("Grid Select").error("Grid Select screen failed to open; showing the vanilla list instead", e);
			this.minecraft.execute(this::openClassic);
		}
	}

	private void initGrid() {
		this.uiScale = computeUiScale();
		this.layoutWidth = Math.max(1, (int) Math.ceil(this.width / this.uiScale));
		this.layoutHeight = Math.max(1, (int) Math.ceil(this.height / this.uiScale));

		GridConfig config = GridConfig.get();
		int margin = this.layoutWidth * config.sideMarginPercent / 100;
		this.pageWidth = Math.max(200, this.layoutWidth - margin * 2);
		if (config.maxContentWidth > 0) {
			this.pageWidth = Math.min(this.pageWidth, config.maxContentWidth);
		}
		this.pageWidth = Math.min(this.pageWidth, this.layoutWidth);
		this.pageLeft = (this.layoutWidth - this.pageWidth) / 2;

		// Header row: [Sort: ...][order]  [ search ]  [filters][clear]  [layout][classic]
		boolean sorting = this.hasSorting();
		boolean filtering = this.hasFilters();
		int step = BUTTON_HEIGHT + 4;
		int sortWidth = 112;
		int leftPart = sorting ? sortWidth + 4 + step : 0;
		int rightPart = 4 + (filtering ? 2 * step : 0) + 2 * step;
		int searchWidth = Math.max(80, Math.min(220, this.pageWidth - leftPart - rightPart - 4));
		int rowX = this.layoutWidth / 2 - (leftPart + searchWidth + rightPart) / 2;

		this.sortButton = null;
		this.orderButton = null;
		this.clearFiltersButton = null;
		if (sorting) {
			this.sortButton = this.addRenderableWidget(new LabelButton(rowX, 22, sortWidth, BUTTON_HEIGHT, this.sortButtonLabel(),
					() -> Component.translatable("gridselect.sort.tooltip"), () -> this.uiScale,
					b -> this.onSortPressed(), java.util.function.Supplier::get));
			this.orderButton = this.addRenderableWidget(new LabelButton(rowX + sortWidth + 4, 22, BUTTON_HEIGHT, BUTTON_HEIGHT,
					this.orderArrow(), this::orderLabel, () -> this.uiScale, b -> this.onOrderPressed(),
					defaultNarration -> Component.translatable("narration.button", this.orderLabel())));
		}

		int searchX = rowX + leftPart;
		EditBox oldSearch = this.searchBox;
		this.searchBox = new EditBox(this.font, searchX, 22, searchWidth, BUTTON_HEIGHT, oldSearch, this.searchHint());
		this.searchBox.setHint(this.searchHint());
		this.searchBox.setResponder(text -> {
			this.searchText = text;
			this.refreshView(true);
		});
		this.addRenderableWidget(this.searchBox);

		int iconX = searchX + searchWidth + 4;
		if (filtering) {
			this.addRenderableWidget(new IconButton(iconX, 22, BUTTON_HEIGHT, IconButton.Icon.FILTER,
					Component.translatable("gridselect.button.filters"), () -> this.uiScale, b -> this.openFilters()));
			this.clearFiltersButton = this.addRenderableWidget(new IconButton(iconX + step, 22, BUTTON_HEIGHT, IconButton.Icon.CLEAR,
					Component.translatable("gridselect.button.clearFilters"), () -> this.uiScale, b -> {
						this.clearFilters();
						GridConfig.save();
						this.refreshView(true);
					}));
			iconX += 2 * step;
		}
		this.addRenderableWidget(new IconButton(iconX, 22, BUTTON_HEIGHT, IconButton.Icon.LAYOUT,
				Component.translatable("gridselect.button.layout"), () -> this.uiScale,
				b -> this.minecraft.gui.setScreen(new GridConfigScreen(this).openAt(GridConfigScreen.LAYOUT))));
		this.addRenderableWidget(new IconButton(iconX + step, 22, BUTTON_HEIGHT, IconButton.Icon.CLASSIC,
				Component.translatable("gridselect.button.classic"), () -> this.uiScale,
				b -> this.openClassic()));

		// Grid
		int gridTop = HEADER_HEIGHT;
		int gridBottom = this.layoutHeight - FOOTER_HEIGHT - (config.showDetailsBar ? DETAILS_HEIGHT : 0);
		if (this.grid == null) {
			this.grid = new TileGrid<>(this.minecraft, this.gridName(), this, () -> this.uiScale, this.isReorderable());
		}
		this.grid.setBounds(0, gridTop, this.layoutWidth, Math.max(20, gridBottom - gridTop), this.pageLeft, this.pageWidth);
		this.addRenderableWidget(this.grid);

		this.addFooterButtons(this.layoutHeight - 52, this.layoutHeight - 28);
		this.refreshView(true);
		this.updateButtons(this.grid.getSelected());

		if (this.needsReload) {
			this.needsReload = false;
			this.reload();
		}
	}

	@Override
	protected void setInitialFocus() {
		// Start on the grid so arrow keys + Enter work immediately; typing jumps to the search box.
		if (this.grid != null && !this.grid.getTiles().isEmpty()) {
			this.setInitialFocus(this.grid);
		} else if (this.searchBox != null) {
			this.setInitialFocus(this.searchBox);
		}
	}

	protected boolean isReorderable() {
		return false;
	}

	/** Lays out a centered row of buttons like vanilla's footers: 308px wide in total, 4px gaps. */
	protected List<Button> footerButtons(int y, List<Button.Builder> builders) {
		int count = builders.size();
		int rowWidth = Math.min(this.layoutWidth - 8, 308);
		int each = Math.max(30, (rowWidth - (count - 1) * 4) / count);
		int x = this.layoutWidth / 2 - (each * count + (count - 1) * 4) / 2;
		List<Button> buttons = new ArrayList<>();
		for (Button.Builder builder : builders) {
			Button button = builder.bounds(x, y, each, BUTTON_HEIGHT).build();
			this.addRenderableWidget(button);
			buttons.add(button);
			x += each + 4;
		}
		return buttons;
	}

	private float computeUiScale() {
		int desired = GridConfig.get().guiScale;
		if (desired <= 0) {
			return 1.0F;
		}
		Object gameScale = Reflect.call(this.minecraft.getWindow(), "getGuiScale");
		if (!(gameScale instanceof Number number) || number.doubleValue() <= 0) {
			return 1.0F;
		}
		float ratio = (float) (desired / number.doubleValue());
		// Keep at least a 320x200 layout so everything still fits.
		float maxRatio = Math.min(this.width / 320.0F, this.height / 200.0F);
		return Math.max(0.25F, Math.min(ratio, Math.max(maxRatio, 0.25F)));
	}

	public float getUiScale() {
		return this.uiScale;
	}

	// ---------------------------------------------------------------------------------------------
	// Tiles

	protected void setAllTiles(List<T> tiles) {
		for (T old : this.allTiles) {
			if (!tiles.contains(old)) {
				old.close();
			}
		}
		this.allTiles.clear();
		this.allTiles.addAll(tiles);
		this.refreshView(true);
		if (this.rememberedKey != null && this.grid != null) {
			this.grid.selectByKey(this.rememberedKey);
			this.rememberedKey = null;
		}
		// Once there is something to pick, put keyboard focus on the grid unless the player is typing a search.
		if (this.grid != null && !this.grid.getTiles().isEmpty() && this.getFocused() == this.searchBox
				&& this.searchText.isEmpty()) {
			this.setFocused(this.grid);
		}
	}

	protected List<T> allTiles() {
		return this.allTiles;
	}

	/**
	 * Re-applies search, filters and sorting.
	 *
	 * @param scrollToSelection false for background refreshes (e.g. new ping results) so the view doesn't jump
	 */
	protected void refreshView(boolean scrollToSelection) {
		this.viewDirty = false;
		this.lastRefresh = net.minecraft.util.Util.getMillis();
		if (this.grid == null) {
			return;
		}
		String search = this.searchText.trim().toLowerCase(java.util.Locale.ROOT);
		List<T> visible = new ArrayList<>();
		for (T tile : this.allTiles) {
			if ((search.isEmpty() || this.matchesSearch(tile, search)) && this.passesFilters(tile)) {
				visible.add(tile);
			}
		}
		java.util.Comparator<T> comparator = this.comparator();
		if (comparator != null) {
			visible.sort(comparator);
		}
		this.visibleCount = visible.size();
		this.grid.setTiles(visible, scrollToSelection);
		if (visible.isEmpty() && !this.allTiles.isEmpty()) {
			this.grid.setPlaceholder(Component.translatable(this.activeFilterCount() > 0 ? "gridselect.noMatchesFiltered" : "gridselect.noMatches"));
		}
		if (this.clearFiltersButton != null) {
			this.clearFiltersButton.active = this.activeFilterCount() > 0;
		}
	}

	/** Asks for a {@link #refreshView} soon (throttled), e.g. after background data arrived. Safe from any thread. */
	protected void markViewDirty() {
		this.viewDirty = true;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.viewDirty && net.minecraft.util.Util.getMillis() - this.lastRefresh > 400L) {
			this.refreshView(false);
		}
	}

	// ---------------------------------------------------------------------------------------------
	// Sorting / filtering hooks (both off by default)

	protected boolean hasSorting() {
		return false;
	}

	/** Name of the current sort key, e.g. "Last Played". */
	protected Component sortName() {
		return Component.empty();
	}

	/** Human description of the current direction, e.g. "Newest first". */
	protected Component orderLabel() {
		return Component.empty();
	}

	protected boolean sortDescending() {
		return false;
	}

	protected void cycleSort(boolean backwards) {
	}

	protected void toggleOrder() {
	}

	/** Full comparator for the current sort, or null to keep the natural order. */
	protected java.util.@Nullable Comparator<T> comparator() {
		return null;
	}

	protected boolean hasFilters() {
		return false;
	}

	protected int activeFilterCount() {
		return 0;
	}

	protected void openFilters() {
	}

	protected void clearFilters() {
	}

	protected boolean passesFilters(T tile) {
		return true;
	}

	private Component sortButtonLabel() {
		return Component.translatable("gridselect.sort.button", this.sortName());
	}

	private Component orderArrow() {
		return Component.literal(this.sortDescending() ? "\u2193" : "\u2191");
	}

	private void onSortPressed() {
		this.cycleSort(this.minecraft.hasShiftDown());
		this.afterSortChange();
	}

	private void onOrderPressed() {
		this.toggleOrder();
		this.afterSortChange();
	}

	private void afterSortChange() {
		GridConfig.save();
		if (this.sortButton != null) {
			this.sortButton.setMessage(this.sortButtonLabel());
		}
		if (this.orderButton != null) {
			this.orderButton.setMessage(this.orderArrow());
		}
		this.refreshView(true);
		this.onSortChanged();
	}

	/** Called after the sort key or direction changed. */
	protected void onSortChanged() {
	}

	protected @Nullable T selectedTile() {
		return this.grid == null ? null : this.grid.getSelected();
	}

	@Override
	public void selectionChanged(@Nullable T tile) {
		this.updateButtons(tile);
	}

	@Override
	public void removed() {
		T selected = this.selectedTile();
		this.rememberedKey = selected != null ? selected.key() : null;
		this.needsReload = true;
		for (T tile : this.allTiles) {
			tile.close();
		}
		this.allTiles.clear();
		if (this.grid != null) {
			this.grid.setTiles(List.of());
		}
		super.removed();
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.lastScreen);
	}

	// ---------------------------------------------------------------------------------------------
	// Rendering (scaled)

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		// Widgets read the mouse from the graphics object, so give it our scaled position while we draw.
		GuiGraphicsExtractorAccessor mouse = (GuiGraphicsExtractorAccessor) g;
		int realX = mouse.gridselect$getMouseX();
		int realY = mouse.gridselect$getMouseY();
		mouse.gridselect$setMouseX((int) Math.floor(realX / this.uiScale));
		mouse.gridselect$setMouseY((int) Math.floor(realY / this.uiScale));
		g.pose().pushMatrix();
		g.pose().scale(this.uiScale, this.uiScale);

		try {
			super.extractRenderState(g);
			g.centeredText(this.font, this.title, this.layoutWidth / 2, 8, 0xFFFFFFFF);
			this.extractCount(g);
			if (GridConfig.get().showDetailsBar) {
				this.extractDetailsBar(g);
			}
			this.extractExtras(g, g.mouseX(), g.mouseY());
		} finally {
			g.pose().popMatrix();
			mouse.gridselect$setMouseX(realX);
			mouse.gridselect$setMouseY(realY);
		}
	}

	/** "5 of 20 shown (2 filters)" at the top right of the page, only when something is hidden. */
	private void extractCount(GuiGraphicsExtractor g) {
		int total = this.allTiles.size();
		int filters = this.activeFilterCount();
		if (total == 0 || (this.visibleCount == total && filters == 0)) {
			return;
		}
		Component text = filters > 0
				? Component.translatable("gridselect.count.filtered", this.visibleCount, total, filters)
				: Component.translatable("gridselect.count", this.visibleCount, total);
		int right = this.pageLeft + this.pageWidth - 4;
		g.text(this.font, text, right - this.font.width(text), 8, 0xFFA0A0A0, false);
	}

	/** Draws a one/two line summary of the selected tile between the grid and the buttons. */
	private void extractDetailsBar(GuiGraphicsExtractor g) {
		T tile = this.selectedTile();
		int top = this.layoutHeight - FOOTER_HEIGHT - DETAILS_HEIGHT + 3;
		int left = this.pageLeft + 4;
		int width = this.pageWidth - 8;
		if (tile == null) {
			g.centeredText(this.font, this.noSelectionText(), this.layoutWidth / 2, top + 5, 0xFF808080);
			return;
		}
		List<Component> details = tile.details();
		Component first = details.isEmpty() ? tile.subtitle() : details.get(0);
		Component joined = details.size() > 1 ? joinRest(details) : tile.subtitle();
		Component headline = tile.title().copy().append(Component.literal("  ")).append(first.copy().withColor(0xFFC0C0C0));
		g.text(this.font, dev.gridselect.util.Draw.ellipsize(this.font, headline, width), left, top, 0xFFFFFFFF, true);
		FormattedCharSequence second = dev.gridselect.util.Draw.ellipsize(this.font, joined, width);
		g.text(this.font, second, left, top + 11, 0xFF9A9A9A, false);
	}

	private static Component joinRest(List<Component> details) {
		var out = Component.empty();
		for (int i = 1; i < details.size(); i++) {
			if (i > 1) {
				out.append(Component.literal("  •  "));
			}
			out.append(details.get(i));
		}
		return out;
	}

	/** Shown in the details bar when nothing is selected. */
	protected Component noSelectionText() {
		return Component.translatable("gridselect.details.none");
	}

	/** Extra drawing in layout coordinates (e.g. "Scanning for LAN games"). */
	protected void extractExtras(GuiGraphicsExtractor g, int mouseX, int mouseY) {
	}

	protected int gridBottom() {
		return this.grid == null ? this.layoutHeight : this.grid.getBottom();
	}

	// ---------------------------------------------------------------------------------------------
	// Input (scaled)

	private MouseButtonEvent scaled(MouseButtonEvent event) {
		if (this.uiScale == 1.0F) {
			return event;
		}
		return new MouseButtonEvent(event.x() / this.uiScale, event.y() / this.uiScale, event.buttonInfo());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(this.scaled(event), doubleClick);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return super.mouseReleased(this.scaled(event));
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return super.mouseDragged(this.scaled(event), dragX / this.uiScale, dragY / this.uiScale);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return super.mouseScrolled(mouseX / this.uiScale, mouseY / this.uiScale, scrollX, scrollY);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		super.mouseMoved(mouseX / this.uiScale, mouseY / this.uiScale);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		// Ctrl+F jumps to the search box from anywhere
		if (this.searchBox != null && this.minecraft.hasControlDown() && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
			this.setFocused(this.searchBox);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		// Type-to-search: printable characters typed while the grid is focused go to the search box.
		GuiEventListener focused = this.getFocused();
		if (this.searchBox != null && focused == this.grid) {
			String typed = event.codepointAsString();
			if (!typed.isBlank()) {
				this.setFocused(this.searchBox);
				return this.searchBox.charTyped(event);
			}
		}
		return super.charTyped(event);
	}
}
