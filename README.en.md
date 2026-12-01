# Vanilla Map Enhance

[Tiếng Việt](README.md) · **English**

A Fabric mod for Minecraft `26.3` that makes vanilla maps easier to read without changing the vanilla map format: more natural colors, 2D terrain shading, and a map book that draws at maximum detail by itself. The whole palette lives in a JSON file that players and server owners can edit.

## Features

### More natural map colors
- Short and tall grass, dry grass, ferns, bushes, dead bushes and tinted glass are skipped by the surface scan, so the map shows the ground below instead of noisy green dots.
- Flowers show their own color, lava is orange at full brightness, rails appear on the map in a metal color, and redstone lamps differ when lit and unlit.
- Grass, leaves and water are tinted by biome: olive grass in savannas and badlands, darker moss and water in swamps, turquoise warm oceans, cooler, darker grass in taiga, meadows and cold regions; darker spruce, birch and dark oak leaves and vivid jungle leaves so each forest type stands out; and more.
- Tinted glass darkens whatever is below it. Lit copper bulbs show yellow, dimmer as they oxidize.

The full list is in [`default.json`](src/main/resources/vanilla_map_enhance/map_colors/default.json), and [all of it can be customized](#custom-colors).

### 2D terrain shading
- Light comes from the northwest and uses height differences along both the north–south and east–west axes. Vanilla only uses north–south.
- Uses all 4 vanilla map brightness levels: 1-block slopes read crisply without checkerboard noise, and cliffs of 3 blocks or more use the darkest level.
- Water has 4 depth bands: shallow, medium, regular sea, and deep ocean.
- Only reads chunks that are already loaded, and never loads extra chunks.

### Maps while rowing
- Filled maps and map books stay raised in the main hand and the offhand while rowing a boat.

### Map book
- Recipe: 1 Book + 1 Empty Map (shapeless, fits the inventory grid).
- Keep it anywhere in your inventory: it creates and updates `128 × 128` maximum-detail map tiles as you explore. It also pre-creates neighboring tiles within drawing range, so corners are never missing.
- To merge an existing map, hold a maximum-detail, unlocked `filled_map` and right-click the book in your inventory (the way you add items to a bundle).
- Right-click a banner to pin or unpin it as a map marker.
- Right-click in the air to open the world map screen: drag to pan, scroll to zoom, with a compass, cursor coordinates and a button to re-center on yourself.
- While held, the book shows the nearest tile like a regular map.

## Custom colors

The first time a world opens, the mod creates two files in `config/vanilla_map_enhance/`:

| File | Purpose |
|---|---|
| `colors.json` | **Your** file. Rules here are checked **before** the default palette. |
| `colors.default.json` | Reference copy of the default palette. It is rewritten on every load, so don't edit it. |

After editing, run `/vme reload` in game (requires OP) or `/reload`. Map pixels are repainted as you revisit an area. The command also prints mistakes such as unknown blocks, colors or keys, and the full list goes to the server log.

> Map colors are computed on the **server**. In singleplayer, that is your own game. On a multiplayer server, only the server's config file applies.

### File structure

```json
{
  "replace_defaults": false,
  "slope_shading": true,
  "skip": ["minecraft:leaf_litter[segment_amount=1|2]"],
  "unskip": ["minecraft:bush"],
  "rules": [
    { "blocks": "minecraft:lava", "color": "fire" },
    { "blocks": "minecraft:grass_block", "biomes": "minecraft:plains", "color": "color_light_green" },
    { "blocks": "#minecraft:leaves", "biomes": "temperature<=0.3", "darken": 1 },
    { "blocks": "othermod:glowing_moss", "brightness": "high" }
  ]
}
```

The file must be standard JSON: no comments and no trailing comma after the last item. On a syntax error, the mod reports the line and column and uses only the default palette until it is fixed.

| Key | Default | Meaning |
|---|---|---|
| `replace_defaults` | `false` | `true`: drop the default palette and use only your rules. |
| `slope_shading` | `true` | `false`: turn off 2D shading and use vanilla-style shading. |
| `skip` | `[]` | Blocks the surface scan looks through, added to the default list. |
| `unskip` | `[]` | Removes blocks from `skip`, including the default list. |
| `rules` | `[]` | List of color rules, described below. |

### What a rule contains

| Key | Required | Meaning |
|---|---|---|
| `blocks` | yes | One string or a list: `"minecraft:lava"`, a block tag `"#minecraft:leaves"`, a block with state `"minecraft:redstone_lamp[lit=true]"`, and several values separated by `\|`, as in `"[segment_amount=1\|2]"`. Blocks from other mods work too. |
| `biomes` | no | A biome `"minecraft:swamp"`, a biome tag `"#minecraft:is_taiga"`, or a temperature condition `"temperature<=0.3"` (`<`, `<=`, `>`, `>=`). Omit it to match every biome. |
| `color` | * | A map color name (see the list below). |
| `darken` | * | Extra darkening steps, `0` to `3`, applied after terrain or water-depth shading. |
| `brightness` | * | Forces a fixed brightness: `high`, `normal`, `low`, `lowest`. It applies to the whole column, so tinted glass, for example, darkens what is under it. It cannot be combined with `biomes`. |

\* Every rule needs at least one of `color`, `darken`, `brightness`.

**Priority:** rules are read top to bottom. For each property (`color`, `darken`, `brightness`), the **first** matching rule that sets that property is used, so put specific rules (with `biomes`) above general ones. Rules from `colors.json` always come before the whole default palette.

A block that vanilla doesn't draw on maps (rails, for example) becomes visible when it has a `color` rule **without** `biomes`.

### Valid color names

`grass` `sand` `wool` `fire` `ice` `metal` `plant` `snow` `clay` `dirt` `stone` `water` `wood` `quartz` `color_orange` `color_magenta` `color_light_blue` `color_yellow` `color_light_green` `color_pink` `color_gray` `color_light_gray` `color_cyan` `color_purple` `color_blue` `color_brown` `color_green` `color_red` `color_black` `gold` `diamond` `lapis` `emerald` `podzol` `nether` `terracotta_white` `terracotta_orange` `terracotta_magenta` `terracotta_light_blue` `terracotta_yellow` `terracotta_light_green` `terracotta_pink` `terracotta_gray` `terracotta_light_gray` `terracotta_cyan` `terracotta_purple` `terracotta_blue` `terracotta_brown` `terracotta_green` `terracotta_red` `terracotta_black` `crimson_nylium` `crimson_stem` `crimson_hyphae` `warped_nylium` `warped_stem` `warped_hyphae` `warped_wart_block` `deepslate` `raw_iron` `glow_lichen`

A preview of these colors is in [docs/vanilla-map-colors.html](docs/vanilla-map-colors.html).

## Building from source

Requires JDK 25.

```bash
./gradlew build                          # build/libs/vanilla_map_enhance-<version>.jar
./gradlew build -PenableDebugTools=true  # adds debug tools, jar gets a -debug suffix
```

The build runs the unit tests, including one that compiles `default.json` against the vanilla block registry. A typo in a block id, block property or color name in the default palette fails the build.

### Debug tools (only with `-PenableDebugTools=true`)
- Three books in the Operator Utilities and Tools & Utilities tabs: **Vanilla** (original colors), **Green_Jab** (the original Fixed Minecraft palette, profile [`green_jab.json`](src/debug/resources/vanilla_map_enhance/map_colors/green_jab.json)) and **Master**. Carry them together with the main book to compare the same area.
- Master book: `Ctrl + left click` teleports to the clicked point, `Ctrl + right click` (hold and drag) scans tiles in.
- `/vme_debug rescan [radius]` rescans the tiles around the player.

## Credits and license

- Released under the MIT license, see [LICENSE](LICENSE).
- **Adapted code (MIT):** the map color logic, map book storage, boat map visibility and map book screen are adapted from [Jab's Fixed Minecraft](https://github.com/GreenJAB/fixed-minecraft) by Green_Jab (Joshua Baikie), including parts credited to Nettakrim. Details and the full original license are in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).
- **Design reference (no code copied):** Xaero's World Map (xaero96) was used as a benchmark for northwest 2D shading, the dark map screen backdrop, and biome/ocean color balance.
