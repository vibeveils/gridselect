package dev.gridselect.gui.server;

import com.mojang.blaze3d.platform.NativeImage;
import dev.gridselect.config.GridConfig;
import dev.gridselect.gui.Badge;
import dev.gridselect.gui.GridTile;
import dev.gridselect.util.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** A saved server (or a LAN world) in the multiplayer grid. */
public class ServerTile implements GridTile {
	private static final Identifier INCOMPATIBLE = Identifier.withDefaultNamespace("server_list/incompatible");
	private static final Identifier UNREACHABLE = Identifier.withDefaultNamespace("server_list/unreachable");
	private static final Identifier[] PING = {
			Identifier.withDefaultNamespace("server_list/ping_1"),
			Identifier.withDefaultNamespace("server_list/ping_2"),
			Identifier.withDefaultNamespace("server_list/ping_3"),
			Identifier.withDefaultNamespace("server_list/ping_4"),
			Identifier.withDefaultNamespace("server_list/ping_5")
	};
	private static final Identifier[] PINGING = {
			Identifier.withDefaultNamespace("server_list/pinging_1"),
			Identifier.withDefaultNamespace("server_list/pinging_2"),
			Identifier.withDefaultNamespace("server_list/pinging_3"),
			Identifier.withDefaultNamespace("server_list/pinging_4"),
			Identifier.withDefaultNamespace("server_list/pinging_5")
	};

	private final Minecraft minecraft;
	private final ServerData data;
	private final boolean lan;
	private final @Nullable ServerPinger pinger;
	private final Runnable onPersistentChange;
	private final FaviconTexture icon;
	private byte @Nullable [] lastIconBytes;
	private boolean closed;

	/**
	 * @param pinger             null for LAN worlds, which are not pinged
	 * @param onPersistentChange called when something that is saved in servers.dat (the icon) changes
	 */
	public ServerTile(Minecraft minecraft, ServerData data, boolean lan, @Nullable ServerPinger pinger, Runnable onPersistentChange) {
		this.minecraft = minecraft;
		this.data = data;
		this.lan = lan;
		this.pinger = pinger;
		this.onPersistentChange = onPersistentChange;
		this.icon = FaviconTexture.forServer(minecraft.getTextureManager(), data.ip);
		this.refreshIcon();
	}

	public ServerData data() {
		return this.data;
	}

	public boolean isLan() {
		return this.lan;
	}

	@Override
	public void onVisible() {
		// Like vanilla: ping lazily, the first time the server is actually on screen.
		if (!this.closed && !this.lan && this.pinger != null && this.data.state() == ServerData.State.INITIAL) {
			this.pinger.ping(this.data, this::onPingUpdate);
		}
	}

	private void onPingUpdate() {
		if (!this.closed && this.refreshIcon()) {
			this.onPersistentChange.run();
		}
	}

	/** @return true if the icon changed */
	private boolean refreshIcon() {
		byte[] bytes = this.data.getIconBytes();
		if (Arrays.equals(bytes, this.lastIconBytes)) {
			return false;
		}
		this.lastIconBytes = bytes;
		if (bytes == null) {
			this.icon.clear();
			return true;
		}
		try {
			this.icon.upload(NativeImage.read(bytes));
		} catch (Throwable t) {
			// Bad icon from the server: drop it like vanilla does
			this.data.setIconBytes(null);
			this.lastIconBytes = null;
			this.icon.clear();
		}
		return true;
	}

	// ---------------------------------------------------------------------------------------------

	private ServerData.State state() {
		return this.data.state();
	}

	private List<Component> motdLines() {
		return this.data.motd == null ? List.of() : Texts.lines(this.data.motd);
	}

	private @Nullable Component players() {
		return this.data.status == null || this.data.status.getString().isBlank() ? null : this.data.status;
	}

	@Override
	public String key() {
		return (this.lan ? "lan:" : "server:") + this.data.ip;
	}

	@Override
	public Identifier picture() {
		return this.icon.textureLocation();
	}

	@Override
	public Component title() {
		return Component.literal(this.data.name);
	}

	@Override
	public Component subtitle() {
		if (this.lan) {
			return Component.translatable("lanServer.title");
		}
		if (this.state() == ServerData.State.INITIAL || this.state() == ServerData.State.PINGING) {
			return Component.translatable("multiplayer.status.pinging");
		}
		List<Component> lines = this.motdLines();
		return lines.isEmpty() ? CommonComponents.EMPTY : lines.get(0);
	}

