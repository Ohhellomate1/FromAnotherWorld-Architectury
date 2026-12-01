# Art for The Thing mod

Everything in the mod right now is a **placeholder**: flat-coloured blocks so the code can be built and tested. You make the real art. This folder is your workspace.

## What's here

- `original-from-another-world/` holds the models (`geo/`), animations (`animations/`) and textures (`textures/`) from FakeACat's original From Another World mod. Open any `.geo.json` file in Blockbench to study it, reuse it or remix it.
- The mod's live art files are in `src/main/resources/assets/thething/`. That's where your finished work goes.

## Working in Blockbench

1. Install the **AzureLib Animator** (or GeckoLib Animator) plugin in Blockbench, from File > Plugins. The mod plays models in that format.
2. Make a new "AzureLib Animated Model" (or open an existing `.geo.json`).
3. Export to these paths, keeping the same file names so the mod picks them up with no code changes:

| What | Where it goes |
|---|---|
| Model | `src/main/resources/assets/thething/geo/entity/<name>.geo.json` |
| Texture | `src/main/resources/assets/thething/textures/entity/<name>.png` |
| Animations | `src/main/resources/assets/thething/animations/entity/<name>.animation.json` |

Keep your `.bbmodel` project files in `art/blockbench/` so they stay with the mod.

## Rules the code relies on

These are the only things the code cares about. Everything else (shape, size, style, number of cubes) is up to you.

### Thing (`thing`)

- Bones named `root`, `body`, `head`, `right_arm`, `left_arm`, `right_leg`, `left_leg`. Extra bones are fine.
- Animations named `idle` and `walk`.

The Thing model above is now only used for Things that never had a host (from the spawn egg). A Thing that bursts out of a creature keeps that creature's own model and grows parts out of it (see below).

### Burst-out growths

When a Thing reveals itself it stays looking like the creature it was (a cow stays a cow) and parts tear out of the body. Each kind of part is one small Blockbench model plus one texture:

| Part | Model | Texture | What it does in a fight |
|---|---|---|---|
| Tendril | `geo/growth/tendril.geo.json` | `textures/entity/growth/tendril.png` | Lashes and drags people in from a few blocks away |
| Maw | `geo/growth/maw.geo.json` | `textures/entity/growth/maw.png` | The body splits into a toothed mouth: harder bites that heal it |
| Leg | `geo/growth/leg.geo.json` | `textures/entity/growth/leg.png` | Faster; with two or more it climbs walls |
| Claw | `geo/growth/claw.geo.json` | `textures/entity/growth/claw.png` | Heavier hits with knockback |
| Blister | `geo/growth/blister.geo.json` | `textures/entity/growth/blister.png` | Hardened lumps that act as armour |

(Paths are inside `src/main/resources/assets/thething/`.)

How to make one in Blockbench:

- Use the **Bedrock Entity** or **AzureLib/GeckoLib** model format with **box UV**. Export as `.geo.json` over the file above.
- The point `0, 0, 0` is where the part joins the body. Build it **growing upwards (+Y)**: the game turns it to point out of the body.
- 16 pixels is one block on a cow-sized creature. Parts are scaled up or down to fit bigger and smaller hosts.
- No animation files are needed. The game moves the part by the **names of its bones**:

| Bone name starts with | Moves like |
|---|---|
| `seg` (`seg1`, `seg2`, ...) | A tentacle chain, writhing. `seg1` is nearest the body; each next one is a child of the last |
| `jaw_upper`, `jaw_lower` | Jaws that open and close (wider when attacking) |
| `jaw_left`, `jaw_right` | Jaws that open sideways |
| `flap` | Petals that peel open (the maw uses four, each inside a `petal` bone turned 90 degrees) |
| `leg_upper`, `leg_lower` | Steps in time with walking |
| `arm` | Sways, and strikes when attacking |
| `talon` | Clenches |
| `lump` | Pulses |

Anything else (like `root` or `knee`) just follows its parent. You can reload models in game with F3 + T.


### Items

Placeholder 16x16 textures live in `src/main/resources/assets/thething/textures/item/`. Replace them with the same file names, or point the matching file in `models/item/` at your own Blockbench item model.

| Item | Texture file | Notes |
|---|---|---|
| Brass Blowtorch (flamethrower) | `blowtorch.png` | Antique brass blowtorch. Uses the handheld pose. |
| Cattle Prod | `cattle_prod.png` | |
| Thing Scanner (debug) | `thing_scanner.png` | Testing only. |
| Thing Tool (debug) | `thing_tool.png` | Testing only. |

### Player copy

The copy of an assimilated player uses the vanilla player model and that player's own skin, so it needs no art.
