# Builder’s Workshop

Build a white wool wall and a white wool roof that touch. Preview a red wall and apply it. The roof stays white because the Mallet remembers which blocks belong to each piece.

Builder’s Workshop is a standalone Minecraft Java mod for Fabric and NeoForge on **1.21.1, 26.1.2, 26.3 and 26.4**. Install the matching mod on the server and client. Fabric also requires Fabric API. Hammer and Building Wands are optional and run separately.

## Try a wall and roof

1. Hold a **Mallet** in your main hand and 55 white wool in your offhand. Face the direction you want the roof to run.
2. In **Outline**, left-click the ground at the start of a five-block row and right-click its end. Choose **Extrude**, left-click the top face of the row, scroll to +3 and right-click to make a four-block-high wall.
3. Face along the planned ridge. Select **Roof** and left-click each end of the top row. The default gable extends one block beyond the wall on each side. Right-click to build.
4. Switch to a **Paintbrush** and put 20 red wool in your offhand. Choose **Paint** and right-click the wall. Check the preview and click **Apply**. You get 20 white wool back.
5. Choose **Undo** from either tool. The entire wall turns white again. **Redo** repeats the same edit.

Aim to preview a Mallet edit, then right-click once to build. The Paintbrush opens a separate editor before applying paint.

The inventory and hotbar use 16×16 icons for each tool and tier. Held tools, dropped items and item frames use that same artwork on a thin model with flat faces, like a vanilla pickaxe.

## Try a 5×5 hut

Take a basic Mallet and two stacks of wool to a flat area. Keep wool in your offhand while placing blocks. Use **C** to choose each mode, then right-click once the preview looks right.

1. In **Outline**, left-click the four corners of a 5×5 square on the ground. Right-click the first point to close and build the perimeter.
2. Choose **Extrude**. Left-click a top face on the perimeter, scroll to **+3** and right-click to build all four walls together.
3. Face the front wall. Choose **Break**. Left-click the bottom center block, then the block directly above it. Check the two red X marks and right-click to cut the doorway.
4. From above the front wall, face toward the back. Choose **Roof** and left-click opposite top corners of the hut. Check the 7×7 gable, including its one-block overhang, then right-click.
5. Double-tap **C** for **Outline**. Fill the triangular gaps under each end of the roof one row at a time. Use **U** to undo a misplaced piece.

## Controls

Aim at a block up to **30 blocks** from your eyes in Survival or Creative. The Mallet marks the anchor immediately, then draws the whole shape. Looking into the sky or beyond reach keeps the last preview visible. Aim back within reach to build. With a Paintbrush, aim at a piece or connected face to see its outer edges. Moving across the same surface keeps the outline steady. Single outlines just the block. A locked preview keeps the whole selection outlined, including unchanged blocks.

Hold **C**, point at a wedge and release **C** to choose it. Release over the center or outside the wheel to cancel. A click chooses immediately and disables selection on release for that opening. Tap **C** to cycle modes. Double-tap for Mallet **Outline** or Paintbrush **Single**. You can rebind the wheel in Controls. Mode choices last for the player session.

The title and highlighted wedge border match the held tool’s bands. Base tools use copper, reinforced tools use iron and masterwork tools use diamond. The highlighted label matches the honey color on the Paintbrush tip.

Press **U** or **Ctrl+Z** with either tool in your main hand to undo one complete edit. You can rebind **U** in Controls. Use the wheel for Redo.

Tool confirmations, selection hints and warnings appear briefly above the hotbar and stay out of chat history.

Use `/mallet mode <name>`, `/mallet mode next`, `/mallet undo` or `/mallet redo` with a tool in your main hand. Both `/mallet mode outline` and the older `/mallet mode line` select Outline.

| Tool | Modes |
| --- | --- |
| Mallet | **Outline** draws connected segments. **Circle** builds hollow rings. **Extrude** extends or carves connected groups along the first clicked face. **Roof** and **Floor** place the offhand material. **Break** removes one block or a box between two corners. **Edit** changes existing Mallet walls, floors and roofs. |
| Paintbrush | **Paint**, **Texture**, **Gradient**, **Weather**, **Depth** and **Sample**. Double-tap **C** for **Single**. |

## Mallet

**Outline** is the default. Hold building blocks in your offhand. Left-click the start and right-click the end to build the entire preview in one row. Scroll still cycles your hotbar.

