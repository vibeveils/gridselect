package dev.gridselect.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import dev.gridselect.config.GridConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * A scrollable grid of tiles that behaves like a single focusable widget, the same way vanilla's selection lists do:
 * <ul>
 *     <li>Tab / Shift+Tab moves focus between the grid and the screen's other widgets.</li>
 *     <li>Arrow keys move the selection; at the edge of the grid they hand focus back to the screen so the player can
 *     arrow up to the search box or down to the buttons.</li>
 *     <li>Enter / Space activates, Delete deletes, Home / End / Page Up / Page Down jump, Shift+arrows reorder
 *     (where supported).</li>
 *     <li>The selected tile and its position are announced by the narrator.</li>
 * </ul>
 */
public class TileGrid<T extends GridTile> extends AbstractWidget {
	public interface Actions<T> {
		void selectionChanged(@Nullable T tile);

		void activate(T tile);

		default void delete(T tile) {
		}

		/** Move the tile at {@code from} to {@code to}. Return true if the order changed. */
		default boolean move(T tile, int from, int to) {
			return false;
		}
	}

	private static final Identifier MENU_LIST_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/menu_list_background.png");
	private static final Identifier INWORLD_MENU_LIST_BACKGROUND = Identifier.withDefaultNamespace("textures/gui/inworld_menu_list_background.png");
	private static final Identifier HEADER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/header_separator.png");
	private static final Identifier FOOTER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/footer_separator.png");
	private static final Identifier INWORLD_HEADER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/inworld_header_separator.png");
	private static final Identifier INWORLD_FOOTER_SEPARATOR = Identifier.withDefaultNamespace("textures/gui/inworld_footer_separator.png");
	private static final Identifier SCROLLER = Identifier.withDefaultNamespace("widget/scroller");
	private static final Identifier SCROLLER_BACKGROUND = Identifier.withDefaultNamespace("widget/scroller_background");

	private static final int SCROLLBAR_WIDTH = 6;
	private static final int PAD_TOP = 6;
	private static final int PAD_BOTTOM = 6;
	private static final int MIN_TILE_WIDTH = 64;
	private static final long TOOLTIP_DELAY_MS = 550L;

	private final Minecraft minecraft;
	private final Font font;
	private final Actions<T> actions;
	private final DoubleSupplier uiScale;
	private final boolean reorderable;

	private List<T> tiles = List.of();
	private int selected = -1;
	private double scroll;
	private boolean draggingScrollbar;
	private @Nullable Component placeholder;

	// Layout (screen coordinates)
	private int contentLeft;
	private int contentWidth;
	private int columns = 1;
	private int tileWidth = 100;
	private int tileHeight = 60;
	private int gap = 4;
	private int originX;

	// Hover / animation
	private int hovered = -1;
	private long hoverStart;
	private long lastFrame;
	private final Map<GridTile, float[]> animation = new IdentityHashMap<>();

	public TileGrid(Minecraft minecraft, Component name, Actions<T> actions, DoubleSupplier uiScale, boolean reorderable) {
		super(0, 0, 100, 100, name);
		this.minecraft = minecraft;
		this.font = minecraft.font;
		this.actions = actions;
		this.uiScale = uiScale;
		this.reorderable = reorderable;
	}

	// ---------------------------------------------------------------------------------------------
	// Data

	public void setTiles(List<T> newTiles) {
		this.setTiles(newTiles, true);
	}

	public void setTiles(List<T> newTiles, boolean scrollToSelection) {
		String selectedKey = this.getSelected() != null ? this.getSelected().key() : null;
		this.tiles = List.copyOf(newTiles);
		this.animation.keySet().retainAll(new java.util.HashSet<>(this.tiles));
		int newSelection = -1;
		if (selectedKey != null) {
			for (int i = 0; i < this.tiles.size(); i++) {
				if (this.tiles.get(i).key().equals(selectedKey)) {
					newSelection = i;
					break;
				}
			}
		}
		this.selected = newSelection;
		this.hovered = -1;
		this.relayout();
		if (this.selected >= 0 && scrollToSelection) {
			this.ensureVisible(this.selected);
		}
		this.actions.selectionChanged(this.getSelected());
	}

	public List<T> getTiles() {
		return this.tiles;
	}

	public @Nullable T getSelected() {
		return this.selected >= 0 && this.selected < this.tiles.size() ? this.tiles.get(this.selected) : null;
	}

	public void setSelected(int index) {
		int clamped = this.tiles.isEmpty() ? -1 : Mth.clamp(index, 0, this.tiles.size() - 1);
		if (clamped != this.selected) {
			this.selected = clamped;
			this.actions.selectionChanged(this.getSelected());
		}
		if (clamped >= 0) {
			this.ensureVisible(clamped);
		}
	}

