package dev.gridselect.config;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** What the world grid can be sorted by. Each key remembers which direction feels "natural" for it. */
public enum WorldSort {
	LAST_PLAYED(true),
	NAME(false),
	CREATED(true),
	PLAY_TIME(true),
	WORLD_AGE(true),
	SIZE(true),
	GAME_MODE(false),
	DIFFICULTY(true),
	VERSION(true);

	/** Direction picked when switching to this key. */
	public final boolean defaultDescending;

	WorldSort(boolean defaultDescending) {
		this.defaultDescending = defaultDescending;
	}

	private String id() {
		return this.name().toLowerCase(Locale.ROOT);
	}

	public Component displayName() {
		return Component.translatable("gridselect.sort.world." + this.id());
	}

	/** e.g. "Newest first" / "Oldest first" */
	public Component orderName(boolean descending) {
		return Component.translatable("gridselect.sort.world." + this.id() + (descending ? ".desc" : ".asc"));
	}

	public WorldSort cycle(boolean backwards) {
		WorldSort[] values = values();
		return values[Math.floorMod(this.ordinal() + (backwards ? -1 : 1), values.length)];
	}
}
