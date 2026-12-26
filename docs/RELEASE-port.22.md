### Item lookup

- Press **Ctrl+G** with the mouse on an item in an inventory to list the machines that sell it.
- With JEI installed, this also works in its item list, bookmarks and recipes. JEI is optional.
- The search button switches to machines that ask for the item as payment.
- The key can be changed in Controls: **Find machines selling this item**.

### Search in your language

- The machine directory now finds items by their name in your own game language, whatever language the server uses.
- Item names in the directory's details follow your game language.
- Potions and other items whose name depends on custom data still match only by the name the server recorded.

### Installation

Replace the previous mod JAR on the host or dedicated server and on every client with version `0.3.4-port.22`. Different versions cannot connect to each other. Existing machines, favorites and saved data need no migration. Target: Minecraft 1.12.2, Forge 14.23.5.2859.

### Verification

All 343 automated tests passed with Java 8, and the release JAR passed artifact verification. Item lookup and search were checked in a singleplayer development client with JEI 4.16.5.1030. Dedicated server, multiplayer and modpack checks are pending.
