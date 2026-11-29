# Crystal Multiplier

**Grow crystals instead of crafting them.** Put a single crystal into the seed slot and the machine keeps duplicating it — the seed is *never* consumed, no items or fluids are used, only Forge Energy (FE).

- Minecraft **1.20.1**, Forge **47.x**
- Requires: **Mekanism 10.4+**, **Applied Energistics 2 (AE2) 15+**
- Optional: AppliedFlux, ExtendedAE Plus (their crystals are auto-enabled), JEI (a "Crystal Multiplication" recipe category is included)

---

## What it does

An AE2-flavoured multiplication machine for crystal production lines. Instead of burning materials, it runs purely on FE and keeps your seed crystal intact forever.

- **No material cost** — the crystal in the seed slot is only used as a recipe key and is never consumed.
- **FE only** — no water, no gas, no other fluids. Works fine on Mekanism cables and energy cubes.
- **A real Mekanism machine** — built on `BlockTile` / `TileEntityMekanism` and opening Mekanism's own GUI, including the
  upgrade window, side configuration, energy tab and redstone tab. Upgrade cards go through the official `Upgrade` API.
- **Four machine tiers** — higher tiers are faster, hold more energy and have more slots.
- **One crystal type per machine at a time** — vanilla-like behaviour, no hidden limits.
- **Direct output into AE2** — put any AE2 cable (or an ME interface) against the machine and the produced crystals are
  inserted straight into that ME network every tick, no interface needed. This mirrors the "products return to the network"
  behaviour of Productive Bees Genesis; whatever the network refuses is left to Mekanism's ejector.

---

## Machine tiers

| Tier | Speed | Energy buffer | Max input | Output slots | Upgrade cards | Seed stack limit | Output stack limit |
| --- | --- | --- | --- | --- | --- | --- | --- |
| Basic | 1x | 200,000 FE | 20,000 FE/t | 3 | 8 speed + 8 energy | 64 | 64 |
| Advanced | 2x | 800,000 FE | 80,000 FE/t | 6 | 8 speed + 8 energy | 128 | 128 |
| Elite | 4x | 3,200,000 FE | 320,000 FE/t | 9 | 8 speed + 8 energy | 256 | 256 |
| Ultimate | 8x | 12,800,000 FE | 1,280,000 FE/t | 12 | 8 speed + 8 energy | 512 | 512 |

Tiers change speed, energy handling, output slot counts and stack limits; the upgrade window comes from Mekanism itself, so every tier accepts 8 speed and 8 energy cards. Every tier still multiplies only one crystal type at a time.
All four blocks register `AttributeTier` and `AttributeUpgradeable`, so Mekanism's own **Tier Installer** items (Basic / Advanced / Elite / Ultimate) upgrade them in place. The upgrade keeps energy, seed and output contents, installed upgrade cards and redstone settings, and expands the output slots to the new tier.
Since 1.6.0 a small `ItemStack` / `FriendlyByteBuf` mixin stores the real count in NBT and writes it as a VarInt on the network,
so a single stack can hold 128 / 256 / 512 items directly. Seed and output slots use real large stacks; only values above 4096 fall back to the overflow counter.
Because the item-count network encoding changed, **both client and server must run 1.6.0+**; old and new versions cannot connect to each other.

---

## Parallelism: the seed stack size IS your throughput

1. Put one crystal type in the seed slot. Every 16 crystals (configurable) form one parallel lane; the count is divided down (`20` = one lane plus 4 leftovers) and the machine keeps running.
2. **Base parallel lanes = seed count / 16** — 16 crystals = 1 lane, 32 = 2 lanes, 64 = 4 lanes; speed cards multiply this number and `maxParallel` caps it.
3. Output *and* energy draw scale with the lane count, so the **FE cost per crystal stays the same** — more seeds (or more speed cards) simply means more production lines.
4. Seeds are **never consumed**. The machine only stalls when the output slots are full.
5. Seed slot capacity comes **only** from the tier (64 / 128 / 256 / 512) — upgrade cards never enlarge it (global ceiling `seedSlotCapCeiling`, 1024 by default).
6. Seed and output stacks may exceed 127, so a fully loaded Ultimate machine holds 512 seeds = **32 parallel lanes**, and 8 speed cards can push that up to the `maxParallel` cap of 64 lanes.
7. Large stacks are stored directly by the mixin: shift-click whole stacks, hoppers or pipes can fill a slot completely; extraction follows the item's own stack limit.

