# Field controls

## After joining a verified server

- Press the inventory binding (normally **E**) and click **Search and pin**, or press **/** in the field menu. Search includes local settings and the current stage's server panels. Four favorites fit above All settings. The next pin replaces the oldest.
- Search for **Close menus on damage** to enable interruption. The next inventory press can restore the interrupted field, skill, palette or system page for the same player. Containers, purchase confirmations and cinematics do not use this behavior.
- **Effects and durations** opens a reading panel for Minecraft effects and Cardinal stun. A source identifies the provider. An effect without a disclosed caster never identifies one.
- **HUD layout editor** supports click to select, scale, right-click to hide and drag to align. Hold **Right Shift** to move precisely. Travel, Raid and Gather retain separate layouts. **HUD preset** in Search switches directly. A cartridge-specific vitals scale takes precedence when configured.
- **Show local clock** and **Show burst counts** control time comparison and XP gain detail. **J** temporarily hides optional Neuron overlays. Critical health, stage notices and cinematics retain their normal priority.
- **R** targets a visible hostile on allowed floors. Flick the right stick from rest to select a nearby target on the indicated side. **Left Alt** suspends assistance. A lost lock shows a brief explanation. A damage marker uses one observed impact bearing without following an attacker. The training readout compares consecutive local attack inputs with observed weapon recovery in ticks.
- In Skills, click the details, right-click a node, or press **I**. Use **Pin as A** then inspect B for a path comparison. **Plan path** previews prerequisite purchases within the visible General balance. **Undo** steps back through planned nodes. Changing tree or receiving a replacement mastery snapshot clears the plan. Only the existing Spend button submits a purchase. Drag the enlarged icon to turn it in the GUI plane.
- The notebook shows known track bonuses, each learned rank and disclosed equipment contributions. If a server supplies no gear list for a standard track, Minecraft item modifiers for the matching attribute and slot are shown. No unknown modifiers are estimated.

## Before joining

**Settings → More settings → Play → Field guide** provides sample navigation. Buttons explain their purpose without sending a request or opening inventory. **Settings → Controls** filters actual localized key names. Matching keys on the miniature keyboard light up together.

**Settings → Mouse → Pointer tuning** adjusts free look, aim, preview rotation and wheel step. The wheel multiplier runs before the vanilla gameplay accumulator. It does not affect menu scrolling. Start with discrete scrolling disabled for a high-resolution wheel.

## Gamepad

**Settings → More settings → Play → Controller → Devices / tuning** opens Input lab. Select a connected pad, test trigger travel, rest the sticks for 40 ticks and apply suggested dead zones. The selected device lasts until disconnect. Gyro fine aim is optional and uses SDL motion data while drawing a bow. Rebind Recenter controller gyro in Controls or use the alternate layer. Hold still for ten samples after recentering.

A bumper can become a modifier, replacing that bumper's hotbar shortcut. The Bindings page assigns four alternate face actions. Movement, combat and interface vibration can be tuned separately. Adaptive trigger reports are only sent to a PS5 device. Battery indication requires a reported charge percentage on battery power.

The left stick moves a menu pointer with adjustable braking near selectable widgets. The bottom face button clicks or confirms. Use the left face button on a focused Neuron text field for the draft keyboard. Done applies text and Escape cancels. The skill map uses D-pad left/right for prerequisite edges and shoulders for tree changes. The atlas accepts a one-finger drag and a two-finger pinch when SDL exposes the pad.

## Optional wire fields

These additive stage v1 fields are presentation hints. They do not authorize a skill or change a cooldown on the server.

```json
{
  "world": "minecraft:overworld",
  "lock": 1,
  "zones": [{"id":"town","from":[0,0,0],"to":[12,8,12],"lock":0}],
  "skills": [
    {"id":"arc","name":"Arc","cooldown":40,"cooldownGroup":"sword"},
    {"id":"slice","name":"Slice","cooldownGroup":"sword"}
  ],
  "receipt": {"action":"arc","reason":"Stamina depleted"}
}
```

A zone may restrict global lock permission. The client groups matching IDs and displays the maximum cooldown minus stage age. To explain rejection, send a refreshed stage with a receipt referencing an action already present on that stage and a nonempty reason of up to 96 characters. No response is fabricated for a silent server. A normal stage refresh still replaces the whole stage and resets its local age. Avoid replaying camera tracks just to update a receipt.

Mastery v2 can optionally include up to 32 rows in `general.gear`. Each row identifies a disclosed track, an item label and its bonus. A row such as `{"track":"agility","item":"Boots","bonus":"+2% movement speed"}` replaces local fallback details for the same track. Neither this field nor notebook previews change equipment or character data.

## Manual verification

Use two different SDL pads and a verified test server. Check controller hotplug, radio loss, battery, sensor bias, touch contacts and motor direction on physical devices. Verify UI layout at small and large GUI scales. Confirm that opening a practice page or planning a route emits no gameplay action. Exercise live stage replacement, disconnect and critical health. The unit suite covers graph costs, bounds, grant validation, dead-zone math and guide geometry. It cannot validate hardware or rendering.
