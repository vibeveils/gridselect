package dev.gridselect.gui.server;

import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.UnknownHostException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pings servers the same way vanilla's server list does (on a small background pool), updating the
 * {@link ServerData} in place. The tiles simply read the data every frame.
 */
final class ServerPinger implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");
	private static final Component CANT_RESOLVE = Component.translatable("multiplayer.status.cannot_resolve").withStyle(ChatFormatting.DARK_RED);
	private static final Component CANT_CONNECT = Component.translatable("multiplayer.status.cannot_connect").withStyle(ChatFormatting.DARK_RED);
	private static final AtomicInteger THREADS = new AtomicInteger();

	private final Minecraft minecraft;
	private final ServerStatusPinger pinger = new ServerStatusPinger();
	private final ExecutorService pool = Executors.newFixedThreadPool(5, runnable -> {
		Thread thread = new Thread(runnable, "Grid Select Server Pinger #" + THREADS.incrementAndGet());
		thread.setDaemon(true);
		return thread;
	});
	private volatile boolean closed;

	ServerPinger(Minecraft minecraft) {
		this.minecraft = minecraft;
	}

	/** Starts pinging; {@code onUpdate} runs on the render thread whenever the data changes. */
	void ping(ServerData data, Runnable onUpdate) {
		if (this.closed) {
			return;
		}
		data.setState(ServerData.State.PINGING);
		data.motd = CommonComponents.EMPTY;
		data.status = CommonComponents.EMPTY;
		this.pool.submit(() -> {
			try {
				this.invokePing(data,
						() -> this.minecraft.execute(onUpdate),
						() -> {
							data.setState(data.protocol == SharedConstants.getProtocolVersion()
									? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE);
							this.minecraft.execute(onUpdate);
						});
			} catch (UnknownHostException e) {
				data.setState(ServerData.State.UNREACHABLE);
				data.motd = CANT_RESOLVE;
				this.minecraft.execute(onUpdate);
			} catch (Throwable e) {
				data.setState(ServerData.State.UNREACHABLE);
				data.motd = CANT_CONNECT;
				this.minecraft.execute(onUpdate);
			}
		});
	}

	/**
	 * Calls {@code ServerStatusPinger#pingServer}. Its trailing parameters have changed between versions
	 * (e.g. an event-loop holder was added), so the call is built reflectively from the parameter types.
	 */
	private void invokePing(ServerData data, Runnable onPersistentChange, Runnable onResponse) throws Throwable {
		Method method = null;
		for (Method m : ServerStatusPinger.class.getMethods()) {
			if (m.getName().equals("pingServer") && m.getParameterCount() >= 1 && m.getParameterTypes()[0] == ServerData.class) {
				method = m;
				break;
			}
		}
		if (method == null) {
			throw new NoSuchMethodException("ServerStatusPinger#pingServer");
		}
		Class<?>[] types = method.getParameterTypes();
		Object[] args = new Object[types.length];
		int runnables = 0;
		for (int i = 0; i < types.length; i++) {
			Class<?> type = types[i];
			if (type == ServerData.class) {
				args[i] = data;
			} else if (type == Runnable.class) {
				args[i] = runnables++ == 0 ? onPersistentChange : onResponse;
			} else if (type == boolean.class) {
				args[i] = this.useNativeTransport();
			} else {
				args[i] = this.createArgument(type);
			}
		}
		try {
			method.invoke(this.pinger, args);
		} catch (InvocationTargetException e) {
			throw e.getCause() != null ? e.getCause() : e;
		}
	}

	/** Builds helper arguments such as {@code EventLoopGroupHolder.remote(useNativeTransport)}. */
	private Object createArgument(Class<?> type) throws ReflectiveOperationException {
		Method fallback = null;
		for (Method m : type.getMethods()) {
			if (!Modifier.isStatic(m.getModifiers()) || !type.isAssignableFrom(m.getReturnType())) {
				continue;
			}
			if (m.getParameterCount() == 1 && m.getParameterTypes()[0] == boolean.class) {
				if (m.getName().equals("remote")) {
					return m.invoke(null, this.useNativeTransport());
				}
				fallback = fallback == null ? m : fallback;
			}
		}
		if (fallback != null) {
			return fallback.invoke(null, this.useNativeTransport());
		}
		throw new NoSuchMethodException("No factory for " + type.getName());
	}

	private boolean useNativeTransport() {
		Object value = dev.gridselect.util.Reflect.call(this.minecraft.options, "useNativeTransport");
		return value instanceof Boolean b ? b : true;
	}

	void tick() {
		try {
			this.pinger.tick();
		} catch (RuntimeException e) {
			LOGGER.debug("Pinger tick failed", e);
		}
	}

	@Override
	public void close() {
		this.closed = true;
		this.pool.shutdownNow();
		this.pinger.removeAll();
	}
}