---

## Upgrade cards

The upgrade window is Mekanism's own (not a hand-drawn slot). This machine only supports two card types, up to **8 of each**.
Both use Mekanism's curve (`maxUpgradeMultiplier`, default 10, so `fraction = installed / 8` and effect = multiplier ^ fraction),
but on this machine neither of them changes the speed:

| Card | Effect |
| --- | --- |
| `mekanism:upgrade_speed` | **Adds parallel lanes.** `lanes = clamp(floor(seeds / crystalsPerParallel) x multiplier ^ (cards / 8), 0, maxParallel)` — one card is about x1.33 lanes, four are x3.16 and eight give x10. The **batch time is never shortened**. |
| `mekanism:upgrade_energy` | **Cheaper processing only.** Draw per tick x multiplier ^ (-cards / 8), so 8 cards = 1/10; the **energy buffer is never touched** (the buffer is tier-only). |
| Both cards | **No seed slot capacity is added any more** — seed capacity is tier-only (64 / 128 / 256 / 512). |
| Others (muffling, gas, filter, anchor) | **Refused** by the upgrade window. |

- Batch time = recipe ticks / (tier speed multiplier x `baseSpeedMultiplier`) — tier and global config only, cards are irrelevant.
- FE per tick = recipe FE/t x lanes x tier speed multiplier x `baseSpeedMultiplier` x `baseEnergyMultiplier` x multiplier ^ (-energy cards / 8).

In short: speed cards buy you **more lanes** (more items per batch and a proportionally higher draw, at exactly the same batch time),
energy cards make the job **cheaper**, and neither of them makes the machine faster or the seed slot bigger.
The larger draw of heavily parallel machines is handled by proportional throttling: when one tick costs more than the internal
buffer holds, the machine simply runs proportionally slower instead of stalling.

---

## Crafting

The recipes use exactly the same layout as Mekanism's own machines (compare `mekanism:enrichment_chamber`):
pattern `ACA / IXI / ACA`, where A = a Mekanism alloy tag, C = a Forge circuit tag, I = an ingot tag and
X = a steel casing or the previous tier machine.

| Tier | A (alloy) | C (circuit) | I (ingot) | X (core) |
| --- | --- | --- | --- | --- |
| Basic | `#mekanism:alloys/basic` (redstone) | `#forge:circuits/basic` | `#forge:ingots/iron` | `mekanism:steel_casing` |
| Advanced | `#mekanism:alloys/infused` | `#forge:circuits/advanced` | `#forge:ingots/osmium` | Basic machine |
| Elite | `#mekanism:alloys/reinforced` | `#forge:circuits/elite` | `#forge:ingots/refined_obsidian` | Advanced machine |
| Ultimate | `#mekanism:alloys/atomic` | `#forge:circuits/ultimate` | `#forge:ingots/refined_obsidian` | Elite machine |

Everything is tag based, so KubeJS or other addons that register their own alloys/circuits under the same tags work too;
both tag families are shipped by Mekanism itself, so no extra dependency is pulled in.

---

## Multiplication recipes (datapack friendly)

Recipes live in `data/crystal_multiplier/recipes/crystal_multiplication/` with type `crystal_multiplier:crystal_multiplication`:

```json
{
  "type": "crystal_multiplier:crystal_multiplication",
  "seed": { "item": "ae2:certus_quartz_crystal" },
  "result": { "item": "ae2:certus_quartz_crystal", "count": 2 },
  "energy_per_tick": 200,
  "ticks": 200,
  "crystals_per_parallel": 16
}
```

- `seed` is only matched, never consumed.
- One operation yields `result.count x lanes` items, repeating until the output slots are full.
- `crystals_per_parallel` is optional and falls back to the global config value.

