# Playtest guide

Use the matching Brain and Neuron branches. Keep this build in an isolated profile until the controls, resource packs and server workflows have been verified on your hardware.

## Cartridges

Open **Cartridges → Search → Details**. Audio gain for server cues and HUD vitals scale can inherit global settings or use this address's overrides. Last visit duration is written on disconnect or normal shutdown. The cached label and icon come from the last successful status response. Server operators can include `[maintenance:1800000000-1800003600]` on the first MOTD line using UTC epoch seconds. The notice uses the viewer's local timezone. These are informational fields. They grant no trust.

During a verified HTTPS download press **P** to pause or continue. The HTTP worker closes the stream at the paused offset. On resume it requests the remaining bytes and checks the full advertised digest before installing. A server ignoring ranges starts again from byte zero. A server may time out the connection while paused. Reconnect to reuse the partial file. The metadata index accelerates the library view only. It never substitutes for digest verification.

## Effects and tools

* **Settings → Effects → Mix** controls dynamic range, positional mono, local footstep layers, wall attenuation and repeated effects. Test left and right in a world. Mono mode downmixes signed 16-bit or unsigned 8-bit stereo PCM and centers positional playback. The system output routing remains unchanged.
* **Samples** plays five individual cues. **World** sets lens rain strength, brightness adaptation time and material highlights. Set Minecraft's screen effects to zero for reduced motion.
* **Session** samples tracking emitter, active sound channel and projection counts on revision changes and every 30 seconds. The last six samples appear, with current item template cache size. **Lore workbench** uses the active font. Separate lines with a vertical bar and cycle the pixel limit.
* In local **F8** playback press **L** to compare noon, dusk, storm and world lighting. This changes local rendering only. Press **T** to reload the selected actor's held model definition. For the first actor, create `cardinal-replays/preview-p1.model` containing `{"model":"sword"}`. Use an existing projectcardinal item model. The replay time, actors and camera are retained. To hot swap an actual image, save a 64 × 64 PNG up to 64 KiB as `preview-p1.png` beside that definition. Press T to replace that actor’s floating badge. Editing raw pack meshes still requires a resource reload.

## Stage v1 extensions

All fields are optional. An avatar can add `"anchors":{"head":[0,0.125,0]}` beside `"slots":{"head":"crown"}`. Values are offsets from the named socket in block units with positive Y up. Each component must be between −4 and 4. Anchor keys must correspond to equipped slots. Older clients ignore offsets.

Objects accept `cloth: 1` or `material: "grass"` for weather-driven sway. Opt into the polished material with `material: "mirror"` and provide a static `fallback` item model. Use a flat mint highlight near RGB (66,247,204) on the face. The optional screen-space shader samples visible geometry in that color range. This inexpensive approximation can affect similar colors elsewhere in the view. It cannot reflect hidden geometry. Text projections with `billboard: 0` dim from the rear. Nearby projected items fade rear-facing translucent quads on models up to 512 quads per layer. The facing test uses baked quad directions and approximates rotated models.

### Scope

Cartridge caches are local to the profile. The item cache shares model templates and Minecraft's baked resources, leaving pose state per actor. Distant cosmetic poses update less frequently. Attack motion and cinematics retain full cadence. The diagnostics measure active audio channels and visible projections, not total engine memory. Sample a long session and test with the intended Iris shader and actual controller before release.
