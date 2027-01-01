# Development studio

After signing in to a development server as an authorized superauth account, press **M → Development studio**. Another path is **E → World → System → Development studio**. If the server has not offered access, the entry is hidden. A verified connection must receive a valid `projectcardinal:studio` open message. Neuron sends no account secret or privilege flag. Brain checks each request.

Select a category, press **New**, enter a display name and lowercase ID, then select **Create**. Choose a saved row to edit it. The material or icon field uses the vanilla item path, such as `iron_sword`. The icon changes as you type. Slot and boss controls cycle through the available choices. Use **Duplicate** to copy a saved definition under another ID.

| Category | Fields | Preview |
| --- | --- | --- |
| Items | Material, damage | Item icon and development sample |
| Accessories | Material, slot, bonus | Item icon and sample with metadata |
| Armor | Material, slot, defense | Item icon and development sample |
| Skills | Icon, cooldown in ticks, power | Skill icon |
| Mobs | Species, health, damage | Spawn egg or spawner icon |
| Dungeons | Floor, party size, saved boss mob | Map icon |

**Give sample** requests the saved revision in a free inventory slot. Skills, mobs and dungeons are definitions for development. Saving them does not deploy combat code, spawn a boss or generate a world. To test the dependency check, create a skeleton mob, then select its ID as a dungeon boss.

The editor allows one outstanding request, validates field ranges and registry names, and requires a refresh after a timeout. If another developer saved first, refresh and select the latest definition to reload. Confirm before discarding local edits. Closing the editor while a request is pending does not cancel server processing. The server catalog holds up to 60 definitions. A disconnect clears Neuron's copy.

## Cartridge library

**Pin** keeps a server among the first cartridges. **Unpin** restores normal ordering. These actions leave network identity and trust unchanged. **Search** filters saved names, local tags or known floors. Try `floor 99`, `f99` or `#99`. Enter tags for the currently selected cartridge and choose **Save tags**. Select a result to open its cartridge without connecting.

The local file `config/neuron-library.tsv` contains normalized addresses, favorites, tags and floor numbers. It stays on the client. Verified stage labels such as "Floor 99 / Cinder" supply floor history, which is saved on disconnect or client shutdown. Servers that do not announce an identifiable floor cannot supply that history. Deleting an entry or changing its address clears its annotations. Back up this file privately if migrating clients.

Adding a duplicate hostname after case folding, removing one terminal DNS dot and applying the default port offers to open the saved cartridge. Distinct explicit ports stay separate. Opening the match never overwrites its saved key.