### Bundled recipes

| Crystal | Mod | Baseline (count 2) |
| --- | --- | --- |
| Certus Quartz Crystal | AE2 | 200 FE/t, 200 ticks |
| Charged Certus Quartz Crystal | AE2 | 240 FE/t, 220 ticks |
| Fluix Crystal | AE2 | 280 FE/t, 240 ticks |
| Redstone Crystal | AppliedFlux (if installed) | 320 FE/t, 280 ticks |
| Lattra Crystal | ExtendedAE Plus (if installed) | 340 FE/t, 300 ticks |

Note: ExtendedAE for 1.20.1 (modid `expatternprovider`) does not ship `entro_crystal`, so the original Entro Crystal recipe does not exist in this version. Add your own JSON recipe if you want it.

---

## Configuration (`config/crystal_multiplier-common.toml`)

| Key | Default | Meaning |
| --- | --- | --- |
| `crystalsPerParallel` | 16 | Crystals required per parallel lane |
| `seedSlotCapCeiling` | 1024 | Ceiling for seed slot capacity (was `maxSeedCapacity` in 1.1.0) |
| `maxParallel` | 64 | Parallel lane cap per machine |
| `baseSpeedMultiplier` | 4.0 | Global base speed multiplier (raises FE/t, total cost stays the same) |
| `baseEnergyMultiplier` | 0.5 | Global base energy multiplier (0.5 = half cost) |
| `maxUpgradeMultiplier` | 10 | Same option as Mekanism's `general.maxUpgradeMultiplier`: effect = value ^ (installed / possible) |
| `upgradeCardsPerStep` | 8 | Cards per multiplier step; 8 matches the vanilla per-type cap, addons that raise the cap keep stacking beyond it |
| `ejectEveryTick` | **true** | This machine only: push the finished products out of the output slots every tick instead of Mekanism's 10 tick interval (crafting speed untouched) |
| `globalEjectEveryTick` | **false** | The same per tick item ejection for every Mekanism machine (own machines, factories, addons); crafting speed untouched |
| （none） | - | AE output is a **per-machine** switch now: the `AE` button in the machine's side configuration window; products go straight into the ME network instead of the output slots |

Every key carries translation keys (`crystal_multiplier.configuration.machine.<key>` plus a matching `.tooltip`, section title
`crystal_multiplier.configuration.machine`), so config screen mods such as **Configured** and **Forge Config Screens** show localised
names and descriptions, and all values are re-read at runtime so a change applies immediately.

---

## Example numbers (Basic tier, 64 Certus seeds = 4 lanes)

| Upgrades | Lanes | Items per batch | Batch time | Draw | FE per crystal |
| --- | --- | --- | --- | --- | --- |
| none | 4 | 8 | 2.5 s (50 ticks) | 1,600 FE/t | 10,000 |
| 1x speed | 5 | 10 | 2.5 s (50 ticks) | 2,000 FE/t | 10,000 |
| 4x speed | 13 | 26 | 2.5 s (50 ticks) | 5,200 FE/t | 10,000 |
| 8x speed (max) | 40 | 80 | 2.5 s (50 ticks) | 16,000 FE/t | 10,000 |
| 2x energy | 4 | 8 | 2.5 s (50 ticks) | 900 FE/t | 5,625 |
| 8x energy (max) | 4 | 8 | 2.5 s (50 ticks) | 160 FE/t | 1,000 |
| 8 speed + 8 energy | 40 | 80 | 2.5 s (50 ticks) | 1,600 FE/t | 1,000 |

Speed cards add lanes instead of shortening the batch: items per batch and the draw per tick rise together while the batch time stays put.

Ultimate tier with the same 64 seeds: 4 lanes, 8 items every 0.3 s (6 ticks) at 12,800 FE/t, 9,600 FE per crystal;
adding 8 speed cards gives 40 lanes (80 items per 6 ticks at 128,000 FE/t).

