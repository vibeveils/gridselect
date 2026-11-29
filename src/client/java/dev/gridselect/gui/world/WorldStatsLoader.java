package dev.gridselect.gui.world;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.gridselect.util.Nbt;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Reads {@link WorldStats} in the background. Results are cached for the whole session and keyed on the world's
 * last-played time, so they are only re-read after the world has actually been played again.
 * <p>
 * The quick facts (level.dat, statistics, creation date) arrive first; the folder size, which needs a walk over
 * every file, arrives afterwards.
 */
public final class WorldStatsLoader {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");
	private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
		Thread thread = new Thread(runnable, "Grid Select World Stats");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		return thread;
	});
	private static final Map<String, WorldStats> CACHE = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> IN_FLIGHT = new ConcurrentHashMap<>();

	private WorldStatsLoader() {
	}

	private static String key(String levelId, long lastPlayed) {
		return levelId + '\u0000' + lastPlayed;
	}

	public static WorldStats get(String levelId, long lastPlayed) {
		return CACHE.getOrDefault(key(levelId, lastPlayed), WorldStats.EMPTY);
	}

	/**
	 * Starts loading if needed. {@code onUpdate} is called (from a background thread) each time new data arrives.
	 */
	public static void request(Path worldDir, String levelId, long lastPlayed, Consumer<String> onUpdate) {
		String key = key(levelId, lastPlayed);
		WorldStats cached = CACHE.get(key);
		if ((cached != null && cached.sizeBytes() != null) || IN_FLIGHT.putIfAbsent(key, Boolean.TRUE) != null) {
			return;
		}
		EXECUTOR.submit(() -> {
			try {
				WorldStats quick = cached != null ? cached : readQuick(worldDir);
				CACHE.put(key, quick);
				onUpdate.accept(levelId);
				CACHE.put(key, quick.withSize(folderSize(worldDir)));
				onUpdate.accept(levelId);
			} catch (Throwable t) {
				LOGGER.debug("Couldn't read stats for world {}", levelId, t);
			} finally {
				IN_FLIGHT.remove(key);
			}
		});
	}

	private static WorldStats readQuick(Path dir) {
		Long worldAge = null;
		Integer dataVersion = null;
		Long seed = null;
		Path levelDat = dir.resolve("level.dat");
		try {
			Map<String, Object> root = Nbt.read(levelDat);
			Object data = Nbt.get(root, "Data");
			worldAge = Nbt.getLong(data, "Time");
			Long dv = Nbt.getLong(data, "DataVersion");
			if (dv == null) {
				dv = Nbt.getLong(root, "DataVersion");
			}
			dataVersion = dv == null ? null : dv.intValue();
			seed = Nbt.getLong(data, "WorldGenSettings", "seed");
			if (seed == null) {
				seed = Nbt.getLong(data, "RandomSeed");
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.debug("Couldn't read {}", levelDat, e);
		}
		if (worldAge == null || seed == null) {
			// Newer versions keep some of this in separate saved-data files under data/
			Long[] found = scanSavedData(dir.resolve("data"));
			if (worldAge == null) {
				worldAge = found[0];
			}
			if (seed == null) {
				seed = found[1];
			}
		}
		return new WorldStats(readPlayTime(dir.resolve("stats")), worldAge, creationTime(dir), null, dataVersion, seed);
	}

	/** Looks through small saved-data files for a game time and a seed. Returns {time, seed}. */
	private static Long[] scanSavedData(Path dataDir) {
		Long[] result = new Long[2];
		if (!Files.isDirectory(dataDir)) {
			return result;
		}
		try (var files = Files.walk(dataDir, 3)) {
			for (Path file : (Iterable<Path>) files::iterator) {
				if (result[0] != null && result[1] != null) {
					break;
				}
				String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
				if (!name.endsWith(".dat") || Files.size(file) > 256 * 1024) {
					continue;
				}
				boolean timeFile = name.contains("time") || name.contains("clock");
				boolean genFile = name.contains("world_gen") || name.contains("worldgen") || name.contains("seed");
				if (!timeFile && !genFile) {
					continue;
				}
				try {
					Map<String, Object> root = Nbt.read(file);
					if (timeFile && result[0] == null) {
						result[0] = Nbt.findLong(root, 4, "game_time", "GameTime", "Time", "total_ticks");
					}
					if (genFile && result[1] == null) {
						result[1] = Nbt.findLong(root, 4, "seed", "Seed", "RandomSeed");
					}
				} catch (IOException | RuntimeException ignored) {
				}
			}
		} catch (IOException | RuntimeException ignored) {
		}
		return result;
	}

	/** Highest "play time" statistic over the player stat files (singleplayer worlds normally have one). */
	private static @Nullable Long readPlayTime(Path statsDir) {
		if (!Files.isDirectory(statsDir)) {
			return null;
		}
		Long best = null;
		try (DirectoryStream<Path> files = Files.newDirectoryStream(statsDir, "*.json")) {
			for (Path file : files) {
				try (Reader reader = Files.newBufferedReader(file)) {
					JsonElement json = JsonParser.parseReader(reader);
					if (!json.isJsonObject()) {
						continue;
					}
					JsonObject stats = json.getAsJsonObject().getAsJsonObject("stats");
					JsonObject custom = stats == null ? null : stats.getAsJsonObject("minecraft:custom");
					if (custom == null) {
						continue;
					}
					JsonElement value = custom.has("minecraft:play_time") ? custom.get("minecraft:play_time") : custom.get("minecraft:play_one_minute");
					if (value != null && value.isJsonPrimitive()) {
						long ticks = value.getAsLong();
						best = best == null ? ticks : Math.max(best, ticks);
					}
				} catch (IOException | RuntimeException ignored) {
				}
			}
		} catch (IOException | RuntimeException ignored) {
		}
		return best;
	}

	private static @Nullable Long creationTime(Path dir) {
		try {
			BasicFileAttributes attributes = Files.readAttributes(dir, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
			return attributes.creationTime().toMillis();
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static long folderSize(Path dir) throws IOException {
		AtomicLong total = new AtomicLong();
		Files.walkFileTree(dir, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
				if (attrs.isRegularFile()) {
					total.addAndGet(attrs.size());
				}
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult visitFileFailed(Path file, IOException exc) {
				return FileVisitResult.CONTINUE;
			}
		});
		return total.get();
	}
}
