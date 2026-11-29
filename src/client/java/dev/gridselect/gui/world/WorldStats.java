package dev.gridselect.gui.world;

import org.jspecify.annotations.Nullable;

/**
 * Extra facts about a world read from its folder (level.dat, stats/*.json, the file system).
 * Any field may be null when the information isn't available (yet).
 *
 * @param playTimeTicks  time actually spent playing, from the player statistics
 * @param worldAgeTicks  in-game time the world has existed (level.dat "Time")
 * @param createdMillis  when the world folder was created (copied worlds show the copy date)
 * @param sizeBytes      total size on disk; computed last, so null while still being measured
 * @param dataVersion    data version the world was last saved with
 * @param seed           world seed, when level.dat still stores it
 */
public record WorldStats(@Nullable Long playTimeTicks, @Nullable Long worldAgeTicks, @Nullable Long createdMillis,
		@Nullable Long sizeBytes, @Nullable Integer dataVersion, @Nullable Long seed) {
	public static final WorldStats EMPTY = new WorldStats(null, null, null, null, null, null);

	public WorldStats withSize(long size) {
		return new WorldStats(this.playTimeTicks, this.worldAgeTicks, this.createdMillis, size, this.dataVersion, this.seed);
	}

	public @Nullable Long worldAgeDays() {
		return this.worldAgeTicks == null ? null : this.worldAgeTicks / 24000L;
	}
}
