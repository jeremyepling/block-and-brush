# Verifying Builder’s Workshop

Use JDK 25 and the local wrapper. Default to `./gradlew :26.3-fabric:test :26.3-fabric:assemble -PskipPlaytestSync` with focused test filters. Other versions and loaders are opt-in locally. In the Minecraft workspace use Invoke-MinecraftCheck with Build for Gradle checks, Headless for server tests and ScriptedClient for the in-game fixtures. Use a private game directory and check the input guard.

### Automated checks without launching the game

Run the eight Stonecutter targets with `:test` and `:assemble` and both 26.1.2 `:compilePlaytestJava` tasks with `-PskipPlaytestSync`. For pushes explicitly requesting no game launches, include `[unit-only]` in the commit message. This skips only the push workflow’s GameTest server step. Pull requests and manual runs retain it.

MoveBoxTest covers signed offsets, air, overlap, displaced blocks and refunds, layers, saved roofs and inverse plans. MalletControlsTest checks player-relative horizontal signs, world-up vertical movement, axis switching, fractional inputs and retry ordering. EngineTest checks stale sources, inventory neutrality, metadata, reload and undo at the maximum transaction size. BrushSelectionTest checks that a wall’s layers stay in the same surface.

ExtrusionTest checks that oversized hovers reject only known members for fewer than ten ticks and that the optimized Extrude plan preserves costs, refunds and exact block states. With the Paintbrush or Mallet, move across a connected face to check that its outline stays steady. The server reuses the ordered positions for hover. Change a neighboring block before selecting and verify that the click scans the live surface. A stale Mallet candidate must be rejected. The Paintbrush builds its stroke from the new surface.

### Architect’s Camera

Run `:26.3-fabric:test --tests '*Camera*Test' --tests '*FlightTest' -PskipPlaytestSync`. CameraBookTest checks save, reopen, cycling, scope isolation and failed writes. CameraWorldTest covers world identity and multiplayer opt-in. CameraResourcesTest checks recipes, artwork and control hints. FlightTest checks movement, thin walls and loaded chunk boundaries.

In Survival, hold the camera and left-click a nearby block. Confirm flight starts at eye level with the same facing and the block intact. Fly with the movement keys, jump and sneak. Scroll with and without Ctrl and check that speed changes while field of view stays fixed. Right-click and hold to save one view and return to the player without using an item. Repeat looking into open air and save a second view higher up. Check the player stayed behind and both tripod and balloon markers appear while holding the camera.

Put the camera in the main inventory outside the hotbar, then the offhand. In both cases, hold a Mallet and press ] four times. Expect the first view, the second view, control of your character, then the first view again. Check C shows camera actions and the camera icon. Verify U and Ctrl+Z leave the build untouched. Left-click to edit, fly, cancel with Esc and reopen the original pose. Retry and save, then check the same slot changed and no slot was added. Exit and confirm the Mallet wheel works again. Rebind Cycle Cameras and repeat. Remove the camera and confirm the key does nothing.

With the camera in hand, repeat the four steps with separate taps of C. Double-tap C from the last view to open the first view directly. Hold C and release on a view. Check that a center release cancels. Switch to Grayscale with a lens in inventory, hide the HUD with F1 and take an F2 screenshot. Reopen after reconnect and check framing, lens and inventory. Delete just that view. Verify that cycling now alternates between the remaining view and your character. Confirm damage or loss of the camera returns control and another dimension starts with its own views.

### Sculptor’s Chisel

Run `:26.3-fabric:test --tests '*Chisel*' --tests '*EngineTest' --tests '*BrushPacketsTest' --tests '*ToolModelTest' --tests '*WheelActionTest'` for geometry, mode controls, costs, replay, sprites and the packet codec. The focused server case is `:26.3-fabric:runGameTestServer -PgameTestFilter=builders_workshop:survival_chisel`. The same case runs on all eight Fabric and NeoForge targets. Check the named case in `versions/<target>/run/gameTestServer/gametest.xml`. For 1.21.1 NeoForge, use `run/gameTestServer/logs/latest.log` in that target and verify the `builders_workshop:survival_chisel` batch and `All 1 required tests passed`. It sends requests to the server handlers with a Survival player, checks a stale middle block without re-aiming, replays the rejected revision, retries with fresh stock and tests all four modes. The leaf undo happens after the distance from the nearby log updates.

