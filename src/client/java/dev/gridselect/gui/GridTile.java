package dev.gridselect.gui;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

import java.util.List;

/** One entry in a {@link TileGrid}. Tiles only describe their content; {@link TileRenderer} draws them. */
public interface GridTile {
	/** Stable identity used to keep the selection when the list is refreshed. */
	String key();

	/** 64x64 picture (world icon / server favicon). */
	Identifier picture();

	Component title();

	/** Short second line shown at all times. */
	Component subtitle();

	/** Extra lines revealed on hover / selection (and shown in the details bar). */
	List<Component> details();

	/** Icons shown on the tile. */
	List<Badge> badges();

	/** Optional status icon in the top right corner (e.g. ping bars). */
	default @Nullable Badge cornerBadge() {
		return null;
	}

	/** Full information, shown in the hover tooltip. */
	List<Component> tooltip();

	/** What the narrator reads when this tile is selected. */
	Component narration();

	/** Draw greyed out (e.g. a locked world or an unreachable server). */
	default boolean dimmed() {
		return false;
	}

	/** Called every frame the tile is on screen, before it is drawn. Used for lazy pinging / icon loading. */
	default void onVisible() {
	}

	/** Free textures etc. */
	default void close() {
	}
}
