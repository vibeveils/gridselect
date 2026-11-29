package dev.gridselect.gui.world;

import com.mojang.blaze3d.platform.NativeImage;
import dev.gridselect.gui.Badge;
import dev.gridselect.gui.GridTile;
import dev.gridselect.config.GridConfig;
import dev.gridselect.util.Format;
import dev.gridselect.util.Reflect;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelSummary;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.List;

public class WorldTile implements GridTile {
	private static final Logger LOGGER = LoggerFactory.getLogger("Grid Select");
	private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault());
	private static final Identifier HARDCORE_HEART = Identifier.withDefaultNamespace("hud/heart/hardcore_full");
	private static final Identifier WARNING = Identifier.withDefaultNamespace("world_list/warning");
	private static final Identifier ERROR = Identifier.withDefaultNamespace("world_list/error");

	private final LevelSummary summary;
	private final FaviconTexture icon;
	private final Component title;
	private final Component lastPlayedText;
	private final Component modeLine;
	/** Lines that don't depend on the background-loaded stats. */
	private final List<Component> baseDetails = new ArrayList<>();
	private final List<Badge> badges = new ArrayList<>();
	private final Component narration;
	private final @Nullable Badge warning;
	private final GameType gameType;
	private final boolean hardcore;
	private final @Nullable Difficulty difficulty;
	private final boolean cheats;
	private final String versionName;

	// Rebuilt whenever new stats arrive
	private @Nullable WorldStats builtFor;
	private List<Component> details = List.of();
	private List<Component> tooltip = List.of();

	public WorldTile(Minecraft minecraft, LevelSummary summary, int index) {
		this.summary = summary;
		this.icon = FaviconTexture.forWorld(minecraft.getTextureManager(), summary.getLevelId());
		this.loadIcon(findIconPath(minecraft, summary));

		String name = summary.getLevelName();
		if (name == null || name.isBlank()) {
			name = I18n.get("selectWorld.world") + " " + (index + 1);
		}
		this.title = Component.literal(name);

		long lastPlayed = summary.getLastPlayed();
		Component date = lastPlayed > 0L
				? Component.literal(DATE_FORMAT.format(Instant.ofEpochMilli(lastPlayed)))
				: Component.translatable("gridselect.world.neverPlayed");
		this.lastPlayedText = date;

		// --- Game mode / difficulty / cheats --------------------------------------------------
		this.gameType = summary.getGameMode();
		boolean hardcore = summary.isHardcore();
		@Nullable Difficulty difficulty = Reflect.findValue(summary, Difficulty.class, 3);
		boolean cheats = summary.hasCommands();
		this.hardcore = hardcore;
		this.difficulty = difficulty;
		this.cheats = cheats;

		MutableComponent mode = hardcore
				? Component.translatable("gameMode.hardcore").withStyle(ChatFormatting.RED)
				: this.gameType.getLongDisplayName().copy();
		if (difficulty != null && !hardcore) {
			mode.append(Component.literal(" • ")).append(difficulty.getDisplayName());
		}
		if (cheats) {
			mode.append(Component.literal(" • ")).append(Component.translatable("selectWorld.commands"));
		}
		this.modeLine = mode;

		this.badges.add(Badge.item(gameModeIcon(this.gameType), Component.translatable("gridselect.badge.gameMode", this.gameType.getLongDisplayName())));
		if (hardcore) {
			this.badges.add(Badge.sprite(HARDCORE_HEART, Component.translatable("gameMode.hardcore")));
		} else if (difficulty != null) {
			this.badges.add(Badge.item(difficultyIcon(difficulty), Component.translatable("gridselect.badge.difficulty", difficulty.getDisplayName())));
		}
		if (cheats) {
			this.badges.add(Badge.item(new ItemStack(Items.COMMAND_BLOCK), Component.translatable("gridselect.badge.cheats")));
		}
		if (summary.isExperimental()) {
			this.badges.add(Badge.item(new ItemStack(Items.EXPERIENCE_BOTTLE), Component.translatable("gridselect.badge.experimental")));
		}

		// --- Warnings (locked / incompatible / downgrade...) ------------------------------------
		Component info = summary.getInfo();
		boolean problem = summary.isLocked() || summary.isDisabled() || !summary.isCompatible() || summary.isDowngrade()
				|| summary.requiresManualConversion();
		if (summary.isLocked()) {
			this.warning = Badge.sprite(ERROR, Component.translatable("gridselect.badge.locked"));
		} else if (problem) {
			this.warning = Badge.sprite(summary.isDisabled() ? ERROR : WARNING, info);
		} else {
			this.warning = null;
		}

		Component version = summary.getWorldVersionName();
		this.versionName = version.getString();
		this.baseDetails.add(this.modeLine);
		this.baseDetails.add(Component.translatable("gridselect.world.lastPlayed", date));
		this.baseDetails.add(Component.translatable("gridselect.world.version", version));
		this.baseDetails.add(Component.translatable("gridselect.world.folder", summary.getLevelId()));
		if (problem) {
			this.baseDetails.add(info);
		}

		MutableComponent narrate = Component.translatable("gridselect.narration.world", this.title, this.modeLine, date);
		if (problem) {
			narrate.append(CommonComponents.NARRATION_SEPARATOR).append(info);
		}
		this.narration = narrate;
	}

	/**
	 * The world's icon.png. Older versions exposed it on LevelSummary (getIconPath); 26.3 doesn't, so fall back
	 * to the standard location inside the world folder.
	 */
	private static @Nullable Path findIconPath(Minecraft minecraft, LevelSummary summary) {
		if (Reflect.call(summary, "getIconPath", "iconPath") instanceof Path path) {
			return path;
		}
		try {
			return minecraft.getLevelSource().getBaseDir().resolve(summary.getLevelId()).resolve("icon.png");
		} catch (RuntimeException e) {
			return null;
		}
	}

	private void loadIcon(@Nullable Path iconPath) {
		if (iconPath == null || !Files.isRegularFile(iconPath, LinkOption.NOFOLLOW_LINKS)) {
			this.icon.clear();
			return;
		}
		try (InputStream in = Files.newInputStream(iconPath)) {
			this.icon.upload(NativeImage.read(in));
		} catch (Throwable t) {
			LOGGER.warn("Invalid icon for world {}", this.summary.getLevelId(), t);
			this.icon.clear();
		}
	}

	private static ItemStack gameModeIcon(GameType type) {
		return new ItemStack(switch (type) {
			case CREATIVE -> Items.GRASS_BLOCK;
			case ADVENTURE -> Items.FILLED_MAP;
			case SPECTATOR -> Items.ENDER_EYE;
			default -> Items.IRON_SWORD;
		});
	}

	private static ItemStack difficultyIcon(Difficulty difficulty) {
		return new ItemStack(switch (difficulty) {
			case PEACEFUL -> Items.POPPY;
			case EASY -> Items.ZOMBIE_HEAD;
			case NORMAL -> Items.SKELETON_SKULL;
			default -> Items.WITHER_SKELETON_SKULL;
		});
	}

	public LevelSummary summary() {
		return this.summary;
	}

	public WorldStats stats() {
		return WorldStatsLoader.get(this.summary.getLevelId(), this.summary.getLastPlayed());
	}

	public boolean isHardcore() {
		return this.hardcore;
	}

	public @Nullable Difficulty difficulty() {
		return this.difficulty;
	}

	public boolean cheats() {
		return this.cheats;
	}

	public String versionName() {
		return this.versionName;
	}

	private void rebuildIfNeeded() {
		WorldStats stats = this.stats();
		if (stats == this.builtFor) {
			return;
		}
		this.builtFor = stats;
		List<Component> lines = new ArrayList<>(this.baseDetails);
		int insertAt = Math.min(2, lines.size());
		List<Component> extra = new ArrayList<>();
		if (stats.playTimeTicks() != null) {
			extra.add(Component.translatable("gridselect.world.playTime", Format.duration(stats.playTimeTicks())));
		}
		if (stats.worldAgeDays() != null) {
			extra.add(Component.translatable("gridselect.world.age", stats.worldAgeDays()));
		}
		if (stats.createdMillis() != null) {
			extra.add(Component.translatable("gridselect.world.created", Format.date(stats.createdMillis())));
		}
		extra.add(stats.sizeBytes() != null
				? Component.translatable("gridselect.world.size", Format.bytes(stats.sizeBytes()))
				: Component.translatable("gridselect.world.size", Component.translatable("gridselect.world.measuring")));
		lines.addAll(insertAt, extra);
		this.details = List.copyOf(lines);

		List<Component> tip = new ArrayList<>();
		tip.add(this.title.copy().withStyle(ChatFormatting.BOLD));
		tip.addAll(lines);
		if (stats.seed() != null) {
			tip.add(Component.translatable("gridselect.world.seed", Long.toString(stats.seed())).withStyle(ChatFormatting.DARK_GRAY));
		}
		this.tooltip = List.copyOf(tip);
	}

	public GameType gameType() {
		return this.gameType;
	}

	@Override
	public String key() {
		return this.summary.getLevelId();
	}

	@Override
	public Identifier picture() {
		return this.icon.textureLocation();
	}

	@Override
	public Component title() {
		return this.title;
	}

	/** The second line shows whatever the grid is sorted by, so the order always makes sense at a glance. */
	@Override
	public Component subtitle() {
		WorldStats stats = this.stats();
		return switch (GridConfig.get().worldSort) {
			case PLAY_TIME -> stats.playTimeTicks() == null ? this.lastPlayedText
					: Component.translatable("gridselect.world.playTime", Format.duration(stats.playTimeTicks()));
			case WORLD_AGE -> stats.worldAgeDays() == null ? this.lastPlayedText
					: Component.translatable("gridselect.world.age", stats.worldAgeDays());
			case CREATED -> stats.createdMillis() == null ? this.lastPlayedText
					: Component.translatable("gridselect.world.created", Format.date(stats.createdMillis()));
			case SIZE -> stats.sizeBytes() == null ? Component.translatable("gridselect.world.measuring")
					: Format.bytes(stats.sizeBytes());
			case GAME_MODE, DIFFICULTY -> this.modeLine;
			case VERSION -> Component.translatable("gridselect.world.version", this.versionName);
			case NAME -> Component.literal(this.summary.getLevelId());
			default -> this.lastPlayedText;
		};
	}

	@Override
	public List<Component> details() {
		this.rebuildIfNeeded();
		return this.details;
	}

	@Override
	public List<Badge> badges() {
		return this.badges;
	}

	@Override
	public @Nullable Badge cornerBadge() {
		return this.warning;
	}

	@Override
	public List<Component> tooltip() {
		this.rebuildIfNeeded();
		return this.tooltip;
	}

	@Override
	public Component narration() {
		return this.narration;
	}

	@Override
	public boolean dimmed() {
		return this.summary.isLocked() || this.summary.isDisabled();
	}

	@Override
	public void close() {
		this.icon.close();
	}
}
