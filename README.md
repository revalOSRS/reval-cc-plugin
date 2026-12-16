# Reval Clan Plugin

A comprehensive RuneLite plugin for the Reval clan in Old School RuneScape. Features a full-featured sidepanel UI for clan members, tracks player progress, sends real-time event notifications, and provides detailed data collection for Combat Achievements, Collection Log, Achievement Diaries, and more.

## Features

### In-game clan browser

Type `::reval` or `::reval help` to open the command guide. Commands open a resizable native window;
the game remains usable while it is open. Categories and statistics have searchable autocomplete.

| Command | View |
| --- | --- |
| `::reval clog forestry` | Your synced collection log, using your logged-in account |
| `::reval clog forestry Valgusruum` | Another clan account’s collection log |
| `::reval clog clues Phosani55555` | All clue pages, including rare and shared rewards |
| `::reval luck vorkath` | Lowest saved greenlog completion counters first |
| `::reval deserved vorkath` | Highest saved greenlog completion counters first |
| `::reval dryboard vorkath` | Kills since the last recorded unique, including duplicates |
| `::reval leaderboard xp` | Full clan standings for a statistic |
| `::reval leaderboard clues hard` | A specific clue tier; omit the tier for all seven tabs |
| `::reval leaderboard bosses toa` | A specific boss or raid; omit the boss for all bosses |

Leaderboard statistics: `clog`, `pets`, `points`, `greenlogs`, `monthly-clog`, `monthly-points`,
`clues`, `combat`, `bosses`, and `xp`. Boss aliases include `cox`, `tob`, `toa`, and `bandos`.
Player names containing spaces can be quoted, or supplied with `--player "Love Yourz"`.

Standings include every available account and retain their original ranks when searched. Global
statistics and Dryboard have separate Mains, Ironman + GIM + UIM, and Hardcore Ironman columns.
Luck and Deserved use one account per linked member. Categories with no counter tie completed logs
at #1; otherwise completed logs without a comparable counter remain visible without a numeric rank.
When fewer than ten members have completed a category, the remaining places show the closest
unfinished logs. Double-click a category-board row to open that account’s collection log.

Collection logs use RuneLite’s cached item sprites, adaptive cell sizes, hover names, and obtained /
missing filters. Completion counters remain frozen at their saved greenlog value; `~` marks an
estimated value. Dryboard uses recorded drop history and omits accounts without comparable current
and last-drop counters. These views read clan data and do not trigger a sync or modify points.

For local development, start the backend’s read-only `scripts/dev-clan-browser.ts` server with a
read-only database URL, then run:

```sh
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew runBrowserClient \
  -PrevalBrowserApi=http://127.0.0.1:4786/plugin \
  '-PrevalBrowserCommand=clog forestry Valgusruum'
```

`runBrowserClient` starts the real RuneLite client with Reval loaded and invokes the same command
event as in-game chat. `runBrowserPreview` opens just the native window without a game login;
its optional `revalBrowserAtlas` points to a local sprite atlas for visual QA. Without an API
override, the plugin uses the normal Reval backend. The backend clan-browser endpoints must be
deployed before an owner-managed plugin release.

### 🖥️ Sidepanel UI (Planned)
A dedicated panel for Reval clan members with:
- **Profile**: View your clan rank, points progress, milestones, and achievements
- **Ranks & Points**: Browse all clan ranks, requirements, and point sources
- **Competitions**: Track active and upcoming clan competitions with leaderboards
- **Events**: View and register for clan events
- **Clan Tasks**: Weekly and monthly task challenges
- **Clan Diaries**: Custom achievement diaries with tiered rewards
- **Achievements**: Combat achievements and collection log progress
- **Leaderboard**: Clan-wide rankings and statistics

### 📊 Player Data Sync
- **Combat Achievements**: Full tracking of all 625 tasks with completion status, points, and tier progress
- **Collection Log**: Complete item tracking with obtained items, kill counts, and category organization
- **Achievement Diaries**: Progress tracking for all regions and difficulty tiers
- **Quest Completion**: Full quest state tracking with completion counts
- **Player Metadata**: Account type, combat level, total level, and experience tracking

### 🔔 Real-Time Event Notifications
The plugin sends webhook notifications for the following events:

