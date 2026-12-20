# Builder’s Workshop integrations

Hammer and Workshop use the same gesture timing and wheel geometry. Each owns its own binding and screen. Workshop also selects the hovered wedge on release unless a click or keyboard activation already chose an action. The three editing tools also accept clicks and releases in the Undo and Redo areas to the left of the ring. The Camera keeps its own choices. C must route only to the held tool. Building Wands also uses C and J. Switching from the Workshop brush to a Wands palette must not replay an earlier key press. See [Wands storage behavior](https://github.com/jeremyepling/wands/blob/playtest/INTEGRATIONS.md) for comparison.

Workshop owns the journal. An external edit by another tool is a world conflict, never a Workshop entry. Preserve a changed block when rejecting a stale preview. The [storage contract](ARCHITECTURE.md#additional-inventories) governs future providers. Register a provider with `PlayerMaterials.register` so the Mallet, Paintbrush, Chisel and history can resolve the same storage links. Providers report ordinary spendable stock, support private drafts and roll back partial writes. A drop fallback cannot satisfy this contract. Wands support for a network does not imply Workshop support. External inventory adapters remain planned.

## Related projects

[Hammer](https://github.com/jeremyepling/hammer) · [Frenchies](https://github.com/jeremyepling/frenchies) · [FloraFauna](https://github.com/jeremyepling/florafauna) · [Minecraft Toolkit](https://github.com/jeremyepling/minecraft-toolkit)

[Workspace architecture](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/ARCHITECTURE.md) · [Local design](ARCHITECTURE.md) · [Verification](docs/testing.md)
