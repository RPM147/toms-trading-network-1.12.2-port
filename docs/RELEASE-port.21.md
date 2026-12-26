### New machine directory

- The directory opened with **G** has a new design. About nine machines fit on a 1080p screen at GUI scale 3 instead of three.
- A panel shows the selected machine's offer, owner, location and distance.
- One click now selects a machine. Double-click it, press Enter or use **Open trade** to open its trade.
- New **My machines** tab, and machine counts on every tab.
- Sort by machine name, owner or distance.
- Limit the search to items that machines sell or items they ask for.
- Favorites use a star, and the list no longer goes blank while it reloads.

### Installation

Replace the previous mod JAR on the host or dedicated server and on every client with version `0.3.4-port.21`. Different versions cannot connect to each other. Existing machines, favorites and saved data need no migration. Target: Minecraft 1.12.2, Forge 14.23.5.2859.

### Verification

All 329 automated tests passed with Java 8, and the release JAR passed artifact verification. The new screen was checked in a singleplayer development client. Dedicated server, multiplayer and modpack checks are pending.