	@Override
	public List<Component> details() {
		List<Component> out = new ArrayList<>(this.motdLines());
		if (this.lan) {
			out.add(0, Component.translatable("lanServer.title"));
		}
		Component players = this.players();
		if (players != null && this.state() == ServerData.State.SUCCESSFUL) {
			out.add(Component.translatable("gridselect.server.players", players));
		}
		if (this.state() == ServerData.State.SUCCESSFUL && this.data.ping >= 0) {
			out.add(Component.translatable("gridselect.server.ping", this.data.ping));
		}
		if (this.data.version != null && !this.data.version.getString().isBlank() && !this.lan) {
			out.add(Component.translatable("gridselect.server.version", this.data.version));
		}
		if (GridConfig.get().showServerAddresses) {
			out.add(Component.translatable("gridselect.server.address", this.data.ip));
		}
		return out;
	}

	@Override
	public List<Badge> badges() {
		List<Badge> out = new ArrayList<>();
		if (this.lan) {
			out.add(Badge.item(new ItemStack(Items.COMPARATOR), Component.translatable("lanServer.title")).withText(Component.literal("LAN")));
			return out;
		}
		Component players = this.players();
		if (players != null && this.state() == ServerData.State.SUCCESSFUL) {
			MutableComponent tip = Component.translatable("gridselect.server.players", players).copy();
			if (this.data.playerList != null && !this.data.playerList.isEmpty()) {
				for (Component name : this.data.playerList) {
					tip.append(Component.literal("\n")).append(name);
				}
			}
			out.add(Badge.item(new ItemStack(Items.PLAYER_HEAD), tip).withText(players));
		}
		if (this.state() == ServerData.State.INCOMPATIBLE) {
			out.add(Badge.sprite(Identifier.withDefaultNamespace("world_list/warning"),
					Component.translatable("gridselect.server.incompatible", this.data.version)));
		}
		return out;
	}

	@Override
	public @Nullable Badge cornerBadge() {
		if (this.lan) {
			return null;
		}
		return switch (this.state()) {
			case INITIAL, PINGING -> {
				int frame = (int) (Util.getMillis() / 100L + this.data.ip.hashCode() * 2L) % 8;
				if (frame < 0) {
					frame += 8;
				}
				if (frame > 4) {
					frame = 8 - frame;
				}
				yield Badge.wideSprite(PINGING[frame], Component.translatable("multiplayer.status.pinging"));
			}
			case UNREACHABLE -> Badge.wideSprite(UNREACHABLE, Component.translatable("multiplayer.status.no_connection"));
			case INCOMPATIBLE -> Badge.wideSprite(INCOMPATIBLE, Component.translatable("multiplayer.status.incompatible"));
			default -> {
				long ping = this.data.ping;
				int bars = ping < 0 ? 0 : ping < 150 ? 4 : ping < 300 ? 3 : ping < 600 ? 2 : ping < 1000 ? 1 : 0;
				yield Badge.wideSprite(PING[bars], Component.translatable("multiplayer.status.ping", ping));
			}
		};
	}

	@Override
	public List<Component> tooltip() {
		List<Component> out = new ArrayList<>();
		out.add(this.title().copy().withStyle(ChatFormatting.BOLD));
		out.addAll(this.details());
		return out;
	}

	@Override
	public Component narration() {
		MutableComponent n = Component.translatable("gridselect.narration.server", this.data.name);
		if (this.lan) {
			n.append(CommonComponents.NARRATION_SEPARATOR).append(Component.translatable("lanServer.title"));
		}
		switch (this.state()) {
			case INITIAL, PINGING -> n.append(CommonComponents.NARRATION_SEPARATOR).append(Component.translatable("multiplayer.status.pinging"));
			case UNREACHABLE -> n.append(CommonComponents.NARRATION_SEPARATOR).append(Component.translatable("multiplayer.status.no_connection"));
			case INCOMPATIBLE -> n.append(CommonComponents.NARRATION_SEPARATOR).append(Component.translatable("multiplayer.status.incompatible"));
			default -> {
				Component players = this.players();
				if (players != null) {
					n.append(CommonComponents.NARRATION_SEPARATOR).append(Component.translatable("gridselect.server.players", players));
				}
			}
		}
		for (Component line : this.motdLines()) {
			n.append(CommonComponents.NARRATION_SEPARATOR).append(line);
		}
		return n;
	}

	@Override
	public boolean dimmed() {
		return !this.lan && this.state() == ServerData.State.UNREACHABLE;
	}

	@Override
	public void close() {
		this.closed = true;
		this.icon.close();
	}
}