- **Loot Drops**: Valuable loot (configurable min value, whitelisted items, or untradeables) with GE values
- **Pet Drops**: All pet acquisitions with milestone tracking
- **Level Ups**: Skill level achievements
- **Quest Completions**: Quest finished notifications
- **Kill Counts**: Boss kill count milestones
- **Clue Scrolls**: Clue completion with tier and rewards
- **Achievement Diaries**: Diary task completions with precise tracking
- **Combat Achievements**: CA task completions
- **Collection Log**: New collection log item acquisitions
- **Player Deaths**: Death tracking with killer information (NPC/Player)
- **Detailed Kill Tracking**: Damage dealt, weapons used, special attacks
- **Emote Usage**: Emote performance tracking
- **Music Played**: Track when players play specific music tracks
- **System Chat Messages**: Configurable pattern matching for game messages

### 🔐 Clan Validation
All webhooks are protected by clan membership validation. Only members of the "Reval" clan with sufficient rank can send notifications.

## Installation

### RuneLite Plugin Hub
1. Open the RuneLite client
2. Click on the wrench icon (Configuration)
3. Click on the Plugin Hub button (puzzle piece icon)
4. Search for "Reval Clan"
5. Click Install

## Configuration

Configure the plugin in the RuneLite settings panel:

### Main Settings
- **Enable Webhook**: Master toggle for all webhook notifications
- **Save Local JSON**: Save collected data to local JSON files on logout

### Notifications
Which game events are tracked is decided by the Reval backend, not per player, so the plugin stays in sync with what the clan systems expect. The per-player switches are:
- **Show clan notifications**: Reval announcements and notifications in chat
- **Send player deaths to Discord**: post your deaths (and who killed you) to the clan Discord
- **Leagues Events**: Leagues task, relic, area and combat mastery tracking

### Leagues Bingo boards
Active Leagues Bingo events on the Events tab open in the side panel: pick a team from the standings, pick one of its region boards (completion, points and x2 status per board), then browse the tile grid. Clicking a tile shows the task, its requirements, progress and who contributed.

### Profile cards
Choose where the "View Reval Profile" right-click option appears: on players in the world, in chat, or in the clan member list.

### Cosmetics lab (experimental)

Local visual experiments, **off by default**. Restart the dev client after rebuilding. Settings are
split into **Cosmetics lab (experimental)**, **Cosmetics: auras**, **Cosmetics: footstep trails**,
**Cosmetics: capes**, and **Cosmetics: weapons**.

#### Theme presets

Type `::revalfx <theme>` in game chat. Each preset has its own particle silhouette, motion, palette,
aura and trail. Small, flat, two-tone shapes keep the effects close to OSRS's visual style.

| Theme command | Character | Suggested aura / trail |
| --- | --- | --- |
| `::revalfx inferno` | Jagged flames and rising cinders | Embers / scattered embers |
| `::revalfx frost` | Falling ice shards | Crystal crown / cracks |
| `::revalfx storm` | Flickering bolts and weapon lightning | Storm arcs / cracks |
| `::revalfx shadow` | Drifting polygonal smoke | Eclipse / comet wake |
| `::revalfx celestial` | Antique gold stars | Halo / rune stamps |
| `::revalfx miasma` | Sickly green drips | Miasma cloud / puddles |
| `::revalfx blood` | Pulsing crimson slashes | Ancient seal / boot prints |
| `::revalfx ancient` | Floating angular sigils | Rune circle / rune stamps |
| `::revalfx crystal` | Pale, two-tone crystal facets | Crystal crown / stone chips |
| `::revalfx druid` | Tumbling olive leaves | Leaf vortex / branching roots |
| `::revalfx tidal` | Blue-green droplets in waves | Tidal rings / water ripples |
| `::revalfx desert` | Windblown sand grains | Dust devil / boot prints |
| `::revalfx barrows` | Muted spectral skulls | Spirit guardians / paw prints |
| `::revalfx cosmic` | Spiralling astral motes | Twin spiral / comet wake |
| `::revalfx volcanic` | Flying ash and warm-edged chips | Embers / stone chips |

Presets enable weapon/cape effects and player/pet trails. The new cape/weapon style selectors are
independent of the theme; **Classic theme motes** retains the original weapon particles. They select a suggested player aura
and trail, set pet aura to orbit, and switch gear glow, gear tint and native effects off. They
**preserve your radius, speed, trail sliders, cape/weapon styles and controls, custom colours,
attachment modes, weapon offsets and player list**.
Changing only **Theme** in settings preserves the selected aura and trail styles as well.

- `::revalfx list` lists all theme commands.
- `::revalfx aura rune_ring`, `::revalfx aura twin_spiral`, or `::revalfx aura off` changes just the aura.
  `::revalfx aura` lists valid names.
- `::revalfx trail footprints`, `::revalfx trail roots`, or `::revalfx trail off` changes just the trail.
  `::revalfx trail` lists valid names.
