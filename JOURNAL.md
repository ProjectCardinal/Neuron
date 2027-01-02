# Field journal

Press the inventory binding (normally E), then choose **Profile → Journal** on an authenticated server. The equipment, recipes, party and inbox views read data already visible to your client. No journal action grants an item, places an order, casts a spell or sends a message automatically.

## Gear and recipes

* Type part of a stack name, equipment slot, material, local label or lore phrase to highlight matches. Select a square for details. Hold Shift over a stack to inspect disclosed modifier values and compare against its target equipment slot. Details preserve formatted lore and allow mouse scrolling, page navigation and zoom.
* A label or protection toggle applies to the stable item ID if supplied. The editor explicitly identifies type-wide settings when the server supplies no ID. Attempting a normal drop prompts you to repeat it while holding Alt within four seconds. This is a local convenience, with no protection against server removal or inventory edits by another mod.
* The history keeps the first sighting and the latest fifteen visible changes to a stable ID during a connection. A smithing remainder appears when the item advertises enough XP to cross its next threshold. Open a container item to estimate free slots required for its contents. Server panel rows can also supply reward forecasts.
* Pin a crafting pattern in Recipes. Select it to view the original grid, alternatives, shortages and stack space. The inventory button opens a small pattern directly. For a larger pattern the next crafting table receives the ghost layout. These hints only show a pattern and do not consume ingredients.
* Trip shows changes in net material counts sampled twice per second. New trip resets the baseline. Items picked up and spent between samples can cancel out. Hide common filters a short list of building materials. Containers stores the latest snapshot for up to 32 distinct open container titles in memory. Same-name containers share one entry. Entries older than one minute are marked as potentially stale.

## Party and inbox

Hold **H** (rebindable) to rank party health bars by missing HP, or choose Party → Healing priority. A member offline or without a fresh update for 30 seconds is dimmed and omitted from the ranking. Servers must refresh rosters periodically. A new leader announcement moves the crown while preserving the order of existing members.

The inbox holds the latest 256 accepted messages per connection. Select a line twice to read it, use the star to save it, or select a saved entry to return to its context. Hovering a linked item shows its normal tooltip without following a command. The line above the first unread message remains visible when entering a tab. Mention matching uses the name set under Mentions or your Minecraft profile name.

Reply, Location and Callouts all open editable vanilla chat drafts. An @name prefix is a public mention, not a private channel. Check visibility and coordinates before pressing Enter. Saved phrases stay on this device.

## Fitting room and maps

Select armor in Gear → Compare appearance for a fixed-view A/B toggle or open Looks to review your current outfit. Try standing, crouching or a weapon-ready pose. Rotate and change the mannequin idle speed. Select a leather or dyed armor slot, then cycle the dye button. These previews use disposable render states. The six-second cape check flags *possible* overlaps between a moving approximate cape surface and loaded attachment bounds. It is a visual aid, with no triangle-level or cloth simulation. Save produces a three-view PNG and a matching text file of item names and attachment IDs in the Minecraft screenshots folder.

Under **World → Maps**, use North to toggle a nearest-cardinal heading, use the wheel to zoom and select a tile to set the nearby index center. **Index / PNG** searches sites on charts opened during this connection. Near limits the list to seven by seven tiles around your selection. Choosing a result opens and centers the chart. The postcard export starts with author, current tile and tactical pins hidden. It draws the selected chart anew and does not capture the world or chat. Terrain shape and landmark patterns may still identify an area.

## Storage

Player and cartridge specific labels, protection flags, recipe pins, alias and phrases are local to `config/neuron-journal`. Deleting the appropriate properties file while disconnected resets these preferences. Session history, chats, last observed menus and chart index clear on disconnect. Exports in screenshots remain until removed.
