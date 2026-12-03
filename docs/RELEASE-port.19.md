### Changes

- Local and remote vending screens now reuse the displayed payment and delivery totals when the offer and purchase quantity stay the same.
- Paging through a repeated search in the directory's All tab can now skip a full catalog scan. Each world's cache holds up to 16 searches with up to 1,024 matches each. Broader searches still return the full result. Catalog edits invalidate cached matches, and each page shows the requesting player's current favorite flags.

### Installation

Replace the previous mod JAR on the host or dedicated server and on every client with version `0.3.4-port.19`. Target: Minecraft 1.12.2, Forge 14.23.5.2859.

### Verification

All 302 automated tests passed with Java 8, and the release JAR passed artifact verification. In-game and multiplayer checks for this version are pending.