Ultimate tier fully loaded with 512 seeds = 32 lanes: 64 items every 0.3 s at 102,400 FE/t. Adding 8 speed cards asks for
320 lanes, which `maxParallel` clamps to 64 — 128 items per 6 ticks at 204,800 FE/t.

---

## GUI

The screen is **Mekanism's own machine GUI** (`GuiConfigurableTile`): frame, slots, title, upgrade window, side configuration,
energy tab and redstone tab all come from Mekanism. This mod only adds the vertical energy bar, the progress arrow and the
real-amount overlay on slots.

- **Upgrade window**: click the upgrade card icon in the top right; 8 speed and 8 energy cards, just drag them in.
- **Side configuration**: click the side config icon; items offer output only, energy offers input only, and output slots eject by default.
- **Energy tab** shows stored / capacity / draw per tick. **Redstone tab** offers ignore / high / low / pulse.
- Layout: GUI 176x166, seed slot (26,40), progress arrow (52,45) 32x8, output slots in 4 columns x 3 rows (x = 88/106/124/142, y = 20/38/56),
  energy bar (164,15), player inventory (8,84), hotbar (8,142).
- Slots holding more than 127 items still show their real count; hover shows "Seed: stored / capacity" or "Stored: stored / capacity".
- **Shift click** moves a whole seed stack and empties an output slot completely in one go.

### JEI

With JEI installed a "Crystal Multiplication" category lists every recipe: seed on the left (marked as not consumed, with how many crystals make one lane),
the output on the right, and the energy per tick plus the batch time in the middle. All four tiers are catalysts for the category, and clicking the
progress arrow inside the machine (52,45,32,8) opens the matching recipe.

---

## Changelog