	public void selectByKey(String key) {
		for (int i = 0; i < this.tiles.size(); i++) {
			if (this.tiles.get(i).key().equals(key)) {
				this.setSelected(i);
				return;
			}
		}
	}

	/** Text shown when there are no tiles (e.g. "Loading..." or "No worlds match"). */
	public void setPlaceholder(@Nullable Component placeholder) {
		this.placeholder = placeholder;
	}

	// ---------------------------------------------------------------------------------------------
	// Layout

	/** Sets the widget bounds (full width band) and the narrower area tiles are laid out in. */
	public void setBounds(int x, int y, int width, int height, int contentLeft, int contentWidth) {
		this.setX(x);
		this.setY(y);
		this.setWidth(width);
		this.setHeight(height);
		this.contentLeft = contentLeft;
		this.contentWidth = contentWidth;
		this.relayout();
	}

	public void relayout() {
		GridConfig config = GridConfig.get();
		this.gap = config.tileSpacing;
		int available = Math.max(MIN_TILE_WIDTH, this.contentWidth - SCROLLBAR_WIDTH - 4);
		int preferred = Math.min(config.tileWidth, available);

		if (config.columns > 0) {
			this.columns = config.columns;
		} else {
			this.columns = Math.max(1, (available + this.gap) / (preferred + this.gap));
		}
		// Never let a fixed column count squash tiles below a usable size.
		while (this.columns > 1 && (available - this.gap * (this.columns - 1)) / this.columns < MIN_TILE_WIDTH) {
			this.columns--;
		}

		if (config.columns > 0 || config.stretchTiles) {
			this.tileWidth = (available - this.gap * (this.columns - 1)) / this.columns;
		} else {
			this.tileWidth = preferred;
		}
		this.tileHeight = TileRenderer.tileHeight(config.tileStyle, this.tileWidth, config.showBadges);
		int gridWidth = this.columns * this.tileWidth + (this.columns - 1) * this.gap;
		this.originX = this.contentLeft + (available - gridWidth) / 2;
		this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
	}

	public int getColumns() {
		return this.columns;
	}

	private int rows() {
		return (this.tiles.size() + this.columns - 1) / this.columns;
	}

	private int contentHeight() {
		int rows = this.rows();
		return rows == 0 ? 0 : PAD_TOP + rows * this.tileHeight + (rows - 1) * this.gap + PAD_BOTTOM;
	}

	private double maxScroll() {
		return Math.max(0, this.contentHeight() - this.getHeight());
	}

	private int tileX(int index) {
		return this.originX + (index % this.columns) * (this.tileWidth + this.gap);
	}

	private int tileTop(int index) {
		return PAD_TOP + (index / this.columns) * (this.tileHeight + this.gap);
	}

	private int tileY(int index) {
		return this.getY() + this.tileTop(index) - (int) Math.round(this.scroll);
	}

	private void ensureVisible(int index) {
		int top = this.tileTop(index);
		if (top - PAD_TOP < this.scroll) {
			this.scroll = top - PAD_TOP;
		} else if (top + this.tileHeight + PAD_BOTTOM > this.scroll + this.getHeight()) {
			this.scroll = top + this.tileHeight + PAD_BOTTOM - this.getHeight();
		}
		this.scroll = Mth.clamp(this.scroll, 0.0, this.maxScroll());
	}

	private int indexAt(double mouseX, double mouseY) {
		if (!this.isMouseOver(mouseX, mouseY) || this.tiles.isEmpty()) {
			return -1;
		}
		double localX = mouseX - this.originX;
		double localY = mouseY - this.getY() + this.scroll - PAD_TOP;
		if (localX < 0 || localY < 0) {
			return -1;
		}
		int col = (int) (localX / (this.tileWidth + this.gap));
		int row = (int) (localY / (this.tileHeight + this.gap));
		if (col >= this.columns || localX - col * (this.tileWidth + this.gap) >= this.tileWidth
				|| localY - row * (this.tileHeight + this.gap) >= this.tileHeight) {
			return -1;
		}
		int index = row * this.columns + col;
		return index < this.tiles.size() ? index : -1;
	}

	private int scrollbarX() {
		return Math.min(this.getRight() - SCROLLBAR_WIDTH, this.contentLeft + this.contentWidth - SCROLLBAR_WIDTH);
	}

	private boolean scrollbarVisible() {
		return this.maxScroll() > 0;
	}

	private int scrollbarThumbHeight() {
		int h = this.getHeight();
		return Mth.clamp((int) ((float) (h * h) / Math.max(1, this.contentHeight())), 32, Math.max(32, h - 8));
	}