* Left-click additional corners before finishing. Right-click any new endpoint for an open path, or an earlier point to form a hollow loop. Right-click the last point to finish without extending. For one block, left-click and right-click the same spot.
* Press Escape to discard an unfinished outline. Switching tools or dimensions also clears it.
In **Circle**, left-click the center of a horizontal ring. The honey square marks the center and stays empty. Scroll to adjust radius. Left-click a different spot to move the center without losing the radius. Right-click to place a one-block-high ring.

Choose **Extrude** from the Mallet wheel to work on an existing build. It never activates automatically.

1. Left-click the face pointing in the direction you want to extend. The arrow shows the direction. Click the top to build up, the underside to build down, or a side to extend horizontally. This selects matching blocks connected by faces or horizontal diagonal corners. The search follows stacked blocks too. A line or ring can connect to neighboring builds of the same material.
2. Left-click more groups to add them. All groups follow the first face until you apply or cancel. Each group uses the block type you clicked. Purple shows the selection and honey shows what the next click would add.
3. Scroll to change the shared distance. At **+1**, each exposed end gains a copy of its block if the destination is free. **0** makes no change. At **−1**, a red X marks the outermost selected layer for removal. Carving stops at gaps and never removes unselected blocks.
4. Right-click to apply everything in one undo step, or press Escape to cancel. Survival uses matching inventory materials and refunds carved blocks. A single layer can be carved away entirely.

### Roof

1. Hold a building block in your offhand. Left-click the first wall-top corner, then the diagonally opposite corner. The first click sets the base height. The eaves start one block above it. The second click locks the footprint.
2. Scroll through **Gable** (two slopes), **Hip** (four slopes meeting at a ridge or point), **Cone** (round tower), **Shed** (one slope) and **Flat**. Cone fits the same opposite corners and overhang as the other styles. It’s round on a square and oval on a rectangle. Left-click again to change the end point.
3. Middle-click or tap Backtick to cycle **Style → Rise → Overhang → Rotation → Elevation**. Scroll adjusts the honey-highlighted setting. The HUD underlines the current roof style and shows the available settings in cycle order. Flat uses rise for the rim. Only Gable and Shed need rotation. Elevation moves the entire roof vertically.
4. Right-click to build or press Escape to cancel. **Edit** reopens these settings on a built roof. Roofs from older saves retain their original controls.

### Other Mallet controls

Aim at a surface with your building material in the offhand. The Mallet previews blocks at 80% opacity inside a thin, 50% opaque white outline. New builds skip occupied spaces and show the count in the HUD. You pay only for new blocks. Undo leaves existing blocks in place. Edit previews use the materials and orientations of the moved blocks. Red shading and an X on each exposed face mark removals. A plain red outline marks obstructions. The honey arrow shows the facing direction. Check the dimensions and Survival material counts in the upper left. A blocked edit cannot partially apply. Wait for the outline after scrolling. If you click before the updated shape appears, release and click again.

In Floor mode, **right-click** builds the displayed preview immediately. To adjust it first, **left-click** to anchor its position and facing. Walk or fly around the preview, then right-click to confirm it even while looking elsewhere. Keep the target loaded. **Left-click again** releases the anchor and keeps the new placement size. **Esc** cancels the adjustments. Neither action changes the world.

Scroll normally to switch hotbar slots. Only an anchored, resizable preview uses the wheel. Changing tools, opening a menu or changing dimensions ends the anchor.

In **Break**, right-click a block to remove just that block. For a larger cut, left-click the start, aim at the end and right-click to break the previewed box. To inspect it first, left-click the end to lock it. Both corners count. The preview includes the full box, even blocks behind the face. Check the dimensions and count below the controls. From a locked preview, left-click again to change the end, right-click to remove the marked blocks together, or press Escape to cancel. After a cut, the box and its counts clear and the next target is a single block. Air is skipped. Unsupported or protected blocks stop the whole cut. Survival refunds the materials immediately and one undo takes them back.

While adjusting, **middle-click** (Pick Block) to cycle **Width > Height > Move > Width**. The rebindable **Backtick** key below Esc does the same thing. Tap once, release, then scroll. The Mallet HUD groups mouse actions under Controls. Current state shows the mode, dimensions and highlighted setting. Resources counts blocks to place or remove, skipped occupied spaces and unchanged blocks in an edited piece. A blocked edit changes nothing. Only Survival lists material costs, stock and refunds. Dimmed actions become available when the selection is ready. Changing tools or leaving adjustment returns you to Width. Outside adjustment, Pick Block keeps its usual behavior.