- **1.17.0** — Processing machine recipes now cover the AE2 board-printing chain: certus quartz → printed calculation board, certus quartz dust → printed silicon, diamond → printed engineering board and gold ingot → printed logic board, all without a press template. Addon compatibility is data driven: only inscriber recipes with a middle ingredient and a top press (no bottom ingredient) are mirrored, so processor assembly recipes are never incorrectly reduced to one input. Hand-written processing recipes take priority.
- **1.10.4** — Fixed **side textures not showing up**: since 1.10.0 the picked textures were stored as textures/...png file paths, but the block atlas only knows sprite names (modid:block/x), so every face silently fell back to the machine texture. They are stored as sprite names again (PICK_VERSION=3 makes an old config re-pick), and faces without a cullface are now re-textured too (they arrive from the direction=null bucket and were skipped before). The picks are logged. The generated recipe blacklist is **OR matched**: a hit on any single rule - namespace, missing mod, placeable block, tool/weapon/armour (class check plus vanilla, c:tools and forge:tools tags) or a seed-like id - excludes the item; the new autoRecipeBlacklist config adds manual entries, and mirrored external recipes go through the same filter.
- **1.10.3** — Localisation polish. The Chinese language file is pure Chinese now (block and item group names lost their English parenthetical), the stale powder-skip note and the AE hint were rewritten, the output slot tooltip now explains the AE switch in the side configuration, and two old placeholder bugs are fixed (the 1.20.1 parallel hint left its second placeholder empty, the 1.21.1 one passed no value at all). New tools/test_lang.py checks key parity, that both trees ship identical files, that no value is untranslated and that every value contains Chinese; it runs in CI.
- **1.10.2** — Powder recipes are now kept by default (compatSkipKeywords defaults to an empty list, so the AE2 Lightning Tech dust recipes are mirrored too and the machine can multiply crystal dust; put dust in the option to skip them again). The mirroring log line now lists every mirrored item id, which makes it easy for pack authors to check. The five face assignment moved into a Minecraft free helper (SideFaceAssignment) with two test scripts: tools/test_faces.py compiles the shipped file with javac and checks the invariants, tools/test_recipes.py boots a real dedicated server with labelled should/should-not recipes and asserts the log line.
- **1.10.1** — Recipes are **dynamically compatible** now: no mod name or number is hard coded any more. The new compatRecipeTypes option (default ae2lt:crystal_catalyzer) lists recipe types that are mirrored one by one from **any** mod or data pack: the recipe output item and count become the seed and the batch size, energyPerCycle the FE cost and the recipe own time (or compatTicksPerCycle, default 20) the duration; compatSkipKeywords (default dust) filters out dust style recipes. AE2 Lightning Tech, its forks and any pack that ships recipes in the same shape therefore work without a code change, and when the source mod is absent those recipes simply do not exist. Verified on a real dedicated server: a data pack recipe typed fakemod:crystal_catalyzer was mirrored, the one under dust/ was skipped.
- **1.10.0** — **AE output is a per-machine switch now**: open the machine's side configuration window and click the `AE` button at the top right (below Mekanism's auto-eject button). With it on and a cable against the machine, a finished batch goes **straight into the ME network instead of the output slots**; only what the network refuses lands in the slots. The global `aeOutput` config option is gone. Random side textures are now taken from **real crystal block models**: every `models/block` model whose name mentions crystal / quartz / gem / shard / budding contributes the textures it references, five faces stay distinct (repeats only when fewer than five exist), and an old saved choice is re-picked once. Recipes are **no longer AE only**: any plain item with "crystal" in its id gets a recipe, and when **AE2 Lightning Tech (`ae2lt`)** is installed its crystal catalyser recipes are read directly (dust mode skipped) and mirrored as 1 second per batch with `energyPerCycle / 20` FE per tick.
- **1.9.0** — New **AE2 network output**: an adjacent AE2 cable / interface receives the products directly (config `aeOutput`, on by default), the "products return to the network" feature borrowed from Productive Bees Genesis. Fixed the **animated front texture** — the 1.8.x 7 frames were all identical, so the machine looked frozen; it is now a real breathing + diagonal-flow loop, tinted per tier (blue / green / purple / red). Removed the **particles** on product ejection (the rate limited chime stays). Random side textures now fall back to the machine texture when the picked texture is not stitched into the block atlas, so no more black/magenta faces.
- **1.7.3** — Author updated to 芙宁娜重度依赖 / b站：furina重度依赖-1013 (mods.toml authors, LICENSE and README copyright). No functional change.
- **1.7.2** — New `upgradeCardsPerStep` option (default 8) drives the parallel and energy-savings multiplier, so addons that raise the per-machine card cap keep scaling instead of stopping after one step. Parallel multiplier cap raised from 4,096 to 1,048,576; `tools/api_push.py` falls back to the GitHub API when git push cannot reach github.com.
- **1.7.1** — Upgrade semantics changed: speed cards now add parallel lanes and energy cards only cut the draw; neither card enlarges the seed slot any more, and the `seedCapacityPerUpgrade` config key was removed.
- **1.7.0** — New machine front art that leaves the original art alone and only stamps 1-4 tier pips; two new "eject every tick" switches: `ejectEveryTick` (this machine, **on** by default) and `globalEjectEveryTick` (**off** by default, applied to every Mekanism machine through `EjectorMixin`, which zeroes Mekanism's private 10 tick `tickDelay`); crafting speed is untouched and the ejector now runs after the products are made so items can leave in the same tick; seed counts are divided down instead of requiring an exact multiple; addon crystal recipes (lattra, redstone) are generated at reload time.
- **1.6.1** — Fixed mixin injection: the `@Redirect` handlers now take the target `FriendlyByteBuf` as their first parameter, and the `ItemStack.of` `RETURN` injection is now `cancellable`, which fixes `Failed to load data for block entity` when large stacks are loaded from disk. The vanilla `Count` byte is written clamped to 64 while the real count lives in an extra int tag. Verified on a real Forge server: both mixins apply, output faces configured as item output can be extracted by pipes/hoppers, and a 200 item stack survives save -> restart -> load.
- **1.6.0** — Added `ItemStack` / `FriendlyByteBuf` mixins so NBT and network packets keep counts above 127; seed and output slots now use real large stacks.
  Side configuration exposes item output and energy input only and item auto-ejection is enabled. Fixed the GUI title showing the raw `container.*` key / being drawn twice, and restored the player inventory label.
  Compatible with Mekanism's own Tier Installer items, which upgrade a machine in place while keeping its contents. Block textures keep the 1.0.0 grey-steel base with visible per-tier recolouring and tier pips.
- **1.5.0** — The machine is a real Mekanism machine now: blocks use `BlockTile` + `BlockTileBuilder`, the block entity extends
  `TileEntityMekanism`, and the screen is Mekanism's `GuiConfigurableTile` with its upgrade window, side configuration, energy tab
  and redstone tab; only speed and energy cards are accepted. The hand-drawn GUI textures were removed and block textures reverted
  to the 1.0.0 Mek grey-steel look (only minor per-tier recolouring). GUI slot and player inventory positions fixed; shift clicking an
  output slot now empties the whole slot including hidden overflow.
- **1.4.0** — Upgrades and crafting follow Mekanisms official conventions now. The upgrade maths is Mekanism's own
  (batch time x multiplier ^ (-fraction_speed), FE per tick x multiplier ^ (2 * fraction_speed - fraction_energy),
  fraction = installed / `Upgrade#getMax()`), with Mekanism's `maxUpgradeMultiplier` (default 10) as the base; the old
  `speedUpgradeSpeedPerCard` and `energyUpgradeEfficiencyFactor` keys are replaced by `maxUpgradeMultiplier`.
  Machine recipes were rewritten to Mekanism's machine layout (alloy tag + circuit tag + ingot tag + steel casing /
  previous tier machine).
