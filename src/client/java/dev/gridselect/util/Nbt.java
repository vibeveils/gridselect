package dev.gridselect.util;

import org.jspecify.annotations.Nullable;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * A tiny read-only NBT parser for level.dat and similar files. It is deliberately independent of the game's own
 * NBT classes (whose accessors keep changing between versions) and only needs to read a few values.
 * Compounds become {@code Map<String, Object>}, lists become {@code List<Object>}, numbers stay boxed,
 * large arrays are skipped (returned as null).
 */
public final class Nbt {
	private static final int MAX_DEPTH = 64;
	private static final int MAX_ARRAY_KEEP = 64;

	private Nbt() {
	}

	/** Reads a gzipped (or, failing that, uncompressed) NBT file. Returns the root compound. */
	public static Map<String, Object> read(Path file) throws IOException {
		try (InputStream raw = Files.newInputStream(file);
			 DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
			return readRoot(in);
		} catch (java.util.zip.ZipException notGzip) {
			try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
				return readRoot(in);
			}
		}
	}

	private static Map<String, Object> readRoot(DataInputStream in) throws IOException {
		int type = in.readByte();
		if (type != 10) {
			throw new IOException("Root tag is not a compound");
		}
		in.readUTF();
		return readCompound(in, 0);
	}

	private static Map<String, Object> readCompound(DataInputStream in, int depth) throws IOException {
		Map<String, Object> map = new HashMap<>();
		while (true) {
			int type = in.readByte();
			if (type == 0) {
				return map;
			}
			String name = in.readUTF();
			map.put(name, readPayload(in, type, depth + 1));
		}
	}

	private static @Nullable Object readPayload(DataInputStream in, int type, int depth) throws IOException {
		if (depth > MAX_DEPTH) {
			throw new IOException("NBT too deep");
		}
		switch (type) {
			case 1: return in.readByte();
			case 2: return in.readShort();
			case 3: return in.readInt();
			case 4: return in.readLong();
			case 5: return in.readFloat();
			case 6: return in.readDouble();
			case 7: {
				int len = in.readInt();
				in.skipNBytes(Math.max(0, len));
				return null;
			}
			case 8: return in.readUTF();
			case 9: {
				int elementType = in.readByte();
				int len = in.readInt();
				List<Object> list = new ArrayList<>(Math.min(Math.max(0, len), MAX_ARRAY_KEEP));
				for (int i = 0; i < len; i++) {
					list.add(readPayload(in, elementType, depth + 1));
				}
				return list;
			}
			case 10: return readCompound(in, depth);
			case 11: {
				int len = in.readInt();
				in.skipNBytes(Math.max(0, len) * 4L);
				return null;
			}
			case 12: {
				int len = in.readInt();
				in.skipNBytes(Math.max(0, len) * 8L);
				return null;
			}
			default: throw new IOException("Unknown NBT tag type " + type);
		}
	}

	// --- Lookup helpers -------------------------------------------------------------------------

	/** Follows a path of compound keys, e.g. {@code get(root, "Data", "Version", "Name")}. */
	public static @Nullable Object get(@Nullable Object root, String... path) {
		Object current = root;
		for (String key : path) {
			if (!(current instanceof Map<?, ?> map)) {
				return null;
			}
			current = map.get(key);
		}
		return current;
	}

	public static @Nullable Long getLong(@Nullable Object root, String... path) {
		return get(root, path) instanceof Number n ? n.longValue() : null;
	}

	public static @Nullable String getString(@Nullable Object root, String... path) {
		return get(root, path) instanceof String s ? s : null;
	}

	/** Depth-first search for the first numeric value stored under any of the given keys. */
	public static @Nullable Long findLong(@Nullable Object root, int maxDepth, String... keys) {
		if (maxDepth < 0 || !(root instanceof Map<?, ?> map)) {
			return null;
		}
		for (String key : keys) {
			if (map.get(key) instanceof Number n) {
				return n.longValue();
			}
		}
		for (Object value : map.values()) {
			Long found = findLong(value, maxDepth - 1, keys);
			if (found != null) {
				return found;
			}
		}
		return null;
	}
}
