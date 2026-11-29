package dev.gridselect.gui;

import dev.gridselect.config.GridConfig;
import dev.gridselect.config.TileStyle;
import dev.gridselect.util.Draw;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * Draws tiles in a vanilla-flavoured style: translucent dark panels, the classic white/grey selection outline,
 * Minecraft's own item and sprite icons as badges.
 */
public final class TileRenderer {
	// Layout constants (GUI pixels)
	private static final int INSET = 3;
	private static final int LINE = 11;
	private static final int BADGE_SIZE = 12;
	private static final int BADGE_ICON = 10;
	private static final int BADGE_GAP = 2;
	private static final int COMPACT_HEIGHT = 40;

	// Colours (ARGB)
	private static final int BG = 0x99000000;
	private static final int BG_HOVER = 0xB0181818;
	private static final int EDGE = 0x40FFFFFF;
	private static final int EDGE_HOVER = 0x90FFFFFF;
	private static final int SELECT_FOCUSED = 0xFFFFFFFF;
	private static final int SELECT_UNFOCUSED = 0xFF808080;
	private static final int TITLE = 0xFFFFFFFF;
	private static final int TITLE_DIM = 0xFFA0A0A0;
	private static final int SUBTITLE = 0xFF9A9A9A;
	private static final int DETAIL = 0xFFE0E0E0;

	private TileRenderer() {
	}

	public record State(int x, int y, int w, int h, boolean hovered, boolean selected, boolean gridFocused,
			float hover, float reveal, int mouseX, int mouseY) {
	}

	public static int tileHeight(TileStyle style, int width, boolean badges) {
		if (style == TileStyle.COMPACT) {
			return COMPACT_HEIGHT + (badges ? 0 : -BADGE_SIZE + 2);
		}
		int pictureHeight = Math.round((width - INSET * 2) * 9.0F / 16.0F);
		return INSET + pictureHeight + 4 + LINE * 2 + (badges ? BADGE_SIZE + 3 : 0) + INSET;
	}

	/**
	 * Draws one tile.
	 *
	 * @return the tooltip of the badge under the mouse, if any
	 */
	public static @Nullable Component render(GuiGraphicsExtractor g, Font font, GridTile tile, State s) {
		GridConfig config = GridConfig.get();
		int x = s.x();
		int y = s.y();
		int w = s.w();
		int h = s.h();

		// Lift + drop shadow on hover
		if (config.animations && s.hover() > 0.01F) {
			int lift = Math.round(s.hover() * 2.0F);
			g.fill(x + 2, y + 2, x + w + 1, y + h + 1, Draw.withAlpha(0x000000, 0.35F * s.hover()));
			y -= lift;
		}

		// Panel
		g.fill(x, y, x + w, y + h, Draw.lerpColor(BG, BG_HOVER, s.hover()));
		if (s.selected()) {
			Draw.border(g, x, y, w, h, s.gridFocused() ? SELECT_FOCUSED : SELECT_UNFOCUSED);
			Draw.border(g, x + 1, y + 1, w - 2, h - 2, 0xFF000000);
		} else {
			Draw.border(g, x, y, w, h, Draw.lerpColor(EDGE, EDGE_HOVER, s.hover()));
		}

		int mouseX = s.mouseX();
		int mouseY = s.mouseY() + (y - s.y()); // mouse in lifted space
		return config.tileStyle == TileStyle.COMPACT
				? renderCompact(g, font, tile, s, x, y, w, h, mouseX, mouseY, config)
				: renderCard(g, font, tile, s, x, y, w, h, mouseX, mouseY, config);
	}

	private static @Nullable Component renderCard(GuiGraphicsExtractor g, Font font, GridTile tile, State s,
			int x, int y, int w, int h, int mouseX, int mouseY, GridConfig config) {
		int picX = x + INSET;
		int picY = y + INSET;
		int picW = w - INSET * 2;
		int picH = Math.round(picW * 9.0F / 16.0F);
		Draw.coverTexture(g, tile.picture(), picX, picY, picW, picH, tile.dimmed() ? 0xFF6A6A6A : 0xFFFFFFFF);
		// Soft fade at the bottom of the picture so it sits nicely on the panel
		g.fillGradient(picX, picY + picH - Math.max(6, picH / 4), picX + picW, picY + picH, 0x00000000, 0x66000000);

		// Detail overlay, revealed on hover / keyboard selection
		if (config.expandOnHover && s.reveal() > 0.02F) {
			g.fill(picX, picY, picX + picW, picY + picH, Draw.withAlpha(0x000000, 0.78F * s.reveal()));
			g.enableScissor(picX, picY, picX + picW, picY + picH);
			int lineY = picY + 4;
			int color = Draw.withAlpha(DETAIL, s.reveal());
			outer:
			for (Component detail : tile.details()) {
				for (FormattedCharSequence line : font.split(detail, picW - 8)) {
					if (lineY + font.lineHeight > picY + picH - 2) {
						break outer;
					}
					g.text(font, line, picX + 4, lineY, color, true);
					lineY += font.lineHeight + 1;
				}
			}
			g.disableScissor();
		}

		@Nullable Component hoveredTooltip = null;
		Badge corner = tile.cornerBadge();
		if (corner != null) {
			hoveredTooltip = drawCornerBadge(g, font, corner, picX + picW - 2, picY + 2, mouseX, mouseY);
		}

		int textX = x + INSET + 2;
		int textW = w - INSET * 2 - 4;
		int textY = picY + picH + 4;
		g.text(font, Draw.ellipsize(font, tile.title(), textW), textX, textY, tile.dimmed() ? TITLE_DIM : TITLE, true);
		g.text(font, Draw.ellipsize(font, tile.subtitle(), textW), textX, textY + LINE, SUBTITLE, false);

		if (config.showBadges) {
			Component t = drawBadgeRow(g, font, tile.badges(), textX - 1, textY + LINE * 2 + 1, textW + 2, mouseX, mouseY);
			if (t != null) {
				hoveredTooltip = t;
			}
		}
		return hoveredTooltip;
	}