For a client check, start Branch on a solid block, pin a second point in the sky and aim at an endpoint. Cycle settings with Pick Block and adjust the highlighted value. Check that the list stays in cycle order and the pointer follows the setting in the highlighted row. Confirm that changing the offhand or pressing Escape clears the pins. Pin a Form, look away and verify that the volume stays centered. For Trail, use width 5 and different Center, Inner and Edge materials across a slope. Compare the preview to the committed strip and use Undo. Check all three Chisel tiers in the hotbar and both hands.

### Directional Extrude and Roof on 26.3 Fabric

Face south, select a north face, scroll down once, then add a second group by its top face. Both groups must preview one layer north and retain the first arrow. Confirm stock, apply, undo, then start a new selection on top and check upward extrusion. ExtrusionTest covers all six normals and inward carving.

In Roof, set two opposite wall-top corners and confirm the wheel changes style only after locking. Check all five silhouettes. Check that **Style Flat** is a single setting, then switch to **Rise**. The underline should stay on the scroll row as the pointer moves to Rise in the list. Check that only Gable and Shed offer Rotation and that its value changes by 90° per step. On a rectangle, Cone must reach the midpoint of each side with the same bounds as Gable. Repeat with a square and verify a centered circle. Adjust rise and overhang, confirm the footprint and costs, apply, then stay in Roof and left-click the saved piece. Adjust, apply and undo. Check that ordinary supports start a fresh roof and that a saved roof can serve as the second corner. The Mallet wheel should offer Outline, Circle, Extrude, Roof, Break and Move plus Undo and Redo. RoofTest covers geometry and EngineTest covers painted roof edits, reload and replay. The legacy gable fixture remains for old worlds.

### Outline, Circle and Extrude on 26.3 Fabric

Run MalletMeasureTest and MalletRulerTest. Aim at a corner of an 11×6 wool wall along X. Check **X 11 odd** and **Y 6 even** in Measuring, with gray axis labels and near-white values. The translucent mint vertical guide should span all six blocks in column six. The horizontal guide should span all eleven blocks along the seam between rows three and four. Aim near the opposite corner and check that both guides stay centered. Repeat on a wall along Z and a flat floor. On a single row, the center mark should span just one block face. Switch between Break and Outline with an empty offhand. The same measurements should appear in both. Start an Outline and verify Segment stays separate. Look into the sky to clear the guides and both counts, even if the ghost remains.

Switch to Move before selecting a corner. Check that **Move** and **Aiming** share one header and the dimmed Confirm move action ends the panel. Pick two corners and verify that the header shows the movement axis and Esc hint. Check the selected count, dimensions and offset after scrolling. In Survival, preview a build with too few materials and check the shortage in red. Check that a long warning wraps above the next panel.

In Extrude, select the top of a three-block-high wall and scroll to +2. Check Distance +2 and Total height 5 odd. Scroll to −1 and check Total height 2 even. Switch back to Break and check that Total height disappears.

Run LineDraftTest, PathPlannerTest, CirclePlannerTest, ExtrusionTest, MalletControlsTest and EngineTest. Draw a flat line and check that scroll does not change height. Place a circle at radius three, verifying the empty center and 16 blocks. Aim at a saved line in Outline mode and verify only the target preview appears. Left-click a start and right-click a new endpoint. Check the last segment, its cost and one-step undo. In Break, compare right-clicking the live end with locking it first. Both cuts must refund and undo the same box. Before each undo, aim at another supported block without changing tools or modes. Verify a rendered 1-by-1-by-1 offer with no corners, errors or stale box dimensions in the HUD, then check again after the periodic refresh. Choose Extrude to see the connected boundary. Check for red X marks on each exposed face when carving.

