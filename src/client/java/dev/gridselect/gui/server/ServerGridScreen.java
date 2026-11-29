package dev.gridselect.gui.server;

import com.mojang.blaze3d.platform.InputConstants;
import dev.gridselect.ScreenReplacer;
import dev.gridselect.config.GridConfig;
import dev.gridselect.config.ServerSort;
import dev.gridselect.util.Reflect;
import dev.gridselect.gui.GridScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DirectJoinServerScreen;
import net.minecraft.client.gui.screens.ManageServerScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.server.LanServer;
import net.minecraft.client.server.LanServerDetection;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Grid replacement for the vanilla "Play Multiplayer" screen. */
public class ServerGridScreen extends GridScreen<ServerTile> {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");

	private @Nullable ServerList servers;
	private @Nullable ServerPinger pinger;
	private LanServerDetection.@Nullable LanServerList lanServerList;
	private LanServerDetection.@Nullable LanServerDetector lanServerDetector;
	private List<LanServer> lanServers = List.of();
	/** Tiles are reused across rebuilds so ping results and icons survive reordering / LAN updates. */
	private final Map<ServerData, ServerTile> tileCache = new IdentityHashMap<>();
	private final Map<String, ServerTile> lanTileCache = new java.util.HashMap<>();

	private @Nullable Button joinButton;
	private @Nullable Button editButton;
	private @Nullable Button deleteButton;
	private @Nullable ServerData editingServer;

	public ServerGridScreen(Screen lastScreen) {
		super(Component.translatable("multiplayer.title"), lastScreen);
	}

	@Override
	protected Component gridName() {
		return Component.translatable("gridselect.grid.servers");
	}

	@Override
	protected Component searchHint() {
		return Component.translatable("gridselect.server.search");
	}

	@Override
	protected boolean isReorderable() {
		return true;
	}

	@Override
	protected void addFooterButtons(int row1Y, int row2Y) {
		List<Button> row1 = this.footerButtons(row1Y, List.of(
				Button.builder(Component.translatable("selectServer.select"), b -> this.joinSelected()),
				Button.builder(Component.translatable("selectServer.direct"), b -> this.directConnect()),
				Button.builder(Component.translatable("selectServer.add"), b -> this.addServer())
		));
		this.joinButton = row1.get(0);
		List<Button> row2 = this.footerButtons(row2Y, List.of(
				Button.builder(Component.translatable("selectServer.edit"), b -> this.editSelected()),
				Button.builder(Component.translatable("selectServer.delete"), b -> this.confirmDelete()),
				Button.builder(Component.translatable("selectServer.refresh"), b -> this.reload()),
				Button.builder(CommonComponents.GUI_BACK, b -> this.onClose())
		));
		this.editButton = row2.get(0);
		this.deleteButton = row2.get(1);
	}

	@Override
	protected void updateButtons(@Nullable ServerTile selected) {
		if (this.joinButton == null || this.editButton == null || this.deleteButton == null) {
			return;
		}
		this.joinButton.active = selected != null;
		boolean saved = selected != null && !selected.isLan();
		this.editButton.active = saved;
		this.deleteButton.active = saved;
	}

	// ---------------------------------------------------------------------------------------------
	// Sorting

	@Override
	protected boolean hasSorting() {
		return true;
	}

	@Override
	protected Component sortName() {
		return GridConfig.get().serverSort.displayName();
	}

	@Override
	protected Component orderLabel() {
		GridConfig c = GridConfig.get();
		return c.serverSort.orderName(c.serverSortDescending);
	}

	@Override
	protected boolean sortDescending() {
		return GridConfig.get().serverSortDescending;
	}

	@Override
	protected void cycleSort(boolean backwards) {
		GridConfig c = GridConfig.get();
		c.serverSort = c.serverSort.cycle(backwards);
		c.serverSortDescending = c.serverSort.defaultDescending;
	}

	@Override
	protected void toggleOrder() {
		GridConfig c = GridConfig.get();
		c.serverSortDescending = !c.serverSortDescending;
	}