	private static @Nullable Component renderCompact(GuiGraphicsExtractor g, Font font, GridTile tile, State s,
			int x, int y, int w, int h, int mouseX, int mouseY, GridConfig config) {
		int pic = h - INSET * 2;
		Draw.coverTexture(g, tile.picture(), x + INSET, y + INSET, pic, pic, tile.dimmed() ? 0xFF6A6A6A : 0xFFFFFFFF);

		@Nullable Component hoveredTooltip = null;
		int textX = x + INSET + pic + 4;
		int right = x + w - INSET - 2;
		Badge corner = tile.cornerBadge();
		int titleRight = right;
		if (corner != null) {
			hoveredTooltip = drawCornerBadge(g, font, corner, right, y + INSET, mouseX, mouseY);
			titleRight -= cornerBadgeWidth(font, corner) + 3;
		}
		g.text(font, Draw.ellipsize(font, tile.title(), titleRight - textX), textX, y + INSET + 1,
				tile.dimmed() ? TITLE_DIM : TITLE, true);

		// Second line: swaps to the first detail line while hovered/selected
		Component second = tile.subtitle();
		int secondColor = SUBTITLE;
		List<Component> details = tile.details();
		if (config.expandOnHover && s.reveal() > 0.5F && !details.isEmpty()) {
			second = details.get(0);
			secondColor = DETAIL;
		}
		g.text(font, Draw.ellipsize(font, second, right - textX), textX, y + INSET + 1 + LINE, secondColor, false);

		if (config.showBadges) {
			Component t = drawBadgeRow(g, font, tile.badges(), textX - 1, y + h - INSET - BADGE_SIZE, right - textX + 1, mouseX, mouseY);
			if (t != null) {
				hoveredTooltip = t;
			}
		}
		return hoveredTooltip;
	}

	private static int badgeWidth(Font font, Badge badge) {
		return BADGE_SIZE + (badge.text() != null ? font.width(badge.text()) + 3 : 0);
	}

	/** Draws badges left to right, stopping (with a "+N") when out of room. Returns the hovered badge's tooltip. */
	private static @Nullable Component drawBadgeRow(GuiGraphicsExtractor g, Font font, List<Badge> badges,
			int x, int y, int maxWidth, int mouseX, int mouseY) {
		@Nullable Component hovered = null;
		int total = 0;
		for (Badge badge : badges) {
			total += badgeWidth(font, badge) + BADGE_GAP;
		}
		boolean overflow = total - BADGE_GAP > maxWidth;
		int limit = x + maxWidth - (overflow ? font.width("+" + badges.size()) + 2 : 0);
		int cursor = x;
		for (int i = 0; i < badges.size(); i++) {
			Badge badge = badges.get(i);
			int bw = badgeWidth(font, badge);
			if (cursor + bw > limit) {
				g.text(font, Component.literal("+" + (badges.size() - i)), cursor + 1, y + 2, SUBTITLE, false);
				break;
			}
			g.fill(cursor, y, cursor + bw, y + BADGE_SIZE, 0x80000000);
			if (badge.wideSprite()) {
				drawIcon(g, badge, cursor + 1, y + 2, BADGE_ICON, 8);
			} else {
				drawIcon(g, badge, cursor + 1, y + 1, BADGE_ICON, BADGE_ICON);
			}
			if (badge.text() != null) {
				g.text(font, badge.text(), cursor + BADGE_SIZE, y + 2, 0xFFDDDDDD, false);
			}
			if (mouseX >= cursor && mouseX < cursor + bw && mouseY >= y && mouseY < y + BADGE_SIZE) {
				hovered = badge.tooltip();
				Draw.border(g, cursor, y, bw, BADGE_SIZE, 0x80FFFFFF);
			}
			cursor += bw + BADGE_GAP;
		}
		return hovered;
	}

	private static int cornerBadgeWidth(Font font, Badge badge) {
		return 12 + (badge.text() != null ? font.width(badge.text()) + 2 : 0);
	}

	/** Status badge anchored at its top-right corner (ping bars etc.). */
	private static @Nullable Component drawCornerBadge(GuiGraphicsExtractor g, Font font, Badge badge,
			int right, int top, int mouseX, int mouseY) {
		int bw = cornerBadgeWidth(font, badge);
		int left = right - bw;
		int bottom = top + 11;
		g.fill(left, top, right, bottom, 0xA0000000);
		if (badge.text() != null) {
			g.text(font, badge.text(), left + 2, top + 2, 0xFFDDDDDD, false);
		}
		if (badge.sprite() != null && badge.wideSprite()) {
			drawIcon(g, badge, right - 11, top + 2, 10, 8);
		} else {
			drawIcon(g, badge, right - 11, top + 1, 10, 10);
		}
		if (mouseX >= left && mouseX < right && mouseY >= top && mouseY < bottom) {
			return badge.tooltip();
		}
		return null;
	}

	private static void drawIcon(GuiGraphicsExtractor g, Badge badge, int x, int y, int w, int h) {
		if (badge.texture() != null) {
			int size = Math.min(w, h);
			Draw.icon(g, badge.texture(), x, y, size, size);
		} else if (badge.sprite() != null) {
			Draw.sprite(g, badge.sprite(), x, y, w, h);
		}
	}
}
