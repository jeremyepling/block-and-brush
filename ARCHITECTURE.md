# Builder’s Workshop edit engine

## One server-side path

The Mallet and Paintbrush submit an immutable `Plan` to the dimension’s `Engine`. Gardening Shears are planned and have no registered item yet. Keep the pure model, generators, history and transfer coordinator free of loader code. `ToolItem` routes the held tool explicitly to `MalletService` or `BrushService`. Both use `BuildService.World` for reach, permissions and state checks. `BuildService.replay` is the shared undo and redo entry point. `PlayerMaterials.resolve` supplies the ordered inventories for each operation. A new tool should add a planner and reuse the same commit path.

Each plan contains an ordered list of unique positions and the exact before and after cells. A cell contains a canonical block state and an optional structure piece. Plain IDs from existing worlds remain valid. For dry stairs, walls and single slabs, `WorkshopStates` indexes every allowed state with ordered properties. Replay compares that complete state. `Plan.costs()` groups changes by ordinary item ID, so turning a stair costs nothing and replacing a cube with stairs costs one stair item and refunds one cube. Exclude block entities, fluid storage, drops and multi-block items. Geometry edits check nearby attachments, connections and occupied space before writing.

Each placed piece gets a UUID and role. A white wool wall and touching white wool roof remain separate. Painting changes the block and keeps the piece. A cut removes membership at those cells and undo restores it. The brush samples its pattern once. Redo reuses exactly the recorded changes. Unmarked blocks use connected-face selection by default. A manually changed block whose ID differs from the saved cell is excluded from its former piece or rejected by the world adapter. Replacing it with the exact same block outside the engine is indistinguishable from the original.

All tools share `Tool.Tier` and limits of 64, 512 and 4,096 changed cells. Shape sizes come from the same table. These limits cap a single apply. Replay always processes the entire original edit and checks the original creative or survival payment policy again.

## Mallet drafts

`MalletService` keeps one transient server draft per player, scoped to dimension, tier, mode and, for Edit, piece identity. A request carries an ID, aim and up to 32 ordered wheel gestures. Only one batch is in flight. The client keeps unprocessed gestures until the server confirms them, and keeps scroll and Pick Block routing active across retargets only in X adjustment mode. The toggle belongs to the current client level, slot and Mallet stack. The selected axis lives in that same client session. Pick Block and the switch-axis key both cycle width, height or depth, then forward movement. Openings skip movement. Leaving adjustment or invalidating a draft resets the selected axis. Switching axes clears fractional motion and preserves completed steps awaiting confirmation. The server checks the 30-block ray before resolving the draft. Ghost replies contain the destination, removed and blocked cells, dimensions, facing and inventory summary. They cannot apply changes. Older replies are ignored after retargeting.

All custom Workshop packets, including history requests from shortcuts and the wheel, carry the sending dimension. Both endpoints drop mismatches before handling an action, including a late cancellation or a scroll at identical coordinates. Transfer discards pending choices even on an immediate return. Saved presets travel with the brush. Structural memory and history stay in the level where the edit happened. NeoForge uses protocol 5 and Fabric uses versioned channels. Install matching client and server builds.

`MalletShape` derives local coordinates from remembered cells. `MalletPlanner` projects the new shape, skips existing openings and computes a single difference by world position. This lets an overlapping move retain unchanged cells and trade only the net materials. Edits keep the original piece UUID and freeze their shape orientation after adjustment. Horizontal scroll movement uses the current player facing. New placements can only move along that facing, within tier limits. Turning rotates the pending distance with the preview. Placing a piece clears the offset while retaining its dimensions. The server compares the original members and states before reusing an edit draft. The server retains the offered plan. Once the client has drawn its outline it acknowledges that revision. Ordinary use consumes the acknowledged plan once, rechecking aim, context, world state and payment. Movement to another target or a new adjustment withdraws the previous confirmation. Both loaders clear paint and construction sessions on dimension transfer. The inventory preview stages debits and refunds on private drafts and closes them without publishing.

## Tool visuals

All six tools inherit `minecraft:item/handheld` directly. As with vanilla pickaxes, Minecraft generates two flat faces and a thin rim from the 16×16 sprite. Use the inherited first-person, third-person and ground transforms on each version. Differences in the visible crop come from sprite shape and padding. Inventory, hotbar and world views share one sprite per tier. `ToolModelTest` checks model routing and prevents extra cuboids.

## Targeting and outlines

`ToolTarget.pick` traces the first block face up to 30 blocks from the eyes. Distant right-clicks use the normal item-use path. The server repeats the ray for distant use, middle-click, J and hover. Vanilla interaction and mining distances are unchanged. Plan validation allows a two-block margin for block centers and adjacent placement. For a structural edit, at least one member of each piece must be nearby, even on replay. Every changed cell still needs loaded chunks, build permission and a valid state.

Picker hover uses a read-only plan with the locked selection and a copy of the candidate settings. The reply echoes the request settings and the existing revision. The client only renders it while the same picker choice is active. It never acknowledges a trial or replaces the plan that Apply confirms.

The Mallet draws its anchor immediately. The Paintbrush suppresses the vanilla block cursor while waiting for the server to resolve hover through the same selection rules as a click. The client keeps the last confirmed boundary while aiming at any member, rechecks the shape periodically and discards it on a miss, a different target or a context change. Positive request IDs distinguish read-only hover responses from preview revisions. Moving the cursor invalidates the outstanding ID. The version 2 preview payload carries the entire selection separately from the sparse change list. The client merges adjacent edges, preserves holes and renders a purple stroke matching Hammer’s charge bar (`#AC72ED`) once at the standard Minecraft line width, without a black border. Install matching client and server builds.