In Break, left-click two opposite corners at different depths. Verify the preview includes the hidden layer, skips air, and shows dimensions and refund counts under the controls. Left-click again to move the opposite corner and lock it again. Verify Escape cancels before and after pinning. Right-click to remove the entire box and undo once. Check that an unsupported cell prevents the whole cut.

Select Extrude explicitly on a top face. Preview height +40 with the Basic Mallet. Aim above the horizon, scroll back to +1 and right-click while still looking at the sky. Verify one new layer and undo.

Stage two horizontally diagonal red blocks with a third red block underneath one, two separate white blocks and a disconnected red control. Start with 8 red and 11 white wool in Survival. Select red, scroll to +1 and add white. Verify both groups preview at +1, then apply. Expect 6 red and 9 white in inventory. Undo once. Reselect both groups and scroll to −1. Only the four selected top blocks should show red X marks. Apply, verify 10 red and 13 white, then undo and verify the original stacks and world. Check for zero drops and an unchanged control throughout.

### Adjusting a pinned preview in open air on 26.3 Fabric

Start each case in Creative. Left-click a real face and let the selection appear. Turn toward clear sky before scrolling. Keep the crosshair off blocks through the right-click unless the case calls for a new target. Check that scrolling leaves the hotbar slot unchanged.

- **Extrude**. Select the top of a hollow 6×6 stone perimeter three blocks high. Scroll up ten steps. Expect 20 selected, Distance +10, Total height 13 odd and 200 placements. The live ruler and hover candidate should disappear. Right-click and check all four walls, the empty interior and the untouched exterior.
- **Fill**. Set a blue concrete block two spaces above a floor and leave three spaces to a stop above it. Select the top, then scroll down. Check the arrow points down. Apply and verify only the two lower spaces fill with blue concrete. Both stops stay intact.
- **Circle, Form and Paint**. Scroll a pinned Circle from radius two to three, a pinned sphere from diameter four to five and a locked white Paint stroke from 100% to 90% and back. Confirm each edit at its original location.
- **Trail**. Pin one start on flat stone. Aim seven blocks east until the route appears. Look into the sky, widen the route from three to five and try both clicks. The route should still be visible with one pin and a prompt to aim at the ground. Verify unchanged stone before turning back. Aim seven blocks west of the start and right-click. Only the west route should be built at width five.
- **Branch**. Pin the start on the ground. Aim into open air and then raise the crosshair. Check the endpoint follows the new aim eight blocks from the eyes. Right-click and verify the branch reaches that second air point.

### Wider compatibility checks

Use `./scripts/test_brush.ps1 -Loader NeoForge -Ecosystem` and repeat with Fabric. Supply -ModsDir or -ModJars for isolated builds. Confirm all five loaded IDs, the held tool’s response to C and J, preview rejection after an external edit and material counts around apply and undo. Run the standalone brush case without -Ecosystem. Filter the NeoForge server tests with `-PgameTestFilter=builders_workshop:survival_*`.

Run `./scripts/test_brush.ps1 -Loader NeoForge -ControlsOnly` and repeat with Fabric through the protected scripted launcher. Inspect the `controls-*` captures for smooth sector edges and a whole wall with no block cursor. The case checks adjacent columns on the next tick, cancels a center release, replaces an identical stack before release, then verifies four Survival edits and the exact refunds from wheel, U, Ctrl+Z and click. Left-click a second surface, verify that same-tick Use cannot confirm the earlier preview, remove the surface, and choose Sample on the wheel. A two-block test closes a blue preview with Escape, verifies the unchanged wall and inventory for four server ticks, turns away, then holds Use. Only the original pair may change, and one undo must restore the entire ledger. The replacement is simulated on the client to isolate the release handler. The travel case covers server-side replacement.

Inspect the Mallet and Paintbrush captures from the ecosystem run. Check that the held tool sits in the center and each icon and label fits inside its wedge. The brush wheel has Paint, Texture, Depth and Sample. Single is in the sidebar. Undo and Redo wedges belong to the Mallet. `ToolModelTest` checks that each distinct action has a unique transparent 16×16 sprite drawn from the six Workshop item textures.