- `::revalfx cape ember_hem` or `::revalfx weapon blood_drip` changes just that equipment effect.
  `::revalfx cape` / `::revalfx weapon` lists names; `off` disables the corresponding effect.
- `::revalfx off` disables and clears every lab effect/tint. `::revalfx on` restores your current settings.
- `::revalfx status` reports the theme, aura, radius, trail/cape/weapon styles, target count, weapon ID and follower ID.

#### Auras

Choose **Rising embers, Orbiting wisps, Halo, Rune circle, Twin spiral, Ancient seal, Crystal crown,
Leaf vortex, Tidal rings, Storm arcs, Eclipse, Spirit guardians, Dust devil, Miasma cloud**, or off.
The pet has a separate aura selector. Changes apply on the next frame without resetting footsteps
or restarting unrelated native effects.

Adjust **Aura radius**, **Aura height offset**, **Aura speed**, **Aura opacity**, and **Aura detail**.
Speed zero freezes the aura for inspection. Radius is a distance in local units; 128 units is one
tile. Player radius is explicit, and follower scaling is bounded. **Show attachment guides** marks
the actor's feet, aura extent and weapon emitter.

The first lab build incorrectly treated `getFootprintSize()` as a tile count. RuneLite uses local
units there, so multiplying it by a radius sent the aura far from the player. The corrected render
path has regression coverage using realistic footprints and both CPU and GPU camera projection,
including checks that switching every aura changes the actual rendered output.

#### Footstep trails

Ten distinct styles: **Boot prints, Paw prints, Scattered embers, Rune stamps, Water ripples,
Roots and leaves, Branching cracks, Stone / crystal chips, Comet wake, Alchemical puddles**.
Boot/paw prints alternate left and right and retain their landing direction. Ground marks stay
where they were created; they do not follow the player's later turns. The comet style connects
successive marks into a narrow wake.

| Control | Behaviour |
| --- | --- |
| Trail lifetime | 300–5,000 ms before a mark disappears |
| Step spacing | 12–128 local units between marks; independent of sample rate and walk/run speed |
| Foot separation | 0–80 local units between left and right tracks; also sets comet width |
| Mark size | 50–250% footprint, sigil, ripple or debris size |
| Trail opacity | 10–100%, independent of aura visibility |
| Trail detail | Secondary particles, chips or branches per mark |
| Create trails while | Walking and running, running only, or walking only |
| Custom trail colour | Override the theme palette with your chosen colour |
| Pet trail / Pet trail style | Separate toggle and style; paws by default |

Marks fade after landing, stop spawning when stationary, and are capped at 96 per actor. Teleports,
plane/region/world changes, despawns and disabling cosmetics clear stale marks. The path is sampled
by distance rather than at arbitrary frame intervals. Prints are a configurable cosmetic stride,
not a readout of the animation's individual foot contacts.

#### Cape hems and dissolving wakes

**Cape effects** follows the entire bottom of the animated cape with a continuous bright seam and
stepped glow spilling onto the cloth. Particles release across its full width while idle and moving;
walking/running also leaves a short, fading wake in the scene. Turning in place does not generate
a movement trail. Six behaviours are available:

| Command suffix (`::revalfx cape …`) | Effect |
| --- | --- |
| `ember_hem` | A glowing full-width seam with dense rising cinders and a dissolving movement wake |
| `soul_veil` | A luminous green hem, lifting wisps and a translucent strip formed by successive hems |
| `gilded_stitch` | A glowing gold seam with travelling highlights and rising fragments of light |
| `ash_fall` | A silver-grey seam sheds dense falling grains across its width |
| `frost_fray` | A bright frosted hem with many hanging splinters that break away and fall |
| `fireflies` | Olive-gold lights release across the hem, wander and disperse in the wake |

Default intensity is now 85%, detail 6, with a 650 ms movement wake. The stronger geometry also
applies to saved settings from the earlier build; no reset is needed. Adjust **Cape intensity**,
**Hem glow width**, **Hem detail**, **Hem particle release rate**, **Hem particle lifetime**,
**Hem particle size**, **Hem particle reach**, **Wake lifetime**, **Hem width**, **Hem height
adjustment**, and **Custom cape colour** independently. The default is eight hem releases per
second, with particles living 900 ms. Emission spans the complete bottom edge, including both
ends; distance-based resampling avoids clumps on coarse meshes with repeated vertices.
Disable **Cape movement wake** to retain the glowing hem and its local particle emission. Ember hem uses the theme palette; the other
styles have muted palettes appropriate to their material. Custom colour overrides either.

#### Weapon effects

