### Works better with other mods

All of these mods are optional.

- **FTB Utilities:** remote trading now respects claims. You can trade remotely with a machine in someone's claim only if you may interact with blocks there.
- **Inventory Tweaks:** sort your inventory in both trade screens, and the sale stock while configuring a machine. Earnings are never sorted.
- **Mouse Tweaks:** scrolling over an earnings slot now collects the whole stack instead of leaving part of it on the cursor.
- **Xaero's Minimap:** select a machine in the directory and press **M** or click the pin to add a waypoint. Xaero's editor opens so you can check it before saving.

### Installation

Replace the previous mod JAR on the host or dedicated server and on every client with version `0.3.4-port.23`. Different versions cannot connect to each other. Existing machines, favorites and saved data need no migration. Target: Minecraft 1.12.2, Forge 14.23.5.2859.

### Verification

All 362 automated tests passed with Java 8, and the release JAR passed artifact verification. The JAR was checked in a singleplayer client with Inventory Tweaks, Mouse Tweaks and Xaero's Minimap, and in one without optional mods. The FTB Utilities check has only been tested against stand-in classes, not the mod itself. Dedicated server and multiplayer checks are pending.
