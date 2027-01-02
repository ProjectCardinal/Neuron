# Local Minecraft replay

Use a private review area with flat ground and room for the actors. The viewer draws with the running Minecraft 26.4 renderer, lighting and installed resource packs. Local review does not pause a multiplayer world. Your player remains in the world during playback.

1. Press **F8** in a loaded world to create the **cardinal-replays** folder under this Minecraft installation's game directory. Remap **Open local replay files** in the gameplay key mappings if necessary.
2. Close the screen and export an expanded JSON track with the matching Rust CLI. Use a new output filename each time. For a regular replay run `cardinal-replay json recording.json cardinal-replays/ordinary.json`. For a staff case run `cardinal-replay track flag-ID.json cardinal-replays/review.json`. Keep reports and original evidence private. Neither an HTML export nor raw Paper input is a track.
3. Face the open area at ground level. Press **F8**, select a track with **<** or **>**, then choose **Open**. The recorded origin is placed six blocks ahead. Coordinates are relative and preserve the original block scale.
4. Use **Space** for play and pause, the arrows to step, **Home** and **End** for the endpoints, or drag the timeline. Change speed from 0.25× to 2×. Cycle **P1** to select a subject, then **Center** to move that subject's current pose to the anchor. **Turn** rotates the projection by 90 degrees. **Files** returns to the list. **Esc** exits.

## What appears in the world

The client creates render states from private, unregistered player models and block proxies. Animation phase is computed from recorded positions, HP, flags and actions so seeking does not require re-running game actions. It draws held materials, swings, crouching, walking, damage flashes and recorded placements until their corresponding break. Playback never sets blocks, adds entities to a world, moves your player, changes the camera or sends gameplay actions. Only the open screen contributes draw calls. A server cinematic, transfer or death interrupts review.

The track lacks the original world snapshot, skin IDs, armor, precise animation state, custom items, full server effects and unrecorded entities. A review case contains a single subject. The viewer uses Minecraft default skins, the loaded terrain and default block states. A recorded break only removes an earlier projected placement. It cannot remove pre-existing blocks. The current environment can obscure a projection. Combat, blocking and movement animations are visual approximations. Use the original case report for latency, data loss and the flag timestamp.

## Limits and checks

The picker accepts up to 128 local JSON files. Keep one private directory per installation and move older files out. A single asynchronous reader caps input at 8 MiB per track. Only dense 20 Hz v1 tracks with up to eight actors, 3,600 ticks and 8,192 events load. Rendering culls actors beyond 64 blocks and draws up to 128 projected blocks within 32 blocks. Use Center when an actor moves outside the review area.

To exercise cross-language imports, put expanded tracks from Rust's examples/encounter.json and examples/review.json in a scratch folder as ordinary.json and review.json. Set NEURON_REPLAY_TEST_DIR to that folder and run the Neuron Gradle test task with --rerun-tasks. ReplayTrackTest checks the imported event and teleport ticks, malformed input and animation seeks. On a 26.4 staging world, verify held items, occlusion, cuts, backward seeking, pause, closing and dimension changes. Check that a second client never sees the projected actors or changes to blocks.

### Integrated proof

With sibling Brain and Neuron checkouts, build Neuron and the Rust release binary first. From the shared parent directory use a new output path and supply the expanded three-player example.

```powershell
.\Brain\replay\target\release\cardinal-replay.exe json Brain/replay/examples/encounter.json ordinary.json
$track = (Resolve-Path ordinary.json).Path
.\Neuron\gradlew.bat -p Brain/ClientMod/floor-test runClient -PreplayDemo "-PreplayTrack=$track"
```

This test uses the existing isolated integrated-world harness, which needs the Brain fixture dependencies and a graphical desktop. It opens F8, loads the track via the picker, seeks through a hit and placement, checks native render states against the live player list, and captures replay-hit.png and replay-place.png under Brain/ClientMod/floor-test/run/screenshots.
