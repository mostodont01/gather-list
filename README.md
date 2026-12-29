# Gather List

A small client-side Fabric mod for [Litematica](https://modrinth.com/mod/litematica): saved material lists for your schematics.

- Press **J**, choose a schematic, and its material list is saved (per world or server).
- **Parts:** only want the storage of a farm? `Parts` at the top of the menu picks which sub-regions of the schematic are in the list. Right click = only this one.
- An overlay at the bottom right shows what is still missing: `159 (2 x 64 + 31)`. Switch it at the top of the menu.
- Left click an item to **ignore** it, right click to **tick it off** by hand.
- **Project chests:** open a chest and click `Project: no` in its corner. What is inside counts as gathered, also in shulker boxes. Without a server mod, the client only sees a chest while it is open, so it uses what was inside the last time.
- Count **chests only** (default), **chests + inventory** or **inventory only**.
- When everything is gathered, the list is done and stops checking, so building does not make it grow again.

Needs Minecraft 26.4, Fabric API, Litematica and MaLiLib.

`./gradlew build` builds it. `./gradlew runClientGameTest` plays through the whole mod in a real client.
