# Study a palette without opening the Paintbrush

Compile against the matching Block & Brush jar. The versioned Java entry point lives in the brush package so the implementation can share the same shade tests as the picker. It has no game bootstrap, tool, AI or loader dependency.

```java
import net.j40climb.mallet.brush.PaintInsightsV1;

var row = List.of("minecraft:stone_bricks", "minecraft:stone", "minecraft:gold_block");
var study = PaintInsightsV1.analyze(row, "patches", 42);
var wall = PaintInsightsV1.sample(row, "patches", 42, 4);
```

* Pass one to nine catalog faces. Preserve the order the player selected. Each pair uses zero-based input indices. Unknown colors fail explicitly. The first face anchors each automatic alternative. Use `patterns()` to discover the native pattern names. Alternatives use the matching pattern's style choices, the Creative catalog and a five-slot target. A sparse pool can produce shorter rows.
* `shades` reports RGB, OKLab L/a/b and shape. Positive pair lightness change means the second shade is lighter. Tint distance measures displacement in a/b. A close shade can still have different grain. A value accent offers a change of hue at similar brightness. Natural span describes color alone. Inspect shape independently. Subtle neighbors also need compatible shapes and quiet texture scores.
* `subtleGroups` walks from dark to light, assigning each face to the nearest group with a direct neighbor and a valid span across every member. This diagnostic grouping prevents a long chain from pulling opposites together. A separate group may be an intentional focal accent. Preserve pinned order and consider an intermediate shade if the goal is a smooth transition.
* The default catalog contains vanilla reference tones. Check `textureKnown` before interpreting texture metrics. Missing contrast uses a neutral placeholder that passes the filter. A caller with resource data may supply `Pigments.Faces` using the four-argument overload. Pair measurements use the Subtle matching tone. The automatic rows retain each style's own rules.
* `sample` runs the real stroke planner on a 24 by 12 vertical wall with an opening and an eave. It uses the given row, size and seed with default tuning, reach four and full intensity. Read slots left to right from the top. The opening uses -1. Identical materials resolve to their first slot. This is a placement comparison using reference colors. It cannot predict final lighting, directional placement, inventory, or the appearance of the player's resource pack.

For a quiet background compare the same row and seed under random, patches and blend. Count isolated cells and neighboring changes, then check the work from a normal viewing distance. Ground, runoff and shadow need geometry to motivate their distribution. A low edge count alone cannot tell you whether the treatment reads well.

## Ask the loaded client

Call `net.j40climb.mallet.client.PaintAtlasV1.describe(row)` from a Minecraft client tick. That overload studies the north side at seed 42 and size 4. Use `describe(row, direction, seed, size)` for a specific direction. Check the registry and supply one to nine valid choices. Keep this entry point off the dedicated server. The public report uses ordinary Java records. A consumer can pass it through Gson unmodified.

The existing Block & Brush sprite loader measures the block atlas during stitching. The query uses the same SwatchFace implementation as the Paintbrush. It reads attached metadata for plain sprites, resolves tinted and weighted appearances once per cached face, and drops the face cache on the next request after the model set changes. Tint uses the inventory color. The API never opens the editor or reads the player's inventory. The default reference surface excludes falling blocks from automatic suggestions.

* `study` gives original order, pair relationships and native alternative rows for Blend. `textures` follows input order. Check `textureKnown` before using deviations, edge strength, direction, scale or motif. `groups` resolves group indices to names. `largestStep` compares consecutive values in lightness order and is absent for a single swatch.
* `subtle` resolves four material roles from direct neighbors of the pinned base within its bounded group. A role can reuse the anchor. A consumer can keep these final block choices in a design without copying the atlas or reproducing affinity weights.
* `patterns` compares the same requested row with every native pattern. The window leaves 272 cells and 500 shared edges. Isolation means no matching four-way neighbor among at least two valid neighbors. The counts are per input slot. A low count can also mean flat coverage.
* `PaintInsightsV1.describe(row, seed, size)` is the offline reference equivalent. Its catalog does not contain live grain measurements. Use the client API to judge texture.

Run `java --class-path <release.jar> scripts/PaintApiSmoke.java 26.3-fabric` from the project root, substituting the matching target. The fixture consumes the public interface without the development classpath. The JUnit suite covers all patterns, catalog and supplied faces, unsupported IDs, seeded choices, group span, texture and orientation.

## Choosing a finish from an artistic request

Call `PaintAtlasV1.catalog()` to discover version 1 materials and their candidate rows, treatments with purpose, counterexamples and native pattern, and the cell budget. An agent can interpret “barely any contrast” as quiet and “dark at the bottom and pale at the top” as lighten_up. The player never needs the identifiers. Use describe for an optional comparison of candidates. The catalog contains no player or world data.

Call `PaintAtlasV1.plan("warm_limestone", "lighten_up", new int[]{0,0,0, 0,1,0}, List.of())` on the client thread. Pass only eligible solid masonry as ordered, unique local triples, each axis within ±128, up to 16,384 points. A fade needs two or more elevations. The result stores the measured mix and one zero-based slot digit per point in input order. Save the entire layout for exact replay. On resize provide that same material and treatment's prior mix to pin the colors. Pass an empty mix to reselect from loaded north faces on a style change. The caller owns placement, protection and undo.

Quiet and balanced use direct neighbors of the anchor in its measured group and may stay uniform when no safe neighbor exists. Expressive can include a darker accent. Fades order the entire row by measured lightness. Block & Brush determines weights, size and seed and runs the native pattern on local coordinates. The API does not equip a brush or edit a world. `PaintIntentV1.plan` without a face source is an offline catalog check only.

## Selecting a pattern, a face and colors

`catalog()` also describes all eight patterns, when to avoid them, color shifts, supported plain solid endpoint blocks and face selectors. Use `PaintAtlasV1.compose(material, intent, pattern, surface, tint, endpoints, xyz, savedMix)`. Pattern and tint accept an empty string. An empty pattern uses the intent default, or a bottom-to-top gradient when given two supported endpoints. Horizontal travels west to east, or north to south on the west/east faces. Give endpoints in travel order, for example `List.of("minecraft:blackstone","minecraft:moss_block")`. The brush fits intermediate stops from measured faces. A tint instead remaps the treatment into moss, warmer earth or cooler stone. Keep a saved mix only for the exact same intent, pattern, tint and endpoint pair.

Pass the ordered positions of one semantic part, such as a roof. Surface selects within that part. Cardinal, top and bottom selectors use the nearest block per parallel sightline. Outside combines the four side views. A dash in slots means leave the underlying block alone. The weather patterns also leave unmarked cells alone. Shadows and runoff can see only the supplied geometry. This models a bounded design, not occlusion by other objects or the entire world. All block edits still affect whole cubes.
