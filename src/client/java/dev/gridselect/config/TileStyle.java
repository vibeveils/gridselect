package dev.gridselect.config;

import net.minecraft.network.chat.Component;

public enum TileStyle {
	/** Large picture on top, text and badges underneath. */
	CARD,
	/** Small square picture on the left, text and badges on the right. */
	COMPACT;

	public Component displayName() {
		return Component.translatable("gridselect.option.tileStyle." + name().toLowerCase(java.util.Locale.ROOT));
	}
}