	// ---------------------------------------------------------------------------------------------
	// Rendering

	@Override
	protected void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
		GridConfig config = GridConfig.get();
		boolean inWorld = this.minecraft.level != null;
		int x = this.getX();
		int y = this.getY();
		int w = this.getWidth();
		int h = this.getHeight();

		// Same list background + separators as vanilla's selection lists
		g.blit(RenderPipelines.GUI_TEXTURED, inWorld ? INWORLD_MENU_LIST_BACKGROUND : MENU_LIST_BACKGROUND,
				x, y, (float) this.getRight(), (float) (this.getBottom() + (int) this.scroll), w, h, 32, 32);

		// Animations
		long now = Util.getMillis();
		float dt = this.lastFrame == 0 ? 1.0F : Math.min(0.1F, (now - this.lastFrame) / 1000.0F);
		this.lastFrame = now;
		float approach = config.animations ? Math.min(1.0F, dt * 14.0F) : 1.0F;

		int hoverIndex = this.indexAt(mouseX, mouseY);
		if (hoverIndex != this.hovered) {
			this.hovered = hoverIndex;
			this.hoverStart = now;
		}

		@Nullable Component badgeTooltip = null;
		g.enableScissor(x, y, x + w, y + h);
		if (!this.tiles.isEmpty()) {
			int firstRow = Math.max(0, (int) ((this.scroll - PAD_TOP) / (this.tileHeight + this.gap)));
			int lastRow = (int) ((this.scroll + h) / (this.tileHeight + this.gap)) + 1;
			int first = firstRow * this.columns;
			int last = Math.min(this.tiles.size() - 1, (lastRow + 1) * this.columns - 1);
			for (int i = first; i <= last; i++) {
				T tile = this.tiles.get(i);
				tile.onVisible();
				boolean isHovered = i == hoverIndex;
				boolean isSelected = i == this.selected;
				float[] anim = this.animation.computeIfAbsent(tile, t -> new float[2]);
				anim[0] += ((isHovered ? 1.0F : 0.0F) - anim[0]) * approach;
				boolean reveal = isHovered || (isSelected && this.isFocused());
				anim[1] += ((reveal ? 1.0F : 0.0F) - anim[1]) * approach;

				TileRenderer.State state = new TileRenderer.State(this.tileX(i), this.tileY(i), this.tileWidth, this.tileHeight,
						isHovered, isSelected, this.isFocused(), anim[0], anim[1], mouseX, mouseY);
				Component tooltip = TileRenderer.render(g, this.font, tile, state);
				if (tooltip != null && isHovered) {
					badgeTooltip = tooltip;
				}
			}
		} else if (this.placeholder != null) {
			g.centeredText(this.font, this.placeholder, this.contentLeft + this.contentWidth / 2, y + h / 2 - 4, 0xFFA0A0A0);
		}
		g.disableScissor();

		g.blit(RenderPipelines.GUI_TEXTURED, inWorld ? INWORLD_HEADER_SEPARATOR : HEADER_SEPARATOR, x, y - 2, 0.0F, 0.0F, w, 2, 32, 2);
		g.blit(RenderPipelines.GUI_TEXTURED, inWorld ? INWORLD_FOOTER_SEPARATOR : FOOTER_SEPARATOR, x, this.getBottom(), 0.0F, 0.0F, w, 2, 32, 2);