The Creative palette ranks close shades and wider neighboring hues in OKLab. Automatic mixes keep the anchor first and fill remaining slots with distinct colors by distance. The server sizes them from the selection before the pattern runs. Saved, recalled and manually edited mixes keep their original choices. The state codec records non-default pillar axes and Survival checks the underlying item ID for every variant.

## Brush previews and saved treatments

`BrushService` owns a session per connected player, equipped brush and dimension. It snapshots every selected cell, including cells left unchanged by a sparse pattern. Clients submit bounded settings, an aim point or a revision number. The server selects cells and creates the change list. A compressed state palette carries the resulting preview to the client. Render workers substitute states while meshing, leaving the client world and inventory untouched.

The sidebar confirms the displayed revision. A second use in the world requires acknowledgment of the most recent revision. Before applying, the server checks the selection and recomputes the proposed changes with the original seed and current surroundings. Only an exact match can commit the saved plan. Permission, payment, capacity and world checks still run at commit. Preview counts use the same ordinary-component matching rule as player inventory extraction. A future external source needs equivalent read-only availability reporting.

`BrushMemory` stores a portable preset in the brush’s custom data. Applied settings for each affected piece, including the random seed, travel with the journal transaction. A history entry carries previous and next settings for that piece. Failed edits leave both untouched. Replaying an edit whose treatment conflicts with a later player’s treatment is refused. Schema 1 journals without treatment fields load with empty memory. Untagged selections are transient and can still use a saved brush preset.

## Transaction and custody

1. Validate every before cell, permission and placement constraint on the server thread. Reject a stale plan before spending anything. Prepare the next immutable journal without publishing it.
2. In survival, sum the net item deltas across the whole plan. Stage withdrawals before refunds so a newly freed slot is available. Refuse the complete operation if the player lacks a required item or has insufficient room. Creative bypasses the inventory transaction.
3. Apply the inventory drafts. Recheck each before cell immediately before writing it. Record attempts even if the setter throws, then verify the final world state. Save the journal and publish the new memberships and history. Reentrant edits to the same dimension are refused.
4. On failure restore attempted positions in reverse order, then restore applied inventory drafts in reverse order. A failed restoration disables that engine for the rest of its lifetime. Inspect the server state and restore from a backup if necessary before restarting. Refusing a failed replay leaves its entry on the same stack.

For example, breaking a wool block returns one plain wool item immediately. Undo spends one matching item and restores the block. Spending the refund elsewhere prevents undo until another plain wool item is available. History owns zero items. A renamed stack stays untouched even when it has the requested item ID. No dropped stack or deferred refund is needed.

## History, storage and scale

The snapshot lives under the world’s `data/builders_workshop/` directory, with a filename derived from the dimension ID. Each player has one undo and redo timeline across all tools. Undo and redo move a complete entry between stacks. A successful new edit clears that player’s redo stack. Eviction removes whole oldest entries at 100 edits or 16,384 changes per player. Structure membership survives history eviction. Other players’ overlapping edits can cause a conflict, which blocks replay instead of overwriting their work.

`FileStore` writes a complete sibling temporary file and uses atomic replacement. An unreadable journal or unsupported schema fails closed. The history snapshot is separate from Minecraft’s chunk and player saves. The rollback guarantee covers synchronous failures while the server is running. A hard crash, independent backup restores, external modification or a third-party callback with irreversible side effects can bypass it. Back up and restore the world, player data and journal together.

The engine indexes both point → cell and piece → ordered positions. It rebuilds both indexes at load and updates them only after a successful save. Reach checks for sparse changes use the piece identity even when the edited positions are still air. A successful edit still rewrites the entire dimension snapshot synchronously. Measure save latency and snapshot size before adopting incremental persistence.

Each new schema 1 history entry involving a piece records a SHA-256 digest of the unaffected member positions of each touched piece in plan order. Changed cells already carry exact before and after states. The unaffected positions must match in either replay direction. This detects a second player moving the rest of a wall after a window cut. Reverting that move restores the required geometry, allowing the first player to retry. Older structural entries use the retained original build and intervening history. If an older cut lacks a recoverable original shape, replay refuses it. Old paint entries retain their existing state checks.

## Additional inventories

The current runtime uses the player’s main inventory, hotbar and offhand. A future integration can register a `PlayerMaterials.Provider` at initialization. Each call to `PlayerMaterials.resolve(player)` gathers accessible `InventorySource` instances anew. The same deduplicated list powers `stock()`, `check(costs)` and `exchange(costs, edit)`. Stock counts are advisory. Both preflight and payment stage withdrawals and refunds on drafts. Only payment publishes them. These integrations are not bundled.

- Use a stable identity per physical inventory or network. Two access points to one network count once. Player slots have priority, followed by additional sources in caller order.
- Enforce access and isolate the draft from concurrent automation until close. Stage only default-component items and report exactly the amount accepted. Reject stale or partial commits.
- Restore all changed slots or network counts on rollback, including writes made before a failed apply. Release reservations without throwing or changing counts on close. A provider that cannot guarantee reversible transfers needs a different transaction design before joining.
- Exercise insufficient supply, full destinations, duplicate links, changed permissions, partial failures and component preservation with the real provider.

## Boundaries with Hammer

Keep both mods independently installable. The pinned Minecraft Toolkit supplies input timing, radial hit testing and stack insertion. Each mod builds its own private copy. Keep key bindings, tool selection, balancing, construction plans, structure metadata and history in Workshop. Hammer owns mining, effects and loot. Mining drops and enchantments cannot be represented by Workshop’s one-item-per-cell exchange.