The standalone case checks the fresh Patches mix before choosing Solid. Frames 03-hover-blue, 03-hover-left and 03-hover-escape compare a temporary material with the locked selection. The test checks the original revision, rejects a late reply and applies the original color without spending any of the hovered material. Frame 16 checks the suggested block face against its texture.

The standalone case uses real Attack, Use and Pick bindings. It checks a Survival face at exactly 30 blocks, a miss at 30.5, a Creative Mallet anchor at 29.5, a three-color sample with a contrasting offhand, and a wide suggestion in the picker. It also builds and undoes a roof from 30 blocks away. Inspect frames 13–16 for the purple surface boundary, single-block outline and unobstructed swatch faces. `PigmentsTest` checks every Creative anchor at the 64/65 and 143/144 transitions. `OutlineEdgesTest` checks seams and openings.

Inspect Mallet frames 14a and 14b for 80% opaque wool inside a thin white boundary and an obstructed cell with a red outline. The scroll check drives Minecraft’s mouse handler on the same wall before anchoring, while anchored and after releasing the anchor. It verifies the selected slot on the client and server. At 1280×720, expect 2–3 white pixels across a single edge with no black rim on either side. Check both sides of the outline and allow for overlapping front and rear edges on distant Mallet previews. Frames 16b and 16c show resizing and moving a remembered wall. Test the axis binding with a tap followed by ordinary wheel input. Check that changing height in Creative flight preserves altitude and that releasing the anchor restores the starting axis. The client applies and undoes both, then checks the full roof at maximum reach. The Survival server case `survival_mallet_edit` refuses a five-block refund with only three spaces, preserves a named stack and retries after making room. The survival_mallet_move case obstructs a shifted wall before placement, checks that the refusal spends no wool, then verifies the retry and undo on both planes. Run all twelve registered cases with the wildcard above.

- `survival_mallet_neighbors` checks reversible placement in cave air near glass and sand, and refuses to drop a supported falling block.
- `survival_mallet_multiplayer` uses two connected Survival players and reopens the journal while the server is live. Alice cuts one cell from a wall and Bob moves it. Alice's refused undo must leave her stock, the 19 moved cells and both histories intact. After Bob undoes the move, Alice can restore the original 20-cell structure once.
- `survival_mallet_distance` grows a reachable four-row floor by a distant row and replays it in both directions.
- `survival_mallet_confirm` exercises one-shot confirmation and stale plans. The standalone client also exercises an early held click during rapid scrolling, Pick Block while editing and a rejected anchored Move. Check that the next hover drops the offset before changing the slot, mode or aim.
- `survival_brush_refund` fills the inventory, stages a refund, retries with space and checks both ordinary and named stacks.
- `survival_brush_upgrades` posts the two dimension-change events, checks expiry of the old plan and crafts both upgrades through the recipe manager. It also checks that another dimension’s Apply and Cancel cannot consume a live selection. The event check does not simulate portal travel.

Use `./scripts/test_brush.ps1 -Loader NeoForge -TravelOnly` or `-Loader Fabric -TravelOnly` with the protected scripted launcher for a focused check. It includes a pending rectangle across travel, a same-tier brush replacement, a real save and rejoin, stale replies and cancellation, and switching stacks while the wheel is open. The normal standalone run includes these checks.

The standalone `DimensionPlaytest` uses real server teleports at matching coordinates between the Overworld and Nether. It crosses with pending and acknowledged edits, including a round trip with no intervening selection. The server probe tries stale confirmations before a new hover can mask a leak. Normal Use places a 5×4 wall and a 3×4 wall. The fixture exercises the wheel’s history dispatch directly, verifies both dimensions after undo and redo, and requires all 64 wool back at the end. Other steps exercise typed commands and wheel controls separately.