	@Override
	protected @Nullable Comparator<ServerTile> comparator() {
		GridConfig c = GridConfig.get();
		boolean desc = c.serverSortDescending;
		if (c.serverSort == ServerSort.CUSTOM) {
			if (!desc) {
				return null;
			}
			List<ServerTile> order = new ArrayList<>(this.allTiles());
			Map<ServerTile, Integer> index = new IdentityHashMap<>();
			for (int i = 0; i < order.size(); i++) {
				index.put(order.get(i), i);
			}
			return (a, b) -> Integer.compare(index.getOrDefault(b, 0), index.getOrDefault(a, 0));
		}
		Comparator<ServerTile> byName = Comparator.comparing((ServerTile t) -> t.data().name, String.CASE_INSENSITIVE_ORDER);
		if (c.serverSort == ServerSort.NAME) {
			return desc ? byName.reversed() : byName;
		}
		// Snapshot values: pings land on other threads while sorting.
		Map<ServerTile, Long> keys = new IdentityHashMap<>();
		for (ServerTile tile : this.allTiles()) {
			ServerData data = tile.data();
			Long value = null;
			if (!tile.isLan() && data.state() == ServerData.State.SUCCESSFUL) {
				if (c.serverSort == ServerSort.PING) {
					value = data.ping;
				} else if (Reflect.call(data.players, "online") instanceof Number online) {
					value = online.longValue();
				}
			}
			keys.put(tile, value);
		}
		return (a, b) -> {
			Long x = keys.get(a);
			Long y = keys.get(b);
			if (x == null || y == null) {
				return x == null && y == null ? byName.compare(a, b) : x == null ? 1 : -1;
			}
			int result = desc ? Long.compare(y, x) : Long.compare(x, y);
			return result != 0 ? result : byName.compare(a, b);
		};
	}

	@Override
	protected boolean matchesSearch(ServerTile tile, String search) {
		if (super.matchesSearch(tile, search)) {
			return true;
		}
		String motd = tile.data().motd == null ? "" : tile.data().motd.getString();
		return motd.toLowerCase(Locale.ROOT).contains(search) || tile.data().ip.toLowerCase(Locale.ROOT).contains(search);
	}

	// ---------------------------------------------------------------------------------------------
	// Loading

	@Override
	protected void reload() {
		this.stopBackgroundWork();
		this.tileCache.clear();
		this.lanTileCache.clear();
		this.lanServers = List.of();
		if (this.grid != null) {
			this.grid.setPlaceholder(Component.translatable("gridselect.server.empty"));
		}

		this.servers = new ServerList(this.minecraft);
		this.servers.load();
		this.pinger = new ServerPinger(this.minecraft);

		this.lanServerList = new LanServerDetection.LanServerList();
		try {
			this.lanServerDetector = new LanServerDetection.LanServerDetector(this.lanServerList);
			this.lanServerDetector.start();
		} catch (Exception e) {
			LOGGER.warn("Unable to start LAN server detection: {}", e.getMessage());
			this.lanServerDetector = null;
		}
		this.rebuildTiles();
	}

	private void rebuildTiles() {
		if (this.servers == null) {
			return;
		}
		List<ServerTile> tiles = new ArrayList<>();
		Map<ServerData, ServerTile> stillUsed = new IdentityHashMap<>();
		for (int i = 0; i < this.servers.size(); i++) {
			ServerData data = this.servers.get(i);
			ServerTile tile = this.tileCache.get(data);
			if (tile == null) {
				tile = new ServerTile(this.minecraft, data, false, this.pinger, this::saveServers);
			}
			stillUsed.put(data, tile);
			tiles.add(tile);
		}
		this.tileCache.clear();
		this.tileCache.putAll(stillUsed);

		Map<String, ServerTile> lanStillUsed = new java.util.HashMap<>();
		for (LanServer lan : this.lanServers) {
			String key = lan.getAddress();
			ServerTile tile = this.lanTileCache.get(key);
			if (tile == null) {
				ServerData data = new ServerData(lan.getMotd(), lan.getAddress(), ServerData.Type.LAN);
				tile = new ServerTile(this.minecraft, data, true, null, () -> {
				});
			}
			lanStillUsed.put(key, tile);
			tiles.add(tile);
		}
		this.lanTileCache.clear();
		this.lanTileCache.putAll(lanStillUsed);
		this.setAllTiles(tiles);
	}

	private void saveServers() {
		if (this.servers != null) {
			this.servers.save();
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (this.lanServerList != null) {
			List<LanServer> dirty = this.lanServerList.takeDirtyServers();
			if (dirty != null) {
				this.lanServers = List.copyOf(dirty);
				this.rebuildTiles();
			}
		}
		if (this.pinger != null) {
			this.pinger.tick();
		}
		// Ping / player sorts change as results come in
		if (GridConfig.get().serverSort == ServerSort.PING || GridConfig.get().serverSort == ServerSort.PLAYERS) {
			this.markViewDirty();
		}
	}

	private void stopBackgroundWork() {
		if (this.lanServerDetector != null) {
			this.lanServerDetector.interrupt();
			this.lanServerDetector = null;
		}
		if (this.pinger != null) {
			this.pinger.close();
			this.pinger = null;
		}
	}

	@Override
	public void removed() {
		this.stopBackgroundWork();
		super.removed();
		this.tileCache.clear();
		this.lanTileCache.clear();
	}

	@Override
	protected Component noSelectionText() {
		if (this.lanServers.isEmpty() && this.lanServerDetector != null) {
			String dots = ".".repeat((int) (Util.getMillis() / 300L % 4L));
			return Component.translatable("lanServer.scanning").append(dots);
		}
		return super.noSelectionText();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_F5) {
			this.reload();
			return true;
		}
		return super.keyPressed(event);
	}