- **1.3.0** — Upgrade cards now go through Mekanisms official API (`mekanism.api.Upgrade` / `IUpgradeItem`, per-kind limit `Upgrade#getMax()` = 8) and stack inside one slot;
  added proportional throttling so an overclocked machine never stalls dead when one tick costs more FE than the buffer holds; fixed GUI slot coordinates and shift click
  (output slots empty in one go, seed stacks move entirely instead of stopping at 127); every config key got a section title and translation keys so Configured and
  Forge Config Screens show localised names and descriptions.
- **1.2.0** — Seed and output stack limits changed to **64 / 128 / 256 / 512** per tier (visible stack + hidden overflow counter to get around the 1.20.1 signed-byte limit);
  JEI recipe category added; textures and GUI regenerated from Mekanism-sampled colours; `maxSeedCapacity` renamed to `seedSlotCapCeiling` (default 1024);
  all config keys now have translatable names and descriptions so in-game config editors can display them.
- **1.1.0** — Mekanism-style GUI and textures; speed and energy cards follow Mekanism semantics (faster / cheaper, both configurable and multiplicative); energy buffers reduced to 1/10;
  seed and output stack limits raised per tier (64 / 80 / 96 / 112) with the seed capacity now tier-driven.
- **1.0.2** — Fixed client-side numbers (energy, capacity, draw, items per batch), overlapping slots on Elite/Ultimate, overlapping title, status text over the energy bar, and items being lost when the machine is broken.
- **1.0.1** — Fixed the machine GUI not opening on right click; each tier got its own texture.

---

## FAQ

- **Nothing happens?** Check three things: the seed stack holds at least 16 (one lane), the output slots are not full, and the machine has power.
- **Can I multiply several crystal types at once?** No — one stack, one crystal type. Stack more of it to add lanes.
- **Will addons that change output speed conflict?** No. Speed and yield are computed entirely inside this mod and never read modified values from other mods.
- **Automatable?** Yes. Output slots can be extracted with hoppers or pipes; the seed slot accepts input and never loses its contents.
- **How do upgrade cards stack?** With Mekanism's own curve: effect = `maxUpgradeMultiplier` ^ (installed / 8). With the default 10, 8 speed cards give 10x the parallel lanes (batch time unchanged, draw per tick scales with the lanes) and 8 energy cards give 1/10 the draw.
- **Why can a slot hold more than 127 items?** The bundled `ItemStack` / `FriendlyByteBuf` mixins store the real count in NBT and send it as a VarInt, so large stacks survive saves and container sync. The slot corner and tooltip show the real total.

---

## License

MIT. Source, issues and changelog: https://github.com/furina1013-love/crystal_multiplier
