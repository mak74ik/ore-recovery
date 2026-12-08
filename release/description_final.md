![Ore Recovery: X-Ray view of ore](https://media.forgecdn.net/attachments/2357/467/screenshot_1_xray_ores-png.png)

## Your world never runs dry

On a long-running server the land around spawn gets stripped of every last ore within weeks. **Ore Recovery** lets mined-out chunks slowly heal: every night a little ore grows back, hidden deep inside solid rock, until the chunk is back to what it originally had.

No new blocks, no items, no machines. It just quietly works on the server.

![Ore growing back night by night](https://media.forgecdn.net/attachments/2357/455/recovery-gif.gif)

## How it works

- 🗺️ **Every chunk remembers its ore.** The first time the mod sees a chunk, it counts the ore in it. That count is the chunk's **100%**.
- 🌙 **Every midnight** a chunk that was mined gets back about **1%** of its original ore as small veins. Ore never comes back above 100%.
- 🌕 **Ore that is completely gone** is left alone if a neighbouring chunk still has it, so go and explore. If no chunk nearby has it anymore, it returns on **every full moon**.
- 🪨 **Ore appears only inside solid rock.** Every new ore block has rock on all six sides: no air, no water, no lava. Nobody ever sees ore pop into existence, so you can't build an ore farm on it.
- ⛏️ **Every ore is supported**, modded ores included. Anything in the `c:ores` tag is restored, in the Overworld, the Nether and modded dimensions.
- 🧠 **Ore stays where it naturally belongs.** The mod learns where each ore lives (which rock, which heights) from your own world generation. Deepslate ores come back in deepslate, Nether quartz in netherrack, modded ores in their own stone, with no config lists to maintain.
- 💤 **Easy on the server.** Unloaded chunks are never touched. When a chunk loads again, it catches up on the nights it missed (up to 16 by default).

![X-Ray view of a chunk: untouched, mined out, 40 nights later](https://media.forgecdn.net/attachments/2357/468/screenshot_2_before_after-png.png)

## Server-side only

Install it on the server. Players **don't need** the mod and can join with a vanilla client. It works in single-player too.

## Commands (operators, permission level 2)

`/orerecovery` or the short form `/ore`:

| Command | What it does |
|---|---|
| `/ore info` | ore in your chunk now vs. originally, per ore type |
| `/ore night [count] [radius]` | run the midnight rule now (great for testing) |
| `/ore fullmoon [radius]` | run the full-moon rule now |
| `/ore strip [type\|all] [percent]` | remove ore from your chunk, as if it was mined (testing) |
| `/ore rebaseline` | make the chunk's current ore its new 100% |
| `/ore last` | where ore grew recently (click to teleport; use spectator mode) |
| `/ore profiles` | what the mod learned: ore → rock and heights |
| `/ore stats` | tracked chunks and calendar |
| `/ore reload` | reload the config |

Example of `/ore info`:

```
Chunk 6, 6 — ore now / original: 125 / 198 (63%)
  coal: 50 / 69 (72%)
  copper: 11 / 15 (73%)
  diamond: 11 / 17 (65%)
  gold: 20 / 23 (87%)
  iron: 8 / 34 (24%)
  lapis: 6 / 10 (60%)
  redstone: 19 / 30 (63%)
```

## Config: `config/ore_recovery.json`

| Key | Default | Meaning |
|---|---|---|
| `nightlyPercent` | `1.0` | % of the chunk's original ore restored each midnight |
| `fullMoonPercent` | `1.0` | % restored on a full moon for ore that is gone from the area |
| `minVeinSize` / `maxVeinSize` | `2` / `8` | size of a restored vein |
| `neighbourRadius` | `1` | how far (in chunks) to look for a gone ore |
| `maxCatchUpNights` | `16` | most nights an unloaded chunk catches up at once |
| `excluded` | `[]` | block ids or ore types never restored, e.g. `"diamond"`, `"minecraft:ancient_debris"` |
| `disabledDimensions` | `[]` | dimensions where the mod does nothing, e.g. `"minecraft:the_end"` |

## Good to know

- Chunks that were already mined **before** you installed the mod take their current state as 100%. Ore dug out earlier does not come back.
- Ore can grow inside thick walls of natural stone (3+ blocks thick). Player-made blocks such as cobblestone, bricks and planks are never replaced.

## FAQ

**Does it need Create or any library?** No. It's a standalone mod.

**Forge / Fabric / other versions?** NeoForge 1.21.1 for now. The core is written so it can be ported, and other loaders and versions are planned.

**Can I use it in my modpack?** Yes, go ahead.

---

*Screenshots use the "Spectator X-Ray" resource pack, so you can see the ore through the rock.*