| Selection | Scroll up | Scroll down |
| --- | --- | --- |
| Width | Widen | Narrow |
| Height | Taller wall, deeper floor or roof | Shorter wall, shallower floor or roof |
| Move | Push one block away along your horizontal facing | Pull one block closer |

While flying in Creative, left-click to anchor a floor, middle-click once and scroll up to increase its depth. Middle-click again and scroll down to pull the whole preview closer. Right-click to build. Shift remains available for descending.

Floors support Move before placement and in Edit. Edit can also move existing walls and legacy roofs. During sizing, **Ctrl + scroll** cycles presets and **Alt + scroll** changes legacy roof rise. During Move in Edit, **Ctrl + scroll** moves sideways (up for right, down for left) and **Alt + scroll** moves vertically (up to raise, down to lower). Rebind the keyboard shortcut under **Switch Mallet scroll axis**.

For example, aim with a basic Mallet in Floor mode. Left-click and scroll down once to narrow the default 5×5 floor to 4×5, then right-click. Even widths put the extra column on the right. Select the mode again to reset its size.

To change a piece, choose **Edit** on the wheel and aim at any of its blocks. Left-click and scroll to resize. Middle-click twice from Width to select Move. You can combine both adjustments before you right-click. Press **Esc** to discard adjustments. **Undo** reverses the whole edit.

An edit keeps the piece’s identity, paint and openings on surviving cells. New cells use its most common full block. A move spends only the net material difference. If you shrink a painted wall, you receive the actual materials removed. You can resize or move beyond the starting preset while the affected chunks remain loaded. A heavily cut legacy roof may no longer have enough of its gable left to infer its shape.

## Paintbrush

A fresh Paintbrush starts with **Patches** at 45% intensity. Choose **Texture** on the wheel for patches or **Paint** for a **Solid** fill using the first shade. A saved mix keeps its pattern.

**Left-click** a wall, floor or roof to select it without opening the editor. Left-click more surfaces to include them in the same edit, or click a selected surface again to remove it. **Right-click** to open the editor for the selection. For a single surface, right-click it directly. **Middle-click** samples a material for the current selection. On a build made without the Mallet, the brush follows the exposed, connected face of the same material.

**Select** offers **Mallet** for a whole remembered piece, **Surface** for a connected face, **Single** for one block and **Rectangle** for two corners on one plane. A rectangle can cross a window while leaving its opening intact. Press **Esc** to keep the selection locked, then left-click another surface to include it in the same edit. Reopen the editor to check the new preview.

In Creative, middle-click a fresh surface to sample its material. The first swatch is the block you picked. The brush fills **3 swatches** for up to 64 selected blocks, **4** for 65–143 and **5** for 144 or more. Adding a surface updates the automatic mix. Changing the first swatch suggests new companions. Editing the other swatches keeps your custom choices. Solid Paint uses only the first color until you choose a pattern. Single and Depth start with one material.

Hover over a replacement to preview it on the build. Move away or go Back to restore your mix. Click to choose a replacement, then use **Apply** to change the world.

Open a swatch to see matching shades followed by neighboring colors from the wider Building Wands range. Creative includes more reversible blocks such as logs, hay and bone blocks. Survival retains its usual material list.

- In **Paint**, click a swatch to swap or remove it, or use **+** to add a material. A mix can hold up to five materials. Swatches show the targeted block face. The shade picker suggests similar colors first. **Inventory** starts enabled in Survival. The suggested colors use the vanilla block textures, so resource packs can change the result you see.
- Click the current pattern in **Paint** to choose solid paint, organic patches, scatter, blending, a gradient, ground weathering, shadows or runoff. Ground weathering follows outdoor terrain on walls and favors the eaves on roofs. Change intensity, patch size or reach. **Darker** favors darker patch tones. **Shuffle** changes the pattern while keeping the mix.
- **Depth** adds relief independently of color. Choose a preset or set coverage, enable stairs, walls or slabs, and choose automatic or specific shapes. **Similar colors** allows a close material when a matching shape is missing. Try a cobblestone roof with cobblestone stairs. The brush preserves the ridge and points stairs uphill. Vertical walls need backing for slab and wall substitutions.
- **Sample** or middle-click without a selection recalls a piece’s last treatment or suggests a mix based on the targeted block. **Save mix** stores the current settings on the held brush. **Reset** clears its preset. **Recall** retrieves the last applied treatment on the selected Mallet piece.

