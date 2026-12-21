# Block & Brush integrations

Hammer and Block & Brush use the same gesture timing and wheel geometry. Each owns its own binding and screen. Block & Brush also selects the hovered wedge on release unless a click or keyboard activation already chose an action. The three editing tools also accept clicks and releases in the Undo and Redo areas to the left of the ring. The Camera keeps its own choices. C must route only to the held tool. Building Wands also uses C and J. Switching from the Block & Brush brush to a Wands palette must not replay an earlier key press. See [Wands storage behavior](https://github.com/jeremyepling/wands/blob/playtest/INTEGRATIONS.md) for comparison.

Block & Brush owns the journal. An external edit by another tool is a world conflict, never a Block & Brush entry. Preserve a changed block when rejecting a stale preview. See the [storage contract](ARCHITECTURE.md#additional-inventories) and [pairing instructions](docs/player-guide.md#material-sources).

## Material sources

All storage mods are optional. Install matching versions on the server and client.

| Minecraft | Vanilla shulker boxes | Applied Energistics 2 | Refined Storage | Sophisticated Backpacks |
| --- | --- | --- | --- | --- |
| 1.21.1 | Both loaders | NeoForge | Fabric and NeoForge | NeoForge |
| 26.1.2 | Both loaders | NeoForge | Fabric and NeoForge | NeoForge |
| 26.3 | Both loaders | NeoForge | — | NeoForge |
| 26.4.1 | Both loaders | NeoForge | — | — |

These are the adapter targets. The [test guide](docs/testing.md#optional-storage) covers real provider checks. Pairing records the target position per player in this world. All three tools and their shared history use those targets. Refined Storage has first priority when both links are available. Each operation checks the current player’s access. Creative edits skip external providers.

Sophisticated Backpacks contributes carried, chest and active Curios slots. The same storage UUID counts once. Nested packs, linked endpoints, infinite slots and stationary barrels or chests are excluded. A network can still expose storage through its own integrations.

## Related projects

[Hammer](https://github.com/jeremyepling/hammer) · [Frenchies](https://github.com/jeremyepling/frenchies) · [FloraFauna](https://github.com/jeremyepling/florafauna) · [Minecraft Toolkit](https://github.com/jeremyepling/minecraft-toolkit)

[Workspace architecture](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/ARCHITECTURE.md) · [Local design](ARCHITECTURE.md) · [Verification](docs/testing.md)
