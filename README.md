# Grid Select (Fabric, Minecraft 26.3)

Grid Select replaces the **Select World** and **Play Multiplayer** lists with a grid of tiles you can customise. Each tile shows its icon, name and small info icons. Hovering or selecting a tile shows more detail. The screens still look like vanilla: the same list background, separators, buttons and white selection outline.

## Features

**World tiles**
- Shows the world icon (cropped so it doesn't stretch), the world name and when you last played it.
- Info icons, drawn from the game's own item textures (real items can't be created on the title screen in 26.3):
  - Game mode: iron sword for Survival, grass block for Creative, map for Adventure, Eye of Ender for Spectator.
  - Difficulty: poppy for Peaceful, then rotten flesh, bone and wither rose for Easy, Normal and Hard.
  - Hardcore heart, a command block minecart if cheats are on, and an XP bottle for experimental features.
  - A warning or error marker in the corner when a world is locked, from another version or can't be opened.
- Hover over an icon to see what it means.

**Server tiles**
- Shows the server icon, name, the first line of the MOTD and the ping bars.
- Shows the player count, with the names of online players in the tooltip.
- Marks servers running an incompatible version. LAN worlds appear automatically.

**Sorting** (buttons to the left of the search box)
- **Sort:** button — click to cycle what the grid is sorted by (Shift+click goes backwards); the arrow button beside it flips the order. Each sort starts in its natural direction, e.g. Last Played starts with the most recent.
- Worlds: Last Played, Name, Created, Play Time, World Age (in-game days), Size on disk, Game Mode, Difficulty, Game Version.
- Servers: Your Order (the saved order — the only one where Shift+arrows reorders), Name, Ping, Players online.
- The second line of each world tile switches to show the value being sorted by (e.g. "Played for 12h 4m", "145 MB"), so the order is obvious at a glance.
- Worlds whose value isn't known go to the end either way.

