package dev.gridselect.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * A small at-a-glance icon on a tile (game mode, difficulty, ping...). Exactly one of {@code item} / {@code sprite}
 * is set. {@code text} is optional short text drawn next to the icon (e.g. "12/20").
 */
public record Badge(@Nullable ItemStack item, @Nullable Identifier sprite, boolean wideSprite, @Nullable Component text,
		Component tooltip) {
	public static Badge item(ItemStack item, Component tooltip) {
		return new Badge(item, null, false, null, tooltip);
	}

	/** A square sprite (e.g. the world list warning icon). */
	public static Badge sprite(Identifier sprite, Component tooltip) {
		return new Badge(null, sprite, false, null, tooltip);
	}

	/** A 10x8 sprite, like the server list ping bars. */
	public static Badge wideSprite(Identifier sprite, Component tooltip) {
		return new Badge(null, sprite, true, null, tooltip);
	}

	public Badge withText(@Nullable Component text) {
		return new Badge(this.item, this.sprite, this.wideSprite, text, this.tooltip);
	}
}