**Automatic for weapon** chooses blood for the **Arkan blade**, amber orb radiance for
**Tumeken's Shadow** (charged/uncharged and Deadman variants), and an occasional travelling edge
glint for other weapons. Every style can also be selected manually:

| Command suffix (`::revalfx weapon …`) | Effect |
| --- | --- |
| `automatic` | Choose the effect for the equipped weapon |
| `blood_drip` | Beads form along the cutting edge, fall under gravity and leave tiny fading impacts |
| `sun_orb` | A restrained faceted amber pulse and sparse outward rays centred on Shadow's orange sphere |
| `edge_glint` | A wider bright sweep travels along a continuously lit edge, with a glowing tail and cross-shaped flare |
| `ember_edge` | A glowing blade with flickering flame tongues and a denser release of rising cinders |
| `frost_edge` | Small frost splinters grow and fade along the edge |
| `venom_bubbles` | Green beads swell on the weapon and drop toward the ground |
| `soul_tether` | Two luminous strands twist around the blade, carrying bright travelling lights |
| `lightning_coil` | Sustained coiled energy with flickering primary bolts, branching arcs and endpoint sparks |
| `theme_motes` | The original theme glyphs, using the existing manual emitter controls |

The new styles have separate **Weapon intensity**, **Release rate**, **Weapon effect size**,
**Particle lifetime**, **Small ground impacts**, and **Custom weapon colour** controls.
**Blade aura width** independently adjusts the surrounding glow of smouldering edge, soul tether,
lightning coil and travelling glint. Those four styles are stronger even with existing intensity
settings. Blood and venom retain their previous strength, shapes and gravity; the new aura-width
control does not affect them. Smouldering edge releases embers at twice the configured liquid rate. Blood is
red, the sun orb amber, venom green and frost pale blue by default. Other styles use the theme.
Released drops retain their scene position when you move or turn. They are capped at 48 per
actor, cape movement samples at 28, and hem particle bursts at 12 (at most 28 particles per burst);
changing equipment/style, teleporting, or disabling clears them.
The release-rate and lifetime controls apply to blood, venom and detached embers; attached glints,
frost, filaments and pulses use their own animation cycles.

**Follow equipment mesh** is the default attachment mode. A small catalog of worn model IDs lets
the plugin read the equipment mesh through RuneLite's public API and match its triangle topology
inside the posed player model. Hem/blade points then follow the actual animated vertices; Shadow's
sphere has its own attachment. This does not edit the model, require reflection, or ship game assets.
The primary worn meshes are catalogued for 2,303 item IDs. New items, transformed gear, unusual
multi-part weapons, or animations that temporarily replace equipment may not match.

If a mesh cannot be identified, that effect is hidden instead of guessing a body attachment.
**Show attachment guides** reports `mesh attached`, `manual`, or `mesh unavailable; try manual`.
Use **Manual offsets** for unsupported equipment, with cape width/back/height or the existing weapon
side/forward/base-height/length controls. Manual mode follows facing, not the equipment animation.
**Hem width** and **Hem height adjustment** also allow small adjustments to a successful cape match.

The catalog generator is `tools/GenerateWornModelCatalog.java`. It uses RuneLite's separate cache
library against a **copy** of an OSRS cache and emits only item/model IDs. No cache-library runtime
dependency or user's cache path is included in the plugin. Unknown model layouts fail closed.

#### Gear, pets and limitations

- **Gear outline glow** adds a thin full-model outline. **Tint recolourable gear** changes equipment
  with cache recolour slots, retaining light/dark variation. Existing dyes and other plugins'
  overrides take precedence. Items without those slots will not change.
- **Player 3D effect / Pet 3D effect** loops native flames, lightning or stars in a private animation
  slot. Gameplay animations are preserved. These are separate from the custom aura selector.
- **Pet effects** targets the client's actual current follower, including cats, and adds theme
  particles plus the chosen pet aura/trail. Nearby NPCs are never guessed to be pets.
- **Also preview on players** takes comma-separated display names. It includes you and up to seven
  named players within 15 tiles. Pet effects apply to your own follower.
- Custom particles, cape/weapon glows, auras, ground marks and the optional gear outline now test
  against scene geometry before drawing. Foreground walls clip covered pixels; exposed portions
  remain visible, and obstacles behind an effect do not hide it. Released trails use their own
  world positions. This fixes the previous overlay pass drawing effects through solid objects.