**Filters** (hopper button; the barrier button next to it clears them all)
- Game Mode (Survival, **Hardcore**, Creative, Adventure, Spectator), Difficulty, Cheats on/off, Experimental features.
- Play Time: under 1 hour, 1–10 h, 10–100 h, 100+ h (real time played, from the world's statistics).
- World Age in in-game days: Fresh (under a day), A few days, Weeks, Months, Years.
- Last Played: last 24 hours / week / month, over a month ago, over a year ago.
- Size on disk, and Game Version (this version / any other).
- "5 of 20 shown (2 filters)" appears at the top right whenever anything is hidden. Filters and sort are remembered between sessions.

**Where the extra world info comes from.** Vanilla only lists name, mode, last played and version, so Grid Select reads the rest from each world folder in the background (results are cached and only re-read after you play the world again): play time from `stats/*.json`, world age and seed from `level.dat` (with its own tiny NBT reader, so game updates can't break it), size by adding up the folder, and the created date from the folder's creation time — so a world you copied or restored from a backup shows the date of the copy. Sizes appear a moment after the screen opens; the grid re-sorts/filters as they arrive without jumping your scroll position.

**More detail when you want it**
- *Details on Hover*: while a tile is hovered (or selected with the keyboard), a dark panel slides over its picture with the full details.
- *Hover Tooltips*: hover a tile for a moment to get a tooltip with everything known about it.
- *Details Bar*: a summary of the selected tile sits above the buttons.

**All actions are still there**
- Worlds: Play, Create, Edit, Delete.
- Servers: Join, Direct Connection, Add, Edit, Delete, Refresh.
- **Classic list view** (book button next to the search box) opens the untouched vanilla screen, for anything the grid doesn't cover, such as Re-Create.

## Keyboard and accessibility

| Key | Action |
| --- | --- |
| Arrow keys | Move between tiles. At the edge of the grid, focus moves to the search box or buttons |
| Tab / Shift+Tab | Move between the search box, layout buttons, grid and footer buttons |
| Enter / Space | Play the world / join the server |
| Delete | Delete the selected world or server (asks first) |
| Home / End, Page Up / Page Down | Jump through the grid |
| Shift + arrow keys | Reorder servers (when no search is active) |
| Start typing | Jumps to the search box |
| Ctrl+F | Focus the search box |
| Tab to the Sort / order / filter buttons, then Enter | Change sorting and filters without a mouse (Shift+Enter cycles the sort backwards) |
| F5 | Refresh the server list |

The narrator reads the selected tile, its position ("tile 3 of 12, row 1, column 3") and the controls. The settings screen uses vanilla option widgets, so it works fully with the keyboard and narrator.

## Options

Open them with the painting button next to the search box, or from Mod Menu if you have it installed.

| Option | What it does |
| --- | --- |
| Grid for Worlds / Grid for Servers | Turn the grid on or off for each screen |
| Tile Style | **Card** (big picture on top) or **Compact** (small picture beside the text) |
| Tile Size | Preferred tile width, 80–320px |
| Tile Spacing | Gap between tiles |
| Columns | Auto (as many as fit) or a fixed number |
| Fill Row Width | Stretch tiles slightly so rows fill the page |
| Page Margins | Empty space on the left and right, as a % of screen width |
| Max Page Width | Limit on how wide the grid can get (useful on ultrawide screens), or unlimited |
| GUI Scale | GUI scale for these two screens only. The rest of the game keeps its normal scale |
| Info Icons, Details on Hover, Hover Tooltips, Details Bar, Animations | Turn each one on or off |
| Show Server Addresses | Off by default so server IPs don't show up in streams or screenshots |

Settings are saved in `config/gridselect.json`.

## Building

You need Java 25 and an internet connection, so Gradle can download Minecraft, Loom and Fabric:

```
./gradlew build
```

The mod jar ends up in `build/libs/`. Put it in your `mods` folder along with Fabric Loader 0.19.5 or newer. Fabric API isn't needed at runtime. `./gradlew runClient` starts a test client.

### Building on GitHub (no local setup needed)

`.github/workflows/build.yml` builds the mod with GitHub Actions:

1. Create a GitHub repository and push this folder to it.
2. Every push and pull request is built automatically. Open the **Actions** tab, pick the run, and download the jar from **Artifacts**. You can also start a build by hand with **Run workflow**.
3. To publish a release, push a version tag. For example, `git tag v1.0.0 && git push origin v1.0.0` builds version `1.0.0` and creates a GitHub Release with the jar attached and auto-generated release notes.

If a build fails, the compiler output is in the run log, and Gradle's reports are uploaded as a `build-reports` artifact.

### If something doesn't compile

The code was written for the 26.3 names used by Fabric API and Mod Menu's 26.3 branches, but it hasn't been compiled against the real game jar yet. If the compiler complains, look at these first:

- **`GuiGraphicsExtractor`**: `blit`, `fillGradient` and `setTooltipForNextFrame(List<FormattedCharSequence>, x, y)` are used in `TileRenderer`, `TileGrid`, `Draw` and `IconButton`.
- **`LevelSummary`** getters, in `WorldTile` and `WorldGridScreen`.
- **`OptionInstance`**, in `GridConfigScreen`.
- **`MouseButtonEvent`**, specifically its `buttonInfo()` accessor, in `GridScreen.scaled`.

A few values that moved around in recent versions are read through reflection, so they can't break the build: world difficulty, the server ping call and the window's GUI scale. If one of those lookups fails, that one detail is hidden and the rest of the screen still works.

## How it works

- `GuiMixin` hooks `Gui.setScreen`. Whenever the game opens the vanilla `SelectWorldScreen` or `JoinMultiplayerScreen`, the grid version opens instead. Only those exact classes are swapped; other mods' subclasses are left alone. Screens opened through "Classic list view" are never swapped.
- `TileGrid` is a single focusable widget, like vanilla's selection lists. It handles layout, scrolling, mouse and keyboard input, and narration, and `TileRenderer` draws each tile.
- `GridScreen` lays everything out in its own coordinate space and draws it through a scaled transform. That is how the per-screen GUI scale works without changing the game's setting.