	// ---------------------------------------------------------------------------------------------
	// Actions

	@Override
	public void activate(ServerTile tile) {
		this.join(tile.data());
	}

	@Override
	public void delete(ServerTile tile) {
		this.confirmDelete();
	}

	@Override
	public boolean move(ServerTile tile, int from, int to) {
		// Only saved servers can be reordered, in the saved order, and only while the list isn't filtered (indices must match).
		GridConfig config = GridConfig.get();
		if (this.servers == null || tile.isLan() || this.searchBox == null || !this.searchBox.getValue().isEmpty()
				|| config.serverSort != ServerSort.CUSTOM || config.serverSortDescending) {
			return false;
		}
		int size = this.servers.size();
		if (from < 0 || from >= size) {
			return false;
		}
		int target = Math.max(0, Math.min(size - 1, to));
		if (target == from) {
			return false;
		}
		int step = target > from ? 1 : -1;
		for (int i = from; i != target; i += step) {
			this.servers.swap(i, i + step);
		}
		this.servers.save();
		this.rebuildTiles();
		return true;
	}

	private void joinSelected() {
		ServerTile tile = this.selectedTile();
		if (tile != null) {
			this.join(tile.data());
		}
	}

	private void join(ServerData data) {
		ConnectScreen.startConnecting(this, this.minecraft, ServerAddress.parseString(data.ip), data, false, null);
	}

	private void directConnect() {
		ServerData editing = new ServerData(I18n.get("selectServer.defaultName"), "", ServerData.Type.OTHER);
		this.editingServer = editing;
		this.minecraft.gui.setScreen(new DirectJoinServerScreen(this, confirmed -> {
			if (confirmed && this.servers != null) {
				ServerData existing = this.servers.get(editing.ip);
				if (existing == null) {
					this.servers.add(editing, true);
					this.servers.save();
					this.join(editing);
				} else {
					this.join(existing);
				}
			} else {
				this.minecraft.gui.setScreen(this);
			}
		}, editing));
	}

	private void addServer() {
		ServerData editing = new ServerData(I18n.get("selectServer.defaultName"), "", ServerData.Type.OTHER);
		this.editingServer = editing;
		this.minecraft.gui.setScreen(new ManageServerScreen(this, Component.translatable("gridselect.server.addTitle"), confirmed -> {
			if (confirmed && this.servers != null) {
				ServerData unhidden = this.servers.unhide(editing.ip);
				if (unhidden != null) {
					unhidden.copyNameIconFrom(editing);
				} else {
					this.servers.add(editing, false);
				}
				this.servers.save();
			}
			this.minecraft.gui.setScreen(this);
		}, editing));
	}

	private void editSelected() {
		ServerTile tile = this.selectedTile();
		if (tile == null || tile.isLan()) {
			return;
		}
		ServerData original = tile.data();
		ServerData editing = new ServerData(original.name, original.ip, ServerData.Type.OTHER);
		editing.copyFrom(original);
		this.editingServer = editing;
		this.minecraft.gui.setScreen(new ManageServerScreen(this, Component.translatable("gridselect.server.editTitle"), confirmed -> {
			if (confirmed && this.servers != null) {
				original.name = editing.name;
				original.ip = editing.ip;
				original.copyFrom(editing);
				this.servers.save();
			}
			this.minecraft.gui.setScreen(this);
		}, editing));
	}

	private void confirmDelete() {
		ServerTile tile = this.selectedTile();
		if (tile == null || tile.isLan()) {
			return;
		}
		ServerData data = tile.data();
		this.minecraft.gui.setScreen(new ConfirmScreen(
				confirmed -> {
					if (confirmed && this.servers != null) {
						this.servers.remove(data);
						this.servers.save();
					}
					this.minecraft.gui.setScreen(this);
				},
				Component.translatable("selectServer.deleteQuestion"),
				Component.translatable("selectServer.deleteWarning", data.name),
				Component.translatable("selectServer.deleteButton"),
				CommonComponents.GUI_CANCEL));
	}

	@Override
	protected void openClassic() {
		ScreenReplacer.openVanillaServers(this.lastScreen);
	}
}
