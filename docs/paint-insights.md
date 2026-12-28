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

Run `java --class-path <release.jar> scripts/PaintApiSmoke.java 26.3-fabric` from the project root, substituting the matching target. The fixture consumes the public interface without the development classpath. The JUnit suite covers all patterns, catalog and supplied faces, unsupported IDs, seeded choices, group span, texture and orientation.
