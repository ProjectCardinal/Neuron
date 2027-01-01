# Neuron

Press **F8** in a loaded world for [native replay playback](REPLAY.md). On an authorized development network, open **M → Development studio** for the [content editor](STUDIO.md). The [cartridge library](STUDIO.md#cartridge-library) supports favorites, local tags, search and duplicate address warnings.

On the atlas, click a legend entry to toggle that category. Hover a tile to read its grid label. Click a marker stack to cycle entries. Right-click to clear a selection. Use **Map >** to cycle available views. Sources shades borrowed terrain blue. Changes highlights new terrain and changed strategy flags in green. Regions displays coverage for each quadrant. Ruler measures a route through up to 64 surveyed tile centers using the server's declared scale. Distances are approximate.

On compatible servers, **E → World → Maps** opens the field atlas. Select a floor and switch between its overview, labyrinth and boss room. Hover a marker for the name and location details. Grey tiles are unexplored. The outlined tile is your location.

**Make chart** puts your own survey on paper. Give it to another player to right-click and learn. A new personal survey earns one Cartography level. Select editions with Prev and Next. Copy your own at level 30 and any claimed edition at 50. At 71 cycle **Add pin** through tactical labels and click a tile you surveyed. Repeat to erase a flag or right-click to leave placement. Pin edits and copies give no XP.

At 100, hold the study button on a known map for 30 seconds to reveal the terrain, towns, quests and labyrinth entrance. You still need to scout or trade for dangerous sites. Closing the page interrupts study.

The default installation is `build/distributions/neuron-26.4.mrpack` from `./gradlew build`. Import it as a new instance in a Modrinth-compatible launcher. Use Java 25. The profile installs Fabric API, Sodium, Lithium, FerriteCore, Distant Horizons, Entity Culling, Ixeris and Iris alongside Neuron. The index pins official downloads with SHA-512 hashes. The standalone JAR in `build/libs` remains available for existing custom profiles. Do not install both copies.

Use **Settings → Shaders** to choose a personal Iris pack from the instance's `shaderpacks` folder. This shortcut appears only with Iris installed. The profile does not select a personal pack for you. A verified server's post-effects run after personal world rendering and before the HUD. Leaving a zone restores the underlying view without editing the player's shader settings. Neuron's server post-effects also work without Iris.

In first person, arms and held items retain 65% of their pre-effect color and receive 35% of the server post-processing. The world keeps the complete effect. This uses depth written by the hand renderer, so surfaces that do not write depth, such as some translucent models, may keep the full tint. Personal shader lighting is preserved.

On multiplayer, distant terrain relies on explored chunks or a compatible server LOD provider. A cinematic can only move through full chunks sent by the game server. Neuron does not install executable mods from cartridge servers.

## Minecraft Java 26.4

Personal vitals appear for five seconds after damage, experience or mastery gains. At 20% health or below the bar stays visible while secondary Neuron HUD elements recede. Play settings include a separate switch for server controller feedback. See the sibling Brain checkout's `ClientMod/CLIENT_BOUNDARIES.md` and `PROTOCOL_SPEC.md` for server pack art, skill styles, XP and controller cues.

On a linked server, press **E** (your inventory binding) to open the floating field menu. The world keeps running. Choose **Inventory** to use your normal slots or crafting grid. Mounted inventories and open containers keep their normal controls. **M** still opens the System Panel.

Choose a section on the right, then a shortcut on its left. **Settings → All settings** opens the full Neuron settings screen. Use the mouse, arrow keys and Enter, or the D-pad and confirm. **E** or **Esc** closes the field menu and restores mouse look. Set Screen Effects to zero to disable the camera movement and panel transitions. The menu uses Minecraft's Menu Background Blur setting.

This repository contains ProjectCardinal's Fabric client, its Gradle build, resources and tests. The client logic lives in `src/main/kotlin/org/projectcardinal/neuron`. Keep Minecraft and Sodium mixins in Java under `src/main/java/org/projectcardinal/neuron/mixin`.

Brain maintains the [installation guide, menu audit and server handoff](https://github.com/ProjectCardinal/Brain/tree/main/ClientMod). [Public protocol v2](https://github.com/pecta675-ctrl/Brain/blob/e0725bc649751f2ddd37d10e1074f28ca1599366/ClientMod/protocol-spec.md) documents discovery, first-use trust, reports and timed scenes. [Brain PR #2](https://github.com/ProjectCardinal/Brain/pull/2) tracks the 26.4 integration and documentation.