		if (this.scrollbarVisible()) {
			int sx = this.scrollbarX();
			int thumb = this.scrollbarThumbHeight();
			int thumbY = y + (int) ((h - thumb) * (this.scroll / this.maxScroll()));
			g.blitSprite(RenderPipelines.GUI_TEXTURED, SCROLLER_BACKGROUND, sx, y, SCROLLBAR_WIDTH, h);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, SCROLLER, sx, thumbY, SCROLLBAR_WIDTH, thumb);
		}

		// Tooltips are drawn after the frame outside our GUI-scale transform, so convert back to real coordinates.
		double scale = this.uiScale.getAsDouble();
		int realX = (int) Math.round(mouseX * scale);
		int realY = (int) Math.round(mouseY * scale);
		if (badgeTooltip != null) {
			g.setTooltipForNextFrame(this.font.split(badgeTooltip, 220), realX, realY);
		} else if (hoverIndex >= 0 && config.showTooltips && now - this.hoverStart > TOOLTIP_DELAY_MS) {
			List<FormattedCharSequence> lines = new ArrayList<>();
			for (Component line : this.tiles.get(hoverIndex).tooltip()) {
				lines.addAll(this.font.split(line, 260));
			}
			if (!lines.isEmpty()) {
				g.setTooltipForNextFrame(lines, realX, realY);
			}
		}
		if (hoverIndex >= 0) {
			g.requestCursor(CursorTypes.POINTING_HAND);
		}
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		T tile = this.getSelected();
		if (tile != null) {
			output.add(NarratedElementType.TITLE, tile.narration());
			int row = this.selected / this.columns + 1;
			int col = this.selected % this.columns + 1;
			output.add(NarratedElementType.POSITION, Component.translatable("gridselect.narration.position",
					this.selected + 1, this.tiles.size(), row, col));
		} else {
			output.add(NarratedElementType.TITLE, this.getMessage());
		}
		output.add(NarratedElementType.USAGE, Component.translatable(this.reorderable
				? "gridselect.narration.usage.reorder" : "gridselect.narration.usage"));
	}

	// ---------------------------------------------------------------------------------------------
	// Input

	@Override
	public void setFocused(boolean focused) {
		super.setFocused(focused);
		if (focused && this.selected < 0 && !this.tiles.isEmpty()) {
			this.setSelected(0);
		}
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!this.active || !this.visible || this.tiles.isEmpty()) {
			return false;
		}
		T current = this.getSelected();
		if (event.isSelection()) {
			if (current != null) {
				this.playDownSound(this.minecraft.getSoundManager());
				this.actions.activate(current);
			} else {
				this.setSelected(0);
			}
			return true;
		}
		int key = event.key();
		if (key == InputConstants.KEY_DELETE) {
			if (current != null) {
				this.actions.delete(current);
			}
			return true;
		}

		int n = this.tiles.size();
		int from = Math.max(0, this.selected);
		int target;
		if (event.isLeft()) {
			target = this.selected < 0 ? 0 : from - 1;
		} else if (event.isRight()) {
			target = this.selected < 0 ? 0 : from + 1;
		} else if (event.isUp()) {
			target = this.selected < 0 ? 0 : from - this.columns;
		} else if (event.isDown()) {
			if (this.selected < 0) {
				target = 0;
			} else if (from + this.columns < n) {
				target = from + this.columns;
			} else if (from / this.columns < this.rows() - 1) {
				target = n - 1; // last row is partial: jump to its last tile
			} else {
				target = n;
			}
		} else if (key == InputConstants.KEY_HOME) {
			target = 0;
		} else if (key == InputConstants.KEY_END) {
			target = n - 1;
		} else if (key == InputConstants.KEY_PAGEUP || key == InputConstants.KEY_PAGEDOWN) {
			int visibleRows = Math.max(1, this.getHeight() / (this.tileHeight + this.gap));
			int delta = visibleRows * this.columns;
			target = Mth.clamp(key == InputConstants.KEY_PAGEUP ? from - delta : from + delta, 0, n - 1);
		} else {
			return false;
		}

		if (target < 0 || target >= n) {
			// Off the edge of the grid: let the screen move focus to a neighbouring widget.
			return false;
		}
		if (this.reorderable && current != null && this.minecraft.hasShiftDown() && target != from) {
			if (this.actions.move(current, from, target)) {
				this.selectByKey(current.key());
			}
			return true;
		}
		this.setSelected(target);
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!this.active || !this.visible || !this.isMouseOver(event.x(), event.y())) {
			return false;
		}
		if (this.scrollbarVisible() && event.x() >= this.scrollbarX() && event.x() < this.scrollbarX() + SCROLLBAR_WIDTH) {
			this.draggingScrollbar = true;
			this.scrollTo(event.y());
			return true;
		}
		int index = this.indexAt(event.x(), event.y());
		if (index >= 0) {
			boolean wasSelected = index == this.selected;
			this.setSelected(index);
			if (doubleClick && wasSelected) {
				this.playDownSound(this.minecraft.getSoundManager());
				this.actions.activate(this.tiles.get(index));
			}
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (this.draggingScrollbar) {
			this.scrollTo(event.y());
			return true;
		}
		return false;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		boolean was = this.draggingScrollbar;
		this.draggingScrollbar = false;
		return was;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (!this.isMouseOver(mouseX, mouseY) || this.maxScroll() <= 0) {
			return false;
		}
		this.scroll = Mth.clamp(this.scroll - scrollY * Math.max(10, (this.tileHeight + this.gap) / 2.0), 0.0, this.maxScroll());
		return true;
	}

	private void scrollTo(double mouseY) {
		int thumb = this.scrollbarThumbHeight();
		double fraction = (mouseY - this.getY() - thumb / 2.0) / Math.max(1, this.getHeight() - thumb);
		this.scroll = Mth.clamp(fraction * this.maxScroll(), 0.0, this.maxScroll());
	}
}
