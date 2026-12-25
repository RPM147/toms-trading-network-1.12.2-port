### Fixes

- Turning a Vending Machine with a wrench could erase its stock, earnings, offer and owner without dropping anything. Its contents are now kept if the block is turned.
- Wrenches can no longer turn a Vending Machine. To change its direction, the owner breaks it and places it again.
- The Wither and Ender Dragon can no longer destroy a Vending Machine and drop its contents.

This update is recommended for all servers. It cannot restore contents that were already lost.

### Installation

Replace the previous mod JAR on the host or dedicated server and on every client with version `0.3.4-port.20`. Existing machines and saved data need no migration. Target: Minecraft 1.12.2, Forge 14.23.5.2859.

### Verification

All 305 automated tests passed with Java 8, and the release JAR passed artifact verification. In-game and multiplayer checks for this version are pending.
