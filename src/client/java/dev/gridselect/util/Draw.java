package dev.gridselect.util;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** Drawing helpers shared by the tiles and screens. All colours are ARGB. */
public final class Draw {
	private static final FormattedText ELLIPSIS = FormattedText.of("...");

	private Draw() {
	}

	/** 1px outline, drawn inside the given rectangle. */
	public static void border(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
		g.fill(x, y, x + w, y + 1, color);
		g.fill(x, y + h - 1, x + w, y + h, color);
		g.fill(x, y + 1, x + 1, y + h - 1, color);
		g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
	}

	/** Text cut to fit {@code maxWidth}, with "..." appended when it had to be shortened. */
	public static FormattedCharSequence ellipsize(Font font, Component text, int maxWidth) {
		if (maxWidth <= 0) {
			return FormattedCharSequence.EMPTY;
		}
		if (font.width(text) <= maxWidth) {
			return text.getVisualOrderText();
		}
		int ellipsisWidth = font.width(ELLIPSIS);
		FormattedText trimmed = font.substrByWidth(text, Math.max(0, maxWidth - ellipsisWidth));
		return Language.getInstance().getVisualOrder(FormattedText.composite(trimmed, ELLIPSIS));
	}

	/**
	 * Draws a plain 16x16 texture (e.g. {@code minecraft:textures/item/iron_sword.png}) at any size.
	 * Used instead of rendering real items: in 26.3 items can't be created on the title screen, before a world
	 * has loaded, but their texture files are always available.
	 */
	public static void icon(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h) {
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, w, h, 16, 16, 16, 16);
	}

	/** Shorthand for a vanilla item/block texture path, e.g. {@code itemTexture("item/iron_sword")}. */
	public static Identifier itemTexture(String path) {
		return Identifier.withDefaultNamespace("textures/" + path + ".png");
	}

	public static void sprite(GuiGraphicsExtractor g, Identifier sprite, int x, int y, int w, int h) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, x, y, w, h);
	}

	/**
	 * Draws a square 64x64 texture into a w*h box, cropping (not stretching) so the picture keeps its shape.
	 */
	public static void coverTexture(GuiGraphicsExtractor g, Identifier texture, int x, int y, int w, int h, int tint) {
		final int size = 64;
		float boxRatio = (float) w / Math.max(1, h);
		int regionW = size;
		int regionH = size;
		if (boxRatio > 1.0F) {
			regionH = Math.max(1, Math.round(size / boxRatio));
		} else if (boxRatio < 1.0F) {
			regionW = Math.max(1, Math.round(size * boxRatio));
		}
		float u = (size - regionW) / 2.0F;
		float v = (size - regionH) / 2.0F;
		g.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, w, h, regionW, regionH, size, size, tint);
	}

	public static int withAlpha(int rgb, float alpha) {
		int a = Math.round(Math.max(0.0F, Math.min(1.0F, alpha)) * 255.0F);
		return (a << 24) | (rgb & 0x00FFFFFF);
	}

	public static int lerpColor(int from, int to, float t) {
		t = Math.max(0.0F, Math.min(1.0F, t));
		int a = (int) (((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
		int r = (int) (((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t));
		int gr = (int) (((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t));
		int b = (int) ((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
		return (a << 24) | (r << 16) | (gr << 8) | b;
	}
}
