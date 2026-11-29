package dev.gridselect.config;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** What the server grid can be sorted by. CUSTOM is the saved order (and the only one that allows reordering). */
public enum ServerSort {
	CUSTOM(false),
	NAME(false),
	PING(false),
	PLAYERS(true);

	public final boolean defaultDescending;

	ServerSort(boolean defaultDescending) {
		this.defaultDescending = defaultDescending;
	}

	private String id() {
		return this.name().toLowerCase(Locale.ROOT);
	}

	public Component displayName() {
		return Component.translatable("gridselect.sort.server." + this.id());
	}

	public Component orderName(boolean descending) {
		return Component.translatable("gridselect.sort.server." + this.id() + (descending ? ".desc" : ".asc"));
	}

	public ServerSort cycle(boolean backwards) {
		ServerSort[] values = values();
		return values[Math.floorMod(this.ordinal() + (backwards ? -1 : 1), values.length)];
	}
}
