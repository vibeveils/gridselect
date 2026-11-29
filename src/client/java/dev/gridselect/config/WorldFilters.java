package dev.gridselect.config;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * The world grid's filters. Every filter defaults to ANY. A world whose value isn't known yet (e.g. its size is still
 * being measured) is kept rather than hidden, so worlds don't flicker out of view while loading.
 */
public final class WorldFilters {
	public interface Choice {
		String name();

		String filterId();

		default Component displayName() {
			return Component.translatable("gridselect.filter." + this.filterId() + "." + this.name().toLowerCase(Locale.ROOT));
		}

		default boolean isAny() {
			return this.name().equals("ANY");
		}
	}

	public enum Mode implements Choice {
		ANY, SURVIVAL, HARDCORE, CREATIVE, ADVENTURE, SPECTATOR;

		@Override
		public String filterId() {
			return "mode";
		}
	}

	public enum DifficultyChoice implements Choice {
		ANY, PEACEFUL, EASY, NORMAL, HARD;

		@Override
		public String filterId() {
			return "difficulty";
		}
	}

	public enum Toggle implements Choice {
		ANY, YES, NO;

		@Override
		public String filterId() {
			return "toggle";
		}

		public boolean test(boolean value) {
			return this == ANY || (this == YES) == value;
		}
	}

	/** Real time spent playing. */
	public enum PlayTime implements Choice {
		ANY(0, Long.MAX_VALUE),
		UNDER_1H(0, hours(1)),
		H1_TO_10(hours(1), hours(10)),
		H10_TO_100(hours(10), hours(100)),
		OVER_100H(hours(100), Long.MAX_VALUE);

		private final long minTicks;
		private final long maxTicks;

		PlayTime(long minTicks, long maxTicks) {
			this.minTicks = minTicks;
			this.maxTicks = maxTicks;
		}

		private static long hours(long h) {
			return h * 60L * 60L * 20L;
		}

		@Override
		public String filterId() {
			return "playTime";
		}

		public boolean test(Long ticks) {
			return this == ANY || ticks == null || (ticks >= this.minTicks && ticks < this.maxTicks);
		}
	}

	/** In-game days the world has existed. */
	public enum WorldAge implements Choice {
		ANY(0, Long.MAX_VALUE),
		FRESH(0, 1),
		DAYS(1, 7),
		WEEKS(7, 30),
		MONTHS(30, 365),
		YEARS(365, Long.MAX_VALUE);

		private final long minDays;
		private final long maxDays;

		WorldAge(long minDays, long maxDays) {
			this.minDays = minDays;
			this.maxDays = maxDays;
		}

		@Override
		public String filterId() {
			return "worldAge";
		}

		public boolean test(Long days) {
			return this == ANY || days == null || (days >= this.minDays && days < this.maxDays);
		}
	}

	/** How long ago the world was last opened. */
	public enum LastPlayed implements Choice {
		ANY, TODAY, THIS_WEEK, THIS_MONTH, OVER_A_MONTH, OVER_A_YEAR;

		private static final long DAY = 24L * 60L * 60L * 1000L;

		@Override
		public String filterId() {
			return "lastPlayed";
		}

		public boolean test(long lastPlayed, long now) {
			long age = now - lastPlayed;
			return switch (this) {
				case ANY -> true;
				case TODAY -> age < DAY;
				case THIS_WEEK -> age < 7 * DAY;
				case THIS_MONTH -> age < 30 * DAY;
				case OVER_A_MONTH -> age >= 30 * DAY;
				case OVER_A_YEAR -> age >= 365 * DAY;
			};
		}
	}

	public enum Size implements Choice {
		ANY(0, Long.MAX_VALUE),
		UNDER_10MB(0, mb(10)),
		MB10_TO_100(mb(10), mb(100)),
		MB100_TO_1GB(mb(100), mb(1024)),
		OVER_1GB(mb(1024), Long.MAX_VALUE);

		private final long min;
		private final long max;

		Size(long min, long max) {
			this.min = min;
			this.max = max;
		}

		private static long mb(long n) {
			return n * 1024L * 1024L;
		}

		@Override
		public String filterId() {
			return "size";
		}

		public boolean test(Long bytes) {
			return this == ANY || bytes == null || (bytes >= this.min && bytes < this.max);
		}
	}

	public enum Version implements Choice {
		ANY, CURRENT, OTHER;

		@Override
		public String filterId() {
			return "version";
		}
	}

	public Mode mode = Mode.ANY;
	public DifficultyChoice difficulty = DifficultyChoice.ANY;
	public Toggle cheats = Toggle.ANY;
	public Toggle experimental = Toggle.ANY;
	public PlayTime playTime = PlayTime.ANY;
	public WorldAge worldAge = WorldAge.ANY;
	public LastPlayed lastPlayed = LastPlayed.ANY;
	public Size size = Size.ANY;
	public Version version = Version.ANY;

	public void sanitize() {
		if (this.mode == null) this.mode = Mode.ANY;
		if (this.difficulty == null) this.difficulty = DifficultyChoice.ANY;
		if (this.cheats == null) this.cheats = Toggle.ANY;
		if (this.experimental == null) this.experimental = Toggle.ANY;
		if (this.playTime == null) this.playTime = PlayTime.ANY;
		if (this.worldAge == null) this.worldAge = WorldAge.ANY;
		if (this.lastPlayed == null) this.lastPlayed = LastPlayed.ANY;
		if (this.size == null) this.size = Size.ANY;
		if (this.version == null) this.version = Version.ANY;
	}

	public int activeCount() {
		int n = 0;
		for (Choice c : new Choice[]{this.mode, this.difficulty, this.cheats, this.experimental, this.playTime,
				this.worldAge, this.lastPlayed, this.size, this.version}) {
			if (!c.isAny()) {
				n++;
			}
		}
		return n;
	}

	public void reset() {
		this.mode = Mode.ANY;
		this.difficulty = DifficultyChoice.ANY;
		this.cheats = Toggle.ANY;
		this.experimental = Toggle.ANY;
		this.playTime = PlayTime.ANY;
		this.worldAge = WorldAge.ANY;
		this.lastPlayed = LastPlayed.ANY;
		this.size = Size.ANY;
		this.version = Version.ANY;
	}
}