- The visibility mask reads public scene models and camera coordinates without replacing GPU/HD
  callbacks or modifying models. It includes terrain, objects and actors, skips invisible faces,
  and accounts for the hide-roofs setting and selective roof groups. It is a software depth mask,
  not the renderer's depth buffer: texture cutouts, translucent surfaces, renderer-specific roof
  behavior and shader-deformed geometry can differ. Effects do not cast dynamic lights. Native
  effects use the game renderer. In-game appearance and frame time still need GPU/117 HD testing.
- Preferences are local only. Other users do not automatically receive your chosen preset; matching
  themes and named-player lists can preview the same appearance on each client.

#### Dev-client test

From `reval-cc-plugin`, rebuild and launch with Java 21:

```sh
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew runClient
```

Restart an already-running dev client to load the changes, then:

For visibility testing, return to a wall or counter like the reported screenshot. Enable a cape,
weapon effect and footstep trail, walk behind it, and rotate/zoom the camera. Covered glow and old
trail marks should disappear, while an exposed weapon tip remains visible. Walk back into view or
open the door and check that effects return immediately. Also check indoors with roofs hidden and
Roof Removal enabled, and compare frame time in a busy area using your usual renderer.

For the new gear pass, start with **Gear outline glow** off and use:

```text
::revalfx on
::revalfx aura off
::revalfx trail off
::revalfx cape ember_hem
::revalfx weapon automatic
```

Equip a cape and Shadow, rotate/zoom, then walk/run/stop and cast. The orange orb above the staff
head should pulse in place; the short cape wake should remain behind your movement. Swap to Arkan:
red droplets should fall from its blade, including during attacks. Try all six cape styles and the
weapon list, adjust intensity/colour/lifetime, and check both body types if available. Enable guides
to distinguish a missing mesh match from a deliberately subtle effect. Turn off guides afterward.
Then unequip/re-equip the items, teleport and disable cosmetics to verify cleanup.

For the existing aura/trail experiments:

1. Equip a weapon, take out a pet, and try `::revalfx druid`, `ancient`, `tidal`, `barrows`, and `volcanic`.
2. Switch **Player aura** through the list, then off. Rotate/zoom the camera and adjust the aura
   radius/height. The aura should remain around your player, and each selection should look different.
3. Try boot prints, roots and ripples. Walk, run, turn corners, stop, and tune lifetime, spacing,
   width, size, opacity and custom colour. Change the pet trail independently.
4. Swap gear, pick up/change pets, teleport and hop. Check that no old trails or tints remain.
5. Run `::revalfx off`, then disable the plugin; all cosmetics should disappear.

`./gradlew test` checks ownership/cleanup, realistic aura placement, live switching, CPU/GPU
projection, stride spacing, landing direction, lifetime and trail bounds. Gear tests cover triangle
matching after vertex welding/deformation, both body-model lookups, sphere attachment, released
particle physics, movement-only wakes, idle cape emissions, switching and cleanup. Additional
checks cover full-hem brightness at the previous intensity/detail settings, even sampling of coarse
hems, and independent blade aura width without changes to liquid effects. Occlusion regressions
render the overlay against synthetic foreground geometry: full/partial cover, objects behind the
effect, obstacle removal, invisible faces, near-plane clipping, rotated CPU/GPU cameras, viewport
offsets, cape/aura/trail visibility, selective roofs and the model outline. Synthetic visual sheets are generated
under `build/reports/cosmetics/{themes,auras,trails,cape-effects,weapon-effects}.png`; they are not game
screenshots. Local cache probes also checked both body variants of Shadow, Arkan, red/fire/infernal
and imbued Saradomin capes using simulated model assembly; real combat poses still need a dev client.
`./gradlew shadowJar` builds the standalone dev-client jar. Useful feedback: preset, weapon/pet ID
from `::revalfx status`, renderer, camera angle and pose.

## Usage

### Collection Log Sync
1. Open your Collection Log in-game
2. Click the "Sync Reval" button in the top-right corner
3. The plugin will capture all obtained items and their quantities

### Automatic Sync on Logout
When you log out, the plugin automatically collects and sends all player data to your configured webhook endpoint.

## Support

For bug reports and feature requests, please open an issue on the [GitHub repository](https://github.com/Meduza/reval-cc-plugin).

## License

This project is licensed under the BSD 2-Clause License - see the LICENSE file for details.

## Credits

Created by **Lightroom** for the Reval clan community.

## Version

Current Version: 1.5.1

## Acknowledgments

Portions of this plugin were inspired by or derived from:
- [Dink](https://github.com/pajlads/DinkPlugin) - Licensed under BSD 2-Clause License
- [TempleOSRS](https://github.com/SMaloney2017/Temple-OSRS-Plugin) - Licensed under BSD 2-Clause License

See the LICENSES directory for third-party license details.