Scroll to adjust intensity or depth, drag outside the sidebar to look around and hold **Space** to see the original build. Open **Supplies** to check costs and refunds. The **Apply** button shows how many blocks will change. **Esc** leaves the preview locked. Press **J** to reopen it, right-click to apply a finished preview, or use **Clear** to discard it. A changed selection or a trip through a portal requires a fresh preview. If your inventory cannot hold the refunds, make room and reopen the preview with **J**.

Gardening Shears, color-to-material mapping and external storage integrations are planned separately.

## Crafting and progression

For a **Mallet**, place three planks across the top, a plank on either side of an iron ingot in the middle, and a stick in the bottom center. For a **Paintbrush**, stack wool, a copper ingot and a stick vertically.

Upgrade either tool at a crafting table. Put it in the center with four gold ingots around it in a cross. Repeat with four diamonds to reach Masterwork. Both brush upgrades keep your saved mix.

Mallet tiers set the starting dimensions. You can adjust past those presets on every tier. The world height, loaded chunks and block protections still apply. A single preview and undo entry can currently hold up to 32,768 cells.

| Tier | Starting floor and roof | Paintbrush change limit |
| --- | --- | --- |
| Basic | 5×5 | 64 |
| Reinforced | 9×9 | 512 |
| Masterwork | 15×15 | 4,096 |

## Survival and history

The offhand selects the Mallet material and can supply the starting Paintbrush color. The tools can spend ordinary matching blocks from the hotbar, main inventory and offhand. They leave renamed and other customized stacks alone. Supported materials include wool, planks, concrete, terracotta, cobblestone, stone bricks, bricks, dirt and moss blocks. Depth uses dry stairs, single slabs and walls from supported families. Use the exact shaped items for Survival. Containers, ores, gravity blocks, waterlogged and double slabs are excluded.

Broken and replaced blocks return immediately. **Undo requires the matching blocks back.** If you spent them, replenish your stock and retry. Lack of refund space, a conflicting block or a failed permission check can also prevent the entire operation. If another player moved or reshaped your piece, have them undo that change first. A failed undo stays available. Starting a new successful edit clears redo.

History is shared across your tools within each dimension. It keeps up to 100 operations and 16,384 changed cells, evicting whole edits. Structural records survive history eviction. Back up the world, player data and Workshop journal together. The journal cannot guarantee recovery across a server crash between independent Minecraft saves. Verify protection behavior before using this early build on a shared server.

## Development

Read [the edit engine design](ARCHITECTURE.md) for the storage contract, failure boundaries and Hammer reuse. Run the Gradle wrapper with JDK 25 and a Java 21 toolchain for 1.21.1.

```powershell
./gradlew.bat test assemble -PskipPlaytestSync
./gradlew.bat :26.1.2-neoforge:runGameTestServer "-PgameTestFilter=builders_workshop:survival_*"
```

The JUnit suite runs without a game window. The 26.x NeoForge server tests exercise the edit service and brush request handler with a Survival player. Run the server cases with `-PgameTestFilter=builders_workshop:survival_*`. For the 26.1.2 client, use the Minecraft workspace launcher with `-Kind ScriptedClient` and `-Run { ./scripts/test_brush.ps1 -Loader NeoForge }`. Repeat with `-Loader Fabric`. Add `-TravelOnly` to isolate travel and reconnect checks. The standalone run transfers a Survival player between the Overworld and Nether at identical coordinates, checks that selections expire, then builds and undoes a different wall in each dimension. It creates a disposable world and saves framebuffer captures under `.tmp/brush-studio`. Pass `-SodiumJar <path>` to the same script to test a 26.1.2 NeoForge Sodium jar. The script copies it into the disposable instance and checks the loaded version.

Use `-MaterialPreviewOnly -MaterialPreview4K` for a fixed-camera comparison of an empty hand and a Mallet preview against white wool. Repeat with `-Shaders` to copy Iris 1.11.4, Sodium 0.9.2 and Complementary Reimagined r5.10 from the matching 26.1.2 profile into the disposable instance. The test checks the active shader pipeline and checks for red wool color and texture inside the outline. At 3840 by 2160 it also checks that the edge is within one pixel of the five-pixel vanilla stroke. Omit `-MaterialPreview4K` for 1280 by 720. The previous `-WashOnly` and `-Wash4K` names remain aliases.

## Engineering context

[Architecture](ARCHITECTURE.md) · [Integrations](INTEGRATIONS.md) · [Testing](docs/testing.md) · [Ecosystem](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/ARCHITECTURE.md)
