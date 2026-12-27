# Paintbrush color and palette architecture

[Mod architecture](ARCHITECTURE.md#brush-previews-and-saved-treatments) · [Testing](docs/testing.md)

A **face** is a block choice with an orientation. A **hue column** helps the player find a face. A **palette** is the ordered list of faces a pattern can place. The browser groups faces for navigation. Automatic matching searches eligible faces across all columns, so two neighbors on opposite sides of a hue boundary can still share a palette. See [the editor lifecycle](ARCHITECTURE.md#what-survives-an-interaction) for what persists across clicks, selections and saves.

| Question | Code to start with |
| --- | --- |
| Can this face appear here? | [Pigments](src/main/java/net/j40climb/mallet/brush/Pigments.java) and [SwatchFace](src/main/java/net/j40climb/mallet/client/SwatchFace.java) |
| Which pixels determine its color? | [SwatchSample](src/main/java/net/j40climb/mallet/client/SwatchSample.java) |
| Which hue and shade does it belong to? | [BrushColors](src/main/java/net/j40climb/mallet/client/BrushColors.java) and [BrushAtlas](src/main/java/net/j40climb/mallet/client/BrushAtlas.java) |
| Where is it drawn? | [BrushGrid](src/main/java/net/j40climb/mallet/client/BrushGrid.java) and [BrushColumn](src/main/java/net/j40climb/mallet/client/BrushColumn.java) |
| Which faces can accompany the sample? | [PaletteAffinity](src/main/java/net/j40climb/mallet/brush/PaletteAffinity.java) and [PaletteMatches](src/main/java/net/j40climb/mallet/brush/PaletteMatches.java) |
| Which palette wins, and how do pins change it? | [SurfacePalette](src/main/java/net/j40climb/mallet/brush/SurfacePalette.java) and [PaletteBuilder](src/main/java/net/j40climb/mallet/brush/PaletteBuilder.java) |
| What happens when I press Shuffle? | [BrushPalette](src/main/java/net/j40climb/mallet/client/BrushPalette.java) chooses a seed and calls the shared generator. |
| Where do the chosen blocks go? | [Patterns](src/main/java/net/j40climb/mallet/brush/Patterns.java) |

## Eligible faces

`WorkshopStates.materials()` supplies the eligible items. The shared candidate pass in `Pigments` removes Creative-only items in Survival and command-only petrified oak slabs in both modes. A newly sampled restricted block uses its ordinary counterpart. Explicit saved rows, world edits and item payment stay independent. The picker expands them into the distinct visible faces for the selected orientation. Stairs, slabs and walls keep their parent mappings. `Pigments.colorSource` checks explicit family mappings first and resolves newer families against registered parents in the same namespace. Mapped shapes inherit the parent's complete measured profile while placement, stock and payment use the actual chosen item. Leaves use the side sprite with Minecraft's inventory tint.

Before expanding rotations, `SwatchFace.allowAutomatic` excludes infested blocks from automatic palettes in every style. All styles except Natural also skip block entities, signal sources and states with triggered, powered or lit properties. This keeps a quiet-looking machine face from placing a working device. It can also exclude decorative faces such as the side of a beehive. Natural allows those mechanisms. Existing pins, samples, manual choices and saved rows keep their faces. Every client generation path uses the same candidate filter, including single-swatch Shuffle and fallback neighbor searches. Manual browsing keeps its own placement rules. Each editor caches texture profiles by measured sample identity. Support, source, orientation, transparency and resource changes replace the face provider. Inventory and style eligibility stay live.

Automatic log and stem swatches carry a registry-validated axis. Walls use Y, floors and ceilings use X. The client measures the visible side. The server catalog uses the equivalent bark tone as its estimate. Both keep the original item ID for placement and inventory. On a differently oriented surface the placement resolver turns a side swatch if its axis points out of the surface. For a bare log ID, the first selected cell determines whether the swatch shows rings or side grain. A non-log reference shows rings. A log reference supplies its visible face. The planner resolves that choice once for the stroke, then turns each log relative to its selected surface. It retains an existing axis only when it already shows the requested side. Explicit side swatches still specify their preferred axis.

`BrushPreferences` stores independent Transparent blocks and Stairs & slabs toggles in the instance config. Both default off. The latter lets `SwatchFace` pool full blocks, stairs and slabs for matching, Shuffle and Edit block while keeping other shapes separate. Existing pins and saved palettes retain their choices. On a vertical wall `WorkshopStates` places new stairs upright with the high half opposite the outward normal and new slabs in the bottom half.

The same pixel pass records whether a face has any non-opaque pixels. `SwatchFace` applies the preference to the automatic companion search and the color browser. Changing the preference invalidates cached choices and rebuilds the unlocked current palette. Saved palettes keep their original faces. An excluded anchor for a new suggestion is replaced with the closest eligible color.

## From textures to OKLab

On initial load and resource reload, `SpriteLoaderMixin` measures every block sprite before mip generation. Each `SpriteContents` owns its raw `SwatchSample`. A single alpha-weighted histogram supplies the linear RGB average, OKLab lightness and chromatic variances, contrast and two-color analysis. Every original pixel participates, including every animation frame with equal weight regardless of playback duration. Fully transparent pixels have zero weight. Contrast uses the standard deviation of OKLab lightness scaled by eight and capped at one.

`SwatchSample.edgeContrast` measures local changes that a histogram misses. It is the root mean square of the OKLab distances between side-by-side and vertically adjacent pixels. Each pair counts once within its animation frame, weighted by the lower alpha. Transparent gaps contribute no edges. Variants are normalized by their possible pair count before applying model probability. The same pass handles the original sprites and tinted faces, retaining one row of neighbors and reusing each distinct color conversion. A face with no visible pairs scores zero. Automatic matching combines this signal with the standard deviations of lightness and color. The three components form a texture vector. Its Euclidean distance measures compatibility between faces. Its length measures how much the face varies. Neither measure changes hue groups.

The same scan also measures texture structure. Horizontal and vertical edge energy give a signed grain direction. Edge energy relative to overall variance estimates feature scale after normalization to a 16-pixel face. Both signals fade on flat faces.

[SwatchMotif](src/main/java/net/j40climb/mallet/client/SwatchMotif.java) folds the lightness of every frame onto a shared 16×16 grid. It skips the outer two pixels on each side so tile borders have less influence. With at least half the interior bins visible, it compares reflections and half-turns around the center. A strong, high-contrast symmetry lowers the priority of a repeating design. Asymmetric patterns can still pass, and an engraved building block can score like a machine panel. This preference uses pixels alone. The picker keeps both available.

`SwatchFace` reuses the raw profile for a single untinted face. For tint or weighted model alternatives it combines source pixels after tinting, normalizing each sprite by area and applying model probabilities. A higher resolution cannot give one variant extra votes. The most frequent sprite represents the face in the strip. The resolver takes the first matching culled quad, then an exposed quad, then the particle sprite. It does not composite multilayer models. Replacing the model set invalidates the editor's derived profiles and suggestions.

OKLab describes perceptual lightness `L` and two color axes `a` and `b`. Chroma `hypot(a, b)` measures how vivid a color is. Hue comes from the angle `atan2(b, a)`. Color comparisons use Euclidean distance in OKLab. Squared distance preserves the same ranking.

### Multicolor faces

`SwatchSample` uses deterministic weighted two-means clustering for up to 50 iterations. It accepts a split only when each component has at least 2% of visible weight, the distance in the a/b plane reaches 0.035, and total distance reaches 0.07 after scaling lightness differences by 0.15. This prevents shading alone from creating an accent.

A component with chromatic deviation above 0.055 uses its most frequent pixel. When the larger component weighs less than 1.25 times the smaller, a coherent component can take precedence over a diffuse one. A share of at least 60% determines dominance. A blended average counts as visible when at least 12% of the weight is within 0.035 of that average, with lightness differences scaled by 0.45.

The browser assigns one primary color to each face. It uses the main component when dominant or when the average is absent from the actual texture. Otherwise it uses the average. Accent matches remain metadata. Bright flecks alone cannot put an ore into an extra column.

## Hue and shade navigation

1. Assign neutral faces when chroma is below `max(0.027, 0.02 + 0.02 × L)`. Use the six hue families below for all other faces. A primary assignment is independent of the other eligible faces.
2. Split each column at lightness values 0.825, 0.68, 0.51 and 0.34. Each shade tile shows the real face nearest the mean of its distinct sampled colors. Repeated colors have one vote.
3. Compact empty shade rows independently. Divide the available width evenly among populated columns. A shade tile reveals a location in the continuous column. It never partitions the block grid.

[BrushHues](src/main/java/net/j40climb/mallet/client/BrushHues.java) measures the angle in the OKLab a/b plane. Intervals include the lower endpoint and exclude the upper.

| Family | Hue |
| --- | --- |
| Red | 348° through zero to 33°, except the light pinks below |
| Orange and brown | 33° to 78° |
| Yellow | 78° to 123° |
| Green | 123° to 168° |
| Blue and teal | 168° to 295° |
| Pink and purple | 295° to 348°, plus 348° through zero to 12° when L ≥ 0.65 |

### Limited overlap

A face may appear in one adjacent chromatic column using its primary color. The browser counts distinct eligible non-neutral RGB colors once, irrespective of the number of blocks sharing a texture. It ignores the face's own color.

1. Among the five nearest colors, require two from the same adjacent column within 0.025 OKLab distance. If both columns qualify, choose the one with the closest match. RGB breaks distance ties.
2. Otherwise, within 3° of a boundary, require two distinct colors across that boundary within 0.015 in the a/b plane. This lets lighter and darker shades meet even when their lightness differs substantially.

The second appearance is for browsing only. It cannot create a shade tile, vote for a representative, repeat in search, or increase the chance of automatic selection. A grid click stays in that column and highlights the closest existing shade. Explicit jumps and search results reveal the primary column. Filtering can remove the support for an extra appearance without changing a face's primary color.

### One compact grid per hue

`BrushGrid.arrange` starts with lightest first. For N faces, the width limit is `min(9, ceil(sqrt(N)))` and the row count is `ceil(N / width)`. Divide N by the row count and distribute the remainder one face at a time, starting at the top. Each row is centered and contiguous, including across large color changes. For example, 18 magenta faces occupy rows of 5, 5, 4 and 4. Empty slots only pad the outside of a row in the nine-slot backing array.

Within a row, muted colors start on the left and vivid colors on the right. Neutral rows use the cool-to-warm b axis because their chroma is small. Face ID breaks ties. The selected block and the input order do not drive the sort.

For chromatic columns, the full column's chroma range sets a single horizontal scale. Up to four passes consider swaps within the same row or across adjacent rows. A swap must improve the combined score for the two axis targets and mean squared OKLab distances to occupied left, right, upper and lower neighbors. The score uses the centers of the drawn tiles. When two rows differ in width, each of the two overlapping neighbors contributes half its usual weight. Each face must stay within 0.035 lightness of its slot's **original** occupant, so successive passes cannot drift. The algorithm stops early when a pass makes no changes.

In the brown column, vivid oranges tend toward the right and muted woods toward the left. A pumpkin can move one row to sit near other oranges. The layout uses the same scoring for every chromatic column.

### Editor behavior

`BrushLayout.Square` supplies the same 18×18 drawing and click bounds for patterns, swatches and square buttons. A 16×16 sprite leaves one pixel on every side for an outline. Visible sprites start at the text edge. The outline extends one pixel into the margin. Hue clusters stay centered. In the sidebar, each Saved row is one target with swatches on the left and the pattern under the star on the right. Nine-swatch rows close the gaps between sprites to fit the pattern. Hovering reveals Edit and Remove over the right end without shifting the swatches. All saved keeps the pattern next to its swatches when it fits.

The upper row shows `BrushPalette.locked` in the same nine positions as the swatches below. Each active, unpinned slot shows **A**. Unused positions are blank. Both rows share the pin mask in snapshots and saved presets. Choosing an upper slot regenerates the automatic positions. Right-clicking a stop removes its pin and regenerates from the remaining stops. Removing the last pin retains the displayed swatches. Right-clicking an A removes that slot and compacts both rows. Right-clicking a blank appends one automatic companion. Left-clicking a blank opens the picker before appending.

`PaletteBuilder.anchored` fills each gap between stops with the existing OKLab gradient, independent of the placement pattern. Outer slots draw from the nearest stop’s style-specific pool. A single stop shares one pool between the two sides, alternating outward. When there are too few distinct choices, the result compacts. Explicit stops move with their swatches in the original order. The editor follows the selected stop. Shuffling rerolls those choices using the palette seed.

The working strip and single-swatch editor share nine fixed slots. A filled swatch opens the inline browser at that slot. Any empty slot targets the end of the list. Choosing a color appends and pins it, while backing out leaves the draft unchanged. Right-clicking a filled swatch removes it and shifts subsequent blocks and pins left by one position. A palette retains at least one block. These edits preserve the pattern and noise. Clicking the selected swatch again toggles a local pin without requesting a new world plan.

`BrushColumn` keeps the arrangement fixed while the player browses the same hue. The first row sits just below the shade tiles. Scrolling only changes the viewport. Clicking a face keeps the offset and moves the highlight. The row that opened the editor determines whether a pick regenerates automatic slots or replaces a single swatch.

The Edit block search indexes the same eligible faces as the browser using localized names and IDs. It is scoped to the open editor. Selecting a result clears the query and uses the usual stop or single-swatch action, then reveals the face in its primary group. A focused field consumes movement keys. Search text and scroll position are client UI state and never travel with a palette.

`BrushLayout.GridScroll` gives search and hue browsing separate offsets. Drawing and hit testing stop at the divider above Reset and Apply. Header status updates leave the viewport size unchanged. `SwatchFace.drawStrip` shares tile rendering across the HUD, working palette, comparisons, editor, saved palettes and Materials.

## Automatic generation and placement

The unit of work is a selection. **Palette** answers which faces belong together on that surface. **Pattern** decides where to place them. For example, pinning Calcite and Tuff at either end creates intermediate shades. Blend can scatter those shades in patches, while Gradient can run them down the wall. Returning to a pattern restores its draft for this selection. A new pattern inherits pins and can adapt the automatic slots to its style. Mixed wall samples keep their order until a palette edit.

### Opening a selection

Before generating a palette, J, click and Box look for paint the player previously applied on this surface. The optional `SurfacePaint` on a journal entry stores the exact preset, including editor pins, style and noise. It stores samples for up to eight selected groups with actual changes. Each group records up to 24 positions and up to 24 resulting painted states separately so sparse effects can match from anywhere on the wall. The live selection must have the same selection type and face, comparable size (the smaller is at least two thirds of the larger), at least two thirds of the position samples and at least half the painted states still in place. A match shows the live wall with zero pending changes. Reset and returning to the same settings preserve that state. There is no reconstruction of old strokes from colors.

The history belongs to the player and dimension. Only successfully committed strokes participate. Undo hides a stroke, Redo restores it and history eviction forgets it. Old entries without samples remain replayable. Reopening reads the current world and never applies historical block data. A new effect such as Runoff only proposes changes inside its own footprint.

Unrecognized selections sample the live blocks. The current brush’s most recent settings for the wheel mode can supply placement controls, including pattern and noise seed. If those settings are unavailable, the server checks the newest saved entry for that mode. It falls back to defaults if that entry is missing or unusable. The selected blocks supply the colors. Paint samples a single block. Texture ranks up to five materials by frequency, breaking ties by the clicked item, catalog distance and RGB. `BrushPreset.sampled` pins the first displayed material. A mixed wall keeps its sampled order. A uniform Texture selection requests five steps regardless of area, starting with the sampled face and up to four automatic companions. `BrushSettings.automaticPalette` starts with palette seed zero and `Style.initial(pattern)`. A fresh Blend starts on Subtle. A new selection that inherits Runoff starts its automatic strip on Dark.

Left-clicking to add a surface or reopening J over the selection or sky keeps the matching draft, including explicit unpins. In Surface, J on an unselected block starts a new sample and drops the previous per-pattern drafts. Saved presets travel with the brush. Roof treatments stay with their pieces. Earlier per-mode locks appear as saved choices when space permits. Earlier per-face sample files remain untouched.

### Client and server agreement

For an automatic draft the server sends a provisional catalog result with a request for live colors. The client computes the opening strip using the measured faces and generator used by the sidebar. If the strip changes, the client waits for a validated replacement before displaying terrain, opening J or acknowledging the revision. Each new automatic draft requests live colors once. Only the matching revision with the original anchor and unchanged controls accepts a proposal. A late reply returns the existing snapshot and leaves its confirmation intact.

The server still computes the plan and checks materials, permissions and world state. Mixed samples, explicit choices and stored palettes bypass automatic replacement. The reference catalog remains available to server-only operations and construction tools.

### Automatic palette styles

Mushroom caps and stems use their exterior sprites. The six flags for hidden faces belong to connection resolution and exact world history. An interior exposed by breaking a neighbor is not a paint rotation.

The [pattern table](#placing-the-chosen-faces) lists the styles for each icon. Cycling styles regenerates automatic slots with the current palette seed and preserves pins, the requested size, pattern and placement seed. A short single-pin Texture palette can regain missing slots when switched to a broader style. Saved presets and Palette Undo include the style. Older presets without a style keep their blocks and use Natural for future edits.

The generator searches eligible faces across hue columns, subject to support and inventory checks. Natural normally compares the dominant component when clear, falling back to the average. Subtle and Value use whole-face averages where available. `BrushColor.Pick` retains a deliberately chosen accent as the reference, even when the browser reopens on the primary group.

- **Natural** uses a broader color range. The base distance combines OKLab color and texture distance in quadrature. If either face has chroma below 0.025, limit the pair to 0.15 lightness, 0.045 tint distance and 0.048 maximum chroma. Otherwise allow up to 0.20 lightness, 42 degrees of hue and 0.095 chroma difference. The lower chroma must be at least 35% of the higher.
- **Value** draws the same quiet companions as Subtle with the same seed. With one reference it replaces one outer automatic companion with a contrasting tint at least 0.045 away, within 0.03 lightness. The stronger chroma must be at most `max(0.07, weaker chroma + 0.02)`. No extra accent is needed when a contrasting pin already exists. When no eligible accent fits, keep the quiet draw.
- **Subtle** is the default for Blend, Patches and Random. Neighbor lightness tolerance starts at 0.09 and gains up to 0.035 as adjusted tint distance falls from 0.035 to zero. Closely related tints also reduce the lightness penalty by up to half. The tint allowance starts at 0.035 plus 25% of the weaker chroma capped at 0.10. Add 0.015 at equal lightness, tapering linearly to zero at 0.06 lightness difference. Intermediates can bridge wider gaps. The whole row spans at most 0.18 lightness and 0.07 tint. When one face has chroma below 0.025, the other stays below or at 0.048. Near gray, tint and texture compatibility weigh more than lightness.

Both quiet styles check three independent per-face limits in OKLab. Chromatic deviation above `min(0.035, 0.018 + 0.24 × face chroma)`, lightness deviation above 0.10 or RMS neighbor contrast above 0.125 disqualifies an automatic candidate. Use the original measured pixels, including tint. These limits apply to accents and gradient candidates too. They leave explicit picks, saved swatches and the browser intact.

### Growing and comparing palettes

1. **Check each pair.** `PaletteAffinity` evaluates the same two eligible faces in either order. The span and distance are reciprocal. The available stock, other neighbors and pins can still make the two starting points produce different rows. For chromatic faces, Subtle and Value give the radial change in chroma 40% of its usual length while keeping the angular component. Near gray the score emphasizes the full tint difference. The whole-row tint limit uses unadjusted distance. The ordinary pair distance includes a penalty of `0.07 × (motif A + motif B)`.
2. **Group equal colors.** `PaletteMatches` gives each RGB one draw. Only the best-scoring faces for that RGB share its chance. The live client identifies a visible texture by its atlas sprite and resolved tint. Automatic choices skip textures already present, including pins. Two distinct textures on one block can coexist. Identical bark on different items counts once.
3. **Grow a row.** A candidate must fit the span against every member. Quiet styles also require a direct neighbor. The cost is 55% distance to the closest direct neighbor and 45% mean distance to the row. The first draw takes the lowest cost. Seeded draws sample by `exp(-cost / temperature)` with temperature 0.045 for Natural and 0.025 for quiet shades. Some alternatives also penalize repeating grain.
4. **Compare complete rows.** With one anchor, at least three automatic slots and at least three candidate color groups, compare the initial draw with up to twelve alternatives on the first preview or two on Shuffle. On the first Subtle or Value preview, each alternative starts with a different eligible direct neighbor in distance order. Later slots can follow a different path from there. Shuffle keeps the seeded draws. Prefer the longer row first. For equal lengths the lower `SurfacePalette.cost` wins. Value applies its accent after this comparison.

| Contribution to row cost | Weight | What it measures |
| --- | ---: | --- |
| Tint | 35% | Separation on the two OKLab color axes |
| Lightness | 20% | Differences in perceived brightness |
| Texture compatibility | 15% | Differences in contrast, grain direction and scale |
| Repetition | 15% | How closely each new texture resembles its most similar predecessor |
| Transitions | 10% | OKLab jumps between consecutive shades |
| Distractions | 5% | High contrast and centered designs, especially in early slots |

Quiet rows favor a lightness step of 0.034 and penalize near-duplicate colors within 0.032 OKLab distance. The tint cost drops by up to half at equal brightness. A change in grain direction or scale contributes 35% of its normal distance when comparing texture compatibility. The repetition penalty combines very close shades (70%) with similar grain (30%) and rises further below 0.003 OKLab distance. The quiet row score also rewards a small amount of directional grain when it follows the anchor’s tint.

These are coefficients on normalized costs, independent of placement percentages. The first three terms compare every pair. For a five-face row, comparisons of the anchor to successive companions have weights **5, 3, 2, 1**. Other pairs each have weight 1. This keeps four similar companions from pulling the result too far from the starting face.

### When grain changes the result

A smooth wall often has several candidates that look almost identical at building distance. For Subtle and the quiet part of Value, `PaletteMatches` checks whether any eligible group is closer than `SurfacePalette.SAME_SHADE` (0.003 OKLab) to the anchor. If so, an alternative draw can favor a directional texture for its last companion. The ordinary draw still competes. Both go through the same whole-row score.

`SurfacePalette.grainFit` combines tint and brightness as `hypot(tint / 0.04, lightness difference / 0.14)`. The bonus falls to zero at a combined distance of one. It also decreases when the anchor itself has strong grain. This lets stripped acacia compete with a second nearly identical copper shade, or stripped pale oak with smooth quartz. Neither pairing is guaranteed. The score uses the measured face, so changing the resource pack can change the result.

### Pins and Shuffle

`PaletteBuilder.anchored` treats each pinned **position** as a stop. Pinning the same face at both ends preserves both endpoints. The generator reserves their texture and skips it when filling automatic slots. It interpolates each gap in OKLab and draws outer slots from the nearest endpoint. Natural favors compatible texture. Subtle and Value use quiet gradients, reserving any accent for an outer automatic slot. Exhausted choices leave a shorter strip with the pins in order.

For a multi-swatch palette, `BrushPalette.shuffle` builds the generator once for the current pins, style and eligible stock. With no pins it uses the stored starting face as the anchor. It tries up to 16 successive seeds, skipping unchanged strips and results shorter than two. A different set of swatches wins immediately. If only their order can change, it uses the first such result. Otherwise the palette stays put. A pinned single swatch stays fixed. An unpinned single swatch uses the style-filtered candidate pool.

### Placing the chosen faces

| Pattern | Palette styles in cycle order | Placement |
| --- | --- | --- |
| Blend, Patches, Random | Subtle, Natural, Value | Cover the selection using the pattern’s distribution. |
| Gradient | Dark, Light, Value | Map the ordered strip along the selected axis. |
| Shadow | Dark, Deep | Shade under ledges. Noise varies depth by column within the reach. Turning it off gives the full reach. |
| Overgrown (`ground`) | Moss, Earth | Follow the base of the selection or the roof eaves. |
| Runoff | Dark, Light, Moss | Start streaks across the bottom of framed openings. |
| Solid | No style button | Use one face. |

The first style in each cycle is the initial choice. Placement reads the resulting ordered strip, so a manually chosen endpoint always wins.

A fresh mixed wall uses the `SAMPLED` scheme. Its measured order survives pattern switches until a palette edit or shuffle. Only the first slot is pinned. A uniform wall starts with an automatic palette.

Directional styles extend outward from the outermost pins. Dark, Deep and Light target −0.21, −0.36 and +0.23 OKLab lightness, retaining 80% of the anchor tint. Moss and Earth aim toward green and warm brown. Each step must advance along the color path. Lightness must also move in the intended direction for shading. Quiet texture, inventory, support and unique face checks still apply. Missing candidates shorten the row. A pair of pins uses the ordinary interpolation between them.

Palette Shuffle changes automatic materials. Pattern Shuffle changes the placement seed. With the same geometry, pattern settings, seed and slot count, replacing a swatch preserves its layout in Blend.

With Noise on, current Blend maps a world-space field to descending slot shares. For two or more swatches, the primary share is `max(0.45, 0.75 − 0.06 × count)`. The remaining slots receive descending weights, with one extra share for the second swatch when there are at least four. Five swatches target **45%, 25%, 15%, 10% and 5%**. A finite wall can differ. One swatch covers the whole surface. Older presets without tuning retain their earlier distribution.

With Noise off, Blend uses one continuous contour. Smooth Patches uses up to four spaced centers determined by area and placement seed. Changing the selection can move those centers. Noisy Patches samples world coordinates. Overgrown uses the lowest selected cell per horizontal coordinate and roof eaves. Noise breaks up its upper edge while preserving a continuous wall base. Earth favors moderate pixel contrast without strong directional stripes. New Runoff drafts have six blocks of reach. Existing saved values survive loading. Noisy streaks combine a shared moisture field with a stronger independent sample at each sill. Their intensity falls toward the tip. Noise off keeps the smooth fade.

## Regression checks

- `SwatchSampleTest` checks pixel measurement, grain and symmetry. `PaletteAffinityTest` covers reciprocal scoring, variety and anchor influence. `PaletteBuilderTest`, `StrokePalettesTest` and `BrushPaletteTest` cover generation, sampling and style changes. `PatternsTest` checks placement.
- `BrushColorsTest` and `BrushLayoutTest` cover hue boundaries, compact rows, stable scrolling and geometry.
- Run [Brush Studio](docs/testing.md) with `-PaletteOnly` to check the live atlas, editor controls, saved treatments, preview and placement.
- Use `-PaletteBenchOnly` for the twelve example sets. On 26.3 Fabric, 61 starting cases × 257 seeds give 15,677 generated palettes. A second check covers 15 starting blocks × two styles × 257 seeds, giving 7,710 five-slot draws. The runner checks that each style and starting block has every seed from 0 through 256. The shorter editor check uses seeds 0 through 32.
- `BrushHistoryTest` and `PaletteHistoryPlaytest` verify both orders of Pattern and Palette Undo across Load and Reset. The Survival material freedom GameTest checks connected mushroom blocks, attachments, inventory, duplicate confirmation and replay.
- Use `-WeatherWalls` to compare ten applied styles and verify draft switching, reopening the editor, saved presets and mushroom placement.
- Use `-SurfaceWalls` separately for first-palette comparisons. [SurfaceWallsPlaytest](src/playtest/java/net/j40climb/mallet/client/SurfaceWallsPlaytest.java) opens a fresh Creative brush on twelve supported 31×17 walls, fixes only the layout seed, applies the opening Blend and checks all 527 cells against the server before capture. Keep the camera, game version and resource pack fixed. A change to both generation and placement affects the same screenshot.

### Reading a comparison

Compare seed zero separately from the later draws. For each starting block, count the other reference textures present in that first strip, then count how many different reference companions appear across all seeds. Compare versions over the same seed range. A generated seed is one trial. A click on Shuffle can skip several trials.

The reference sets request their original sizes. The wall captures always request five slots. For example, the Smooth Quartz reference has four entries, so it can lose one companion in the benchmark while a five-slot wall still contains both pale oak textures. Check the applied block counts as well as the swatches. Moving the same texture from the fourth slot to the third can make it much more visible.
