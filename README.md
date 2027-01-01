# Enchantment Library Standalone – Fabric Port

Unofficial **Fabric** port for **Minecraft 26.1.2** of
[Enchantment Library Standalone](https://github.com/Sotnah/Enchantment-Library-Standalone) by Sotnah, which is made for
NeoForge. The original is available on
[CurseForge](https://www.curseforge.com/minecraft/mc-mods/enchantment-library-standalone) and
[Modrinth](https://modrinth.com/mod/enchantment-library-standalone). Please report problems with this port here, not to
the original author.

## Differences from the original

- Runs on Fabric and uses Forge Config API Port for its config file.
- Stored points can buy levels up to the enchantment's normal maximum. The original stops at the highest level ever
  deposited (`levelUnlock`).
- Tier 3 drops with a diamond pickaxe instead of netherite, and the pickaxe is configurable for every tier.
- The server sends its settings to players, so the GUI shows the real costs and limits.

---

This mod is a standalone, feature-expanded version of the Enchantment Library block originally from the
[Apothic Enchanting](https://www.curseforge.com/minecraft/mc-mods/apothic-enchanting?raw=true) mod by
[Shadows_of_Fire](https://www.curseforge.com/members/shadows_of_fire/projects).

![Enchantment Library GUI](docs/library_gui.png)

---

# Installation (Fabric 26.1.2)

Requires Java 25, [Fabric Loader](https://fabricmc.net/use/) and these mods, on both the client and the server:

- [Fabric API](https://modrinth.com/mod/fabric-api)
- [Forge Config API Port](https://modrinth.com/mod/forge-config-api-port)

Settings are stored in `config/enchantmentlibrary-common.toml`. In multiplayer the server's settings apply, and they are
sent to players when they join.

---

# Mechanics

The Enchantment Library is your ultimate long-term storage solution for magic. Say goodbye to chests overflowing with
mismatched enchanted books. The Library converts enchantments into raw "points" stored directly within the block,
allowing you to seamlessly reconstruct exactly the book you need, at the exact level you want.

### Adding Enchantments

- **Insertion:** Simply place any Enchanted Book into the input slot. The library will consume the book, break down the
  enchantments into raw mathematical points, and add them to your pool.
- **The Disenchant Mechanic:** Place any enchanted item in the `FILTER` slot and click the **Disenchant Button**. This
  destroys the item but adds its enchantments directly to the library.

### Extracting & Refunding

You can extract stored enchantments onto an output book or refund them back into the library using the following unified
controls:

- `Left-Click`: Extracts exactly **1 level** of the enchantment.
- `Shift + Left-Click`: Extracts the **maximum possible level** of the enchantment based on your available points and
  library Tier.
- `Ctrl + Left-Click`: **Refunds 1 level** of the enchantment from your output book back into the library.
- `Ctrl + Shift + Left-Click`: **Refunds the entire enchantment** from your output book back into the library.
- **Return Button:** Instantly refunds all enchantments present on the output book back into the library's storage.

---

### The Dynamic XP Cost System

Extracting pure magic from the library isn't completely free; it requires player Experience Points.

To maintain late-game balance, the required XP amount scales _quadratically_ based on the enchantment level you are
actively extracting:

> `XpCost = baseMultiplier * (enchlevel * enchlevel)`

- **Level 1** cost: `40 XP Points` (~4 Levels)
- **Level 10** cost: `4,000 XP Points` (~44 Levels)
- **Level 30** cost: `36,000 XP Points` (~106 Levels)

**Refunds:** If you refund a book back into the library using `Ctrl`, the exact XP cost originally required for those
enchantments is refunded directly back to you. No lost XP.

---

### Advanced Tooltips

Hovering over any stored enchantment in the library reveals a detailed tooltip that gives you useful information at a
glance.

![Tooltip](docs/tooltip.png)

**What you can see:**

1. **Max Level:** The highest level you can extract: the enchantment's normal maximum, or the highest level deposited if
   that is greater. The library Tier caps both.
2. **Description:** The explanation of the enchantment (Requires the
   [Enchantment Descriptions](https://www.curseforge.com/minecraft/mc-mods/enchantment-descriptions) mod by
   [DarkhaxDev](https://www.curseforge.com/members/darkhaxdev/projects)).
3. **Stored vs. Max Points:** Your current magical point bank versus the Tier's cap.
4. **Resulting Level:** What level the book will _actually_ have if you follow through with the current click
   interaction.
5. **Point & XP Cost:** The exact transaction costs.

---

## Library Tiers & Capacities

The Enchantment Library operates on a three-tier system. Higher tiers are significantly harder to craft but vastly
expand both your storage capacity and the maximum level of enchantment you are allowed to reconstruct.

![Enchantment Library Tiers](docs/library_tiers.gif)

### Tier 1: Default Max Level V (5)

![Tier 1 Recipe](docs/recipe_tier1.png)

### Tier 2: Default Max Level X (10)

![Tier 2 Recipe](docs/recipe_tier2.png)

### Tier 3: Default Max Level XXX (30)

![Tier 3 Recipe](docs/recipe_tier3.png)

### Required Pickaxe

By default, Tier 1 needs an iron pickaxe, Tiers 2 and 3 need a diamond one. **Breaking a library with a weaker tool
destroys it together with everything stored inside.**

---

## Configuration Options

The Enchantment Library Standalone is quite customizable especially for modpack creators. You can edit these values in
`config/enchantmentlibrary-common.toml`.

| Setting                       | Default                        | What It Does (The Why)                                                                                                                     |
| ----------------------------- | ------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------------ |
| **Require Xp For Extraction** | `true`                         | Toggles the entire Experience Cost mechanic.                                                                                               |
| **Base Xp Multiplier**        | `40`                           | The core multiplier used in the quadratic XP cost formula (`baseMultiplier * level^2`). Lower this to make high-level extractions cheaper. |
| **Enable Disenchant Button**  | `true`                         | Toggles the functionality of the GUI Disenchant feature.                                                                                   |
| **Keep Inventory**            | `true`                         | If true, breaking the block retains all stored enchantment points inside the dropped item's data components.                               |
| **Require Silk Touch**        | `false`                        | Only matters when `Keep Inventory` is `false`. If true, a Silk Touch tool still keeps the stored enchantments.                             |
| **Enchantment Blacklist**     | _(Empty)_                      | A list of enchantments (e.g., `minecraft:mending`) that the library will completely refuse to store.                                       |
| **Tier 1 Max Level**          | `5`                            | The maximum enchantment level you can extract from a Tier 1 Library.                                                                       |
| **Tier 2 Max Level**          | `10`                           | The maximum enchantment level you can extract from a Tier 2 Library.                                                                       |
| **Tier 3 Max Level**          | `30`                           | The maximum enchantment level you can extract from a Tier 3 Library.                                                                       |
| **Tier 1 Max Points**         | `160` (10 max books)           | The maximum point capacity for a single enchantment type in Tier 1.                                                                        |
| **Tier 2 Max Points**         | `5,120` (10 max books)         | The maximum point capacity for a single enchantment type in Tier 2.                                                                        |
| **Tier 3 Max Points**         | `5,368,709,120` (10 max books) | The maximum point capacity for a single enchantment type in Tier 3.                                                                        |

---

### Level Unlock

`levelUnlock` decides which levels stored points can buy. The tier's max level always applies too.

| Value                         | Levels you can extract                                                                   |
| ----------------------------- | ---------------------------------------------------------------------------------------- |
| `HIGHEST_DEPOSITED`           | Up to the highest level ever deposited (original behaviour).                             |
| `ENCHANTMENT_MAX` _(default)_ | Up to the enchantment's normal maximum. Higher only after depositing a book of that level. |
| `TIER_MAX`                    | Anything up to the tier's max level.                                                     |

### Required Pickaxe Settings

Possible values: `WOOD`, `STONE`, `IRON`, `DIAMOND`, `NETHERITE`.

| Setting                | Default   |
| ---------------------- | --------- |
| `tier1RequiredPickaxe` | `IRON`    |
| `tier2RequiredPickaxe` | `DIAMOND` |
| `tier3RequiredPickaxe` | `DIAMOND` |

---

## Frequently Asked Questions (FAQ)

**Q: Is Apothic Enchanting required to run this mod?**  
A: No. You only need Fabric API and Forge Config API Port.

**Q: Can I store modded enchantments?**  
A: Yes! Modded enchantments are fully supported unless blacklisted in the config.

**Q: Does breaking the block destroy all my stored enchantments?**  
A: No, as long as you use a strong enough pickaxe (see [Required Pickaxe](#required-pickaxe)) and `Keep Inventory` is
enabled in the config.

**Q: Will the Disenchant button give me my original item back?**  
A: No. Disenchanting destroys the item in the process.

---

## Modpacks

You are completely free to use this mod in any modpack. Enjoy!
