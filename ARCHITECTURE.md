# Builder’s Workshop edit engine

## One server-side path

The Mallet and Paintbrush submit an immutable `Plan` to the dimension’s `Engine`. Gardening Shears are planned and have no registered item yet. Keep the pure model, generators, history and transfer coordinator free of loader code. `BuildService` translates the held item, player permissions, target and world state into that model. `PlayerMaterials` translates the player’s inventory. A new tool should add a planner and reuse the same commit path.

Each plan contains an ordered list of unique positions and the exact before and after cells. A cell contains a block ID and an optional structure piece. No-op changes and empty plans are rejected. The adapter currently admits only a small allowlist of simple vanilla blocks with a one-to-one default item representation. Supporting stateful blocks, block entities, drops, fluids or multi-block items would require capturing and restoring their full state and accounting for all resulting items and side effects.

Each placed piece gets a UUID and role. A white wool wall and touching white wool roof remain separate. Painting changes the block and keeps the piece. A cut removes membership at those cells and undo restores it. The brush samples its pattern once. Redo reuses exactly the recorded changes. Unmarked blocks get a single-cell brush target. A manually changed block whose ID differs from the saved cell is excluded from its former piece or rejected by the world adapter. Replacing it with the exact same block outside the engine is indistinguishable from the original.

All tools share `Tool.Tier` and limits of 64, 512 and 4,096 changed cells. Shape sizes come from the same table. These limits cap a single apply. Replay always processes the entire original edit and checks the original creative or survival payment policy again.

## Transaction and custody

1. Validate every before cell, permission and placement constraint on the server thread. Reject a stale plan before spending anything. Prepare the next immutable journal without publishing it.
2. In survival, sum the net item deltas across the whole plan. Stage withdrawals before refunds so a newly freed slot is available. Refuse the complete operation if the player lacks a required item or has insufficient room. Creative bypasses the inventory transaction.
3. Apply the inventory drafts. Recheck each before cell immediately before writing it. Record attempts even if the setter throws, then verify the final world state. Save the journal and publish the new memberships and history. Reentrant edits to the same dimension are refused.
4. On failure restore attempted positions in reverse order, then restore applied inventory drafts in reverse order. A failed restoration disables that engine for the rest of its lifetime. Inspect the server state and restore from a backup if necessary before restarting. Refusing a failed replay leaves its entry on the same stack.

For example, breaking a wool block returns one plain wool item immediately. Undo spends one matching item and restores the block. Spending the refund elsewhere prevents undo until another plain wool item is available. History owns zero items. A renamed stack stays untouched even when it has the requested item ID. No dropped stack or deferred refund is needed.

## History, storage and scale

The snapshot lives under the world’s `data/builders_workshop/` directory, with a filename derived from the dimension ID. Each player has one undo and redo timeline across all tools. Undo and redo move a complete entry between stacks. A successful new edit clears that player’s redo stack. Eviction removes whole oldest entries at 100 edits or 16,384 changes per player. Structure membership survives history eviction. Other players’ overlapping edits can cause a conflict, which blocks replay instead of overwriting their work.

`FileStore` writes a complete sibling temporary file and uses atomic replacement. An unreadable journal or unsupported schema fails closed. The history snapshot is separate from Minecraft’s chunk and player saves. The rollback guarantee covers synchronous failures while the server is running. A hard crash, independent backup restores, external modification or a third-party callback with irreversible side effects can bypass it. Back up and restore the world, player data and journal together.

The point index provides constant-time tag lookup. Piece selection scans dimension membership and a successful edit rewrites the dimension snapshot synchronously. The number of players and surviving members is unbounded. Before scaling to very large shared worlds, measure tick time and snapshot size. A piece index and incremental persistence with checkpoints are candidates if those costs dominate.

## Additional inventories

The current runtime uses the player’s main inventory, hotbar and offhand. A future backpack, Applied Energistics 2 or Refined Storage integration can supply an `InventorySource` through `PlayerMaterials.of(player, additionalSources)`. These integrations are not bundled.

- Use a stable identity per physical inventory or network. Two access points to one network count once. Player slots have priority, followed by additional sources in caller order.
- Enforce access and isolate the draft from concurrent automation until close. Stage only default-component items and report exactly the amount accepted. Reject stale or partial commits.
- Restore all changed slots or network counts on rollback, including writes made before a failed apply. Release reservations without throwing or changing counts on close. A provider that cannot guarantee reversible transfers needs a different transaction design before joining.
- Exercise insufficient supply, full destinations, duplicate links, changed permissions, partial failures and component preservation with the real provider.

## Boundaries with Hammer

Keep both mods independently installable. Candidate shared code includes input timing, radial hit testing, keyboard navigation and reusable inventory transaction primitives where the ownership rules match. Extract only after both callers have a tested use for the same contract. Keep key bindings, tool selection, balancing, construction plans, structure metadata and history in Workshop. Hammer owns mining, effects and loot. Mining drops and enchantments cannot be represented by Workshop’s one-item-per-cell exchange.
