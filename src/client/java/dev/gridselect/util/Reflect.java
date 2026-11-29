package dev.gridselect.util;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

/**
 * Small reflection helpers used only where the vanilla API has been shifting between versions
 * (for example where a value moved into a nested settings record). Everything here degrades
 * gracefully: a failed lookup just means a badge or detail line is not shown.
 */
public final class Reflect {
	private Reflect() {
	}

	/** Calls a public no-arg method by name, returning null if it does not exist or fails. */
	public static @Nullable Object call(@Nullable Object target, String... names) {
		if (target == null) {
			return null;
		}
		for (String name : names) {
			try {
				Method method = target.getClass().getMethod(name);
				return method.invoke(target);
			} catch (ReflectiveOperationException | RuntimeException ignored) {
				// try the next name
			}
		}
		return null;
	}

	/**
	 * Finds a value of the given type reachable from {@code root} through public no-arg getters,
	 * searching at most {@code depth} levels deep (e.g. summary -> settings -> difficultySettings -> difficulty).
	 */
	public static <T> @Nullable T findValue(@Nullable Object root, Class<T> type, int depth) {
		return findValue(root, type, depth, new HashSet<>());
	}

	private static <T> @Nullable T findValue(@Nullable Object root, Class<T> type, int depth, Set<Class<?>> visited) {
		if (root == null || depth < 0 || !visited.add(root.getClass())) {
			return null;
		}
		if (type.isInstance(root)) {
			return type.cast(root);
		}
		Method[] methods = root.getClass().getMethods();
		// Direct hits first, so we never wander off into an unrelated object when the value is right here.
		for (Method m : methods) {
			if (isGetter(m) && type.isAssignableFrom(m.getReturnType())) {
				try {
					Object value = m.invoke(root);
					if (value != null) {
						return type.cast(value);
					}
				} catch (ReflectiveOperationException | RuntimeException ignored) {
				}
			}
		}
		if (depth == 0) {
			return null;
		}
		for (Method m : methods) {
			Class<?> rt = m.getReturnType();
			if (isGetter(m) && rt.getName().startsWith("net.minecraft.") && !rt.isEnum() && !rt.isPrimitive()) {
				try {
					T value = findValue(m.invoke(root), type, depth - 1, visited);
					if (value != null) {
						return value;
					}
				} catch (ReflectiveOperationException | RuntimeException ignored) {
				}
			}
		}
		return null;
	}

	private static boolean isGetter(Method m) {
		return m.getParameterCount() == 0
				&& !Modifier.isStatic(m.getModifiers())
				&& m.getReturnType() != void.class
				&& m.getDeclaringClass() != Object.class
				&& !m.getName().equals("hashCode")
				&& !m.getName().equals("toString")
				&& !m.getName().startsWith("copy")
				&& !m.getName().startsWith("with");
	}
}