`EngineTest` uses separate player IDs and a reloaded journal to reproduce a cut followed by another player’s move. It asserts that the rejected undo leaves inventory, geometry and history intact, then retries after reverting the move. To compare lookup cost, run `./gradlew :26.1.2-neoforge:test --tests '*PieceLookupBenchmarkTest' --rerun-tasks -PskipPlaytestSync`. Read the JUnit XML output for the median of 31 measurements after warmup. The test compares identical walls and stale cells with 0, 100 and 5,000 unrelated walls. Candidate counts and result equivalence are assertions. Timings vary with machine load.

The standalone case includes a first-person comparison at 1280×720. Compare the head and handle at the screen edges, grip angle and visible faces with the vanilla tools.

| Frames | Comparison |
| --- | --- |
| 17–24 | Main hand, empty offhand. Paintbrush and Mallet at base, reinforced and masterwork tiers, then vanilla iron pickaxe and iron axe. Every opaque pixel of each Workshop hotbar icon must match its source RGB color. |
| 25–28 | The same camera after pressing F to move the base Paintbrush, Mallet, iron pickaxe and iron axe into the offhand in turn. The main hand must be empty. Both hand checks wait for the swap to settle and look for wood on the held side and pale bristles on each brush. |
| 29–32 | The four tools from the offhand comparison, left to right in the same order. Inspect the silhouette, scale, bob and rotation across all four frames. |

For the ground view the player drops each tool with Q onto white concrete. The server checks that one intact stack landed and none stayed in inventory. It lines up those same entities 0.8 blocks apart, two blocks ahead. The camera looks down 33° at 44° FOV with the HUD hidden. Minecraft chooses each starting angle independently. Frames about 16 ticks apart sample roughly 45° of rotation per step. The case checks for a visible silhouette in each quarter of the frame and verifies that the same four entities remain.

The NeoForge brush GameTest also round-trips the Creative materials and rotated pillars and checks Survival refuses Creative-only swatches.

[Integration contracts](../INTEGRATIONS.md) · [Workspace verification](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/docs/testing.md)

## Main builds

The [shared patch action](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/docs/release-management.md) advances `mod_version` once per push that changes packaged content. Wait for **Main patch**, then fast-forward your local `main` before building playtest jars. An explicit version increase in the same push takes precedence.

### Extrude burst and Creative HUD

Select two different materials, leaving one outward destination occupied. Send 96 upward wheel steps and 95 downward steps in a single client tick. Check that Use stays unavailable while pending, the rendered distance settles at +1, and Resources reports one placement and one skipped block. Turn the camera, then scroll down two steps and verify two removals. Creative hides material counts, stock and refunds. In Survival, check costs against the world and inventory after apply and undo. Repeat with a changed hover group before another selection to verify the server rescans on click.

## Preview performance

Run PreviewReuseTest and ExtrusionTest on Fabric 26.3. To repeat the synthetic connected-face benchmark, set WORKSHOP_BENCHMARK=1 in the environment and run the Gradle task `:26.3-fabric:test --tests '*SurfaceBenchmark' --rerun-tasks` through the workspace build wrapper. Read SurfaceBenchmark's XML standard output. Each size has 15 warmups and 31 timed full searches over an in-memory wool plane, then 100,000 membership checks. These measurements exclude Minecraft world access, serialization, network latency, rendering and server click validation. Compare like-sized fixtures and avoid timing gates in CI.

SurfaceSamplesTest reopens storage across page boundaries and checks face, mode, material, player and dimension isolation. BrushUpgradeTest covers independent lock and preset lifetimes. The NeoForge survival_brush_samples case paints a gradient, visits another surface, clears the cache and selects the changed endpoint. Expect the original white-first palette. Lock overrides another face until unlocked.

PreviewBindingTest changes one part of a quote at a time, including replacement with an equal but distinct stack. StrokePalettesTest checks lock priority and per-mode drafts. JournalAccessTest verifies corrupt history preservation, backoff and recovery. EngineTest covers a skylight, a missing chunk and replay. See [persistence benchmarks](persistence-performance.md) for the opt-in timing run.

FillTest covers all six directions, multiple runs, open columns and adjacent stops. The survival_mallet_fill server case removes a stop after preview and verifies refusal before a paid retry, undo and redo. The scripted brush check exercises Space, V and a remapped comparison key.
