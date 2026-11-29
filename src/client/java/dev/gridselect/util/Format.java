package dev.gridselect.util;

import net.minecraft.network.chat.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;

/** Human-readable durations, sizes and dates. */
public final class Format {
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault());

	private Format() {
	}

	/** Game ticks as "2d 3h", "5h 12m" or "40m". */
	public static Component duration(long ticks) {
		long minutes = ticks / 20L / 60L;
		long hours = minutes / 60L;
		long days = hours / 24L;
		if (days > 0) {
			return Component.translatable("gridselect.duration.days", days, hours % 24L);
		}
		if (hours > 0) {
			return Component.translatable("gridselect.duration.hours", hours, minutes % 60L);
		}
		return Component.translatable("gridselect.duration.minutes", minutes);
	}

	public static Component bytes(long bytes) {
		if (bytes < 1024L * 1024L) {
			return Component.translatable("gridselect.size.kb", Math.max(1L, bytes / 1024L));
		}
		double mb = bytes / (1024.0 * 1024.0);
		if (mb < 1024.0) {
			return Component.translatable("gridselect.size.mb", mb < 10 ? String.format("%.1f", mb) : Long.toString(Math.round(mb)));
		}
		return Component.translatable("gridselect.size.gb", String.format("%.2f", mb / 1024.0));
	}

	public static Component dateTime(long millis) {
		return Component.literal(DATE_TIME.format(Instant.ofEpochMilli(millis)));
	}

	public static Component date(long millis) {
		return Component.literal(DATE.format(Instant.ofEpochMilli(millis)));
	}
}
