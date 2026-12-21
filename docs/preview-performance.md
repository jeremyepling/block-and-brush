# Block & Brush preview performance

On a 128-block north–south wall, the median wait for a new Extrude preview fell from **1,391 ms to 123 ms** compared with 0.0.45 (`c3ec00c`). Frames kept rendering through much of the wait. The longest gap between frames fell from **134 ms to 18 ms**.

The old point hash gave `(x, y, z)` and `(x, y + 1, z - 31)` the same value. On tall walls this forced repeated equality checks when constructing immutable collections. In the baseline stress recording, `Point.equals` was the innermost Block & Brush method in 1,872 of 5,270 Java execution samples containing Block & Brush code. The longest garbage collection pause was 20.9 ms.

## Shader comparison

Times are in milliseconds. Latency starts at a wheel step, click or aim change and includes the next tick, integrated server response and first completed render call with the matching preview. Frame gaps measure consecutive render completions. Physical display latency is excluded.

| Case | Inputs | Baseline median / p95 | Updated median / p95 | Max frame gap before / after |
| --- | ---: | ---: | ---: | ---: |
| Extrude, 128 columns at +96 to +100 | 24 | 1391.3 / 1458.4 | 123.3 / 133.4 | 134.2 / 18.4 |
| Extrude, 124-column perimeter | 32 | 107.6 / 109.6 | 74.5 / 75.2 | 10.8 / 15.4 |
| Extrude, 1,024-column floor | 32 | 107.9 / 117.0 | 74.5 / 83.1 | 10.1 / 10.0 |
| Extrude, oversized terrain hover | 16 | 166.5 / 200.6 | 124.5 / 133.6 | 34.5 / 9.0 |
| Outline hover | 16 | 151.6 / 158.8 | 124.5 / 125.5 | 10.4 / 9.6 |
| Break hover | 16 | 157.6 / 161.2 | 124.4 / 125.4 | 11.9 / 9.1 |
| Circle hover | 8 | 154.9 / 158.5 | 124.7 / 125.5 | 11.5 / 9.2 |
| Move hover | 8 | 149.7 / 150.3 | 124.5 / 125.1 | 9.2 / 8.9 |
| Roof hover | 8 | 158.0 / 158.8 | 124.6 / 125.5 | 9.2 / 9.2 |
| Fill hover | 8 | 157.9 / 158.6 | 124.6 / 125.3 | 9.1 / 9.1 |
| Paintbrush hover, 1,024 blocks | 16 | 140.9 / 141.9 | 124.0 / 125.0 | 9.1 / 9.1 |
| Chisel Form, diameter 13 to 17 | 16 | 91.2 / 95.0 | 74.0 / 77.1 | 12.8 / 11.2 |

Across 24 tall-wall adjustments, frame gaps over 50 ms dropped from 91 of 2,759 to 0 of 361. The longest client tick gap fell from 170 to 58 ms. For a separate ten-step burst, the time from first input to final preview fell from 1,293 to 619 ms. From the last input, the wait fell from **942 to 168 ms**.

A single Paintbrush click locked the 1,024-block preview in 112 ms before and 101 ms after. Each case ran once per revision. Small differences can reflect alignment with the 50 ms tick or machine load. For eight or sixteen inputs the nearest-rank p95 is the slowest sample. The longest perimeter frame gap increased by 4.6 ms.

## Client protocol

The local 26.3 Fabric probe used `workspace/Invoke-MinecraftCheck.ps1 -Kind ScriptedClient`. The checked-in brush runner targets 26.1.2. Run each revision separately with a fresh save and game directory, a verified hidden SDL window and mouse capture disabled. Drive input in-game and keep screenshots outside measurements.

- **Setup.** Windows 11, Java 25, Core i7-13700K, RTX 4080, 1600×900, 120 FPS cap, VSync off, GUI scale 2, 65° FOV, view distance 16, simulation distance 12 and JFR profile settings. Iris 1.12.3 and Sodium 0.9.3 ran Complementary Reimagined r5.10.1 on High. Iris warned about the unresolved `inIceCaves` uniform on both revisions. Logs and the live Iris API confirmed the pack stayed active.
- **World.** Creative flat seed 124, time fixed at 4000, weather changes and mob spawning off. Place stone at Y=99 from −96 to 96 on X and Z. Build a blue concrete perimeter at Y=100–102 with X and Z from −16 to 15. Equip a Masterwork Mallet and white wool offhand.
- **Normal.** Aim from eye position `(0.5, 114, 24.5)` at the top of `(0, 102, 15)`. In each hover mode target X positions `1, 3, 5, 7, 5, 3, 1, 0`. Check width 32 and height three. Left-click in Extrude to select 124 faces and cycle four steps up, four down. Switch to Break and verify the projection clears. Fill the interior and repeat Extrude. From `(0.5, 112, 27.5)`, repeat hover over stone at Z=22 and verify the 32,768-block rejection.
- **Stress.** Restart with the hollow perimeter. Add a three-high row at X=19, Z=−64 through 63. Aim from `(28.5, 114, 0.5)` at the top of `(19, 102, 0)`. Select 128 faces and scroll to +96. Cycle four steps up, four down. Then send `+++--+++--` on ten consecutive ticks. Expect +98 and 101 total height.
- **Paintbrush and Chisel.** Use two blue concrete slabs at X=−33…−2 and 1…32, Y=94…102, Z=−16…15. From `(0.5, 116, 15.5)`, alternate between `(±11, 102, 0)` with a Masterwork Paintbrush locked to white wool. Wait for the matching outline. Left-click the east face and check all 1,024 preview blocks when `BrushClient.ready()` returns true. Switch to a Masterwork Chisel with empty offhand. Check paint clears, pin a Form sphere at `(11, 103, 0)`, cycle diameter 13–17 and verify the above-ground voxel count.
- **Timing.** Discard eight warmup inputs per repeated case, four for brush hover. At client tick end change aim or call `MouseHandler.onScroll`. Wait for the first matching `Minecraft.renderFrame` completion before the next input, except during the burst. For Mallet and Chisel require `WorkshopTarget.previewReady()` and the expected mode and dimensions. Verify Mallet selection, placements and projected height. Leave placement unconfirmed and verify unchanged source and destination blocks on the server.

## Headless benchmarks

These in-memory tests exclude the game loop, networking and rendering. Preview cases use eight warmups and 21 timed samples. Connected surface searches use 15 warmups and 31 samples.

| Operation | Baseline median / p95 (ms) | Updated median / p95 (ms) |
| --- | ---: | ---: |
| Terrain ruler | 0.080 / 0.585 | 0.033 / 0.091 |
| Raise 1,024 cells | 0.216 / 0.275 | 0.298 / 0.503 |
| Raise 16,384 cells | 150.695 / 161.565 | 0.848 / 1.072 |
| Carve 16,384 cells | 313.517 / 326.165 | 1.040 / 1.190 |
| Outline 16,383 cells | 166.990 / 171.411 | 1.100 / 2.060 |
| Search 32,761-cell floor | 3.655 / 4.634 | 2.892 / 5.233 |
| Search 32,761-cell wall | 7.707 / 8.502 | 2.746 / 4.602 |

Terrain reads fell from 6,889 to 3,853. The smaller raise was 0.082 ms slower at the median, and the largest floor search had a higher p95.

From the workspace with JDK 25, run the same two benchmark sources on each revision.

```powershell
$env:WORKSHOP_BENCHMARK = '1'
.\Invoke-MinecraftCheck.ps1 -Kind Build -Checkout ..\builders-workshop\main -Run {
    .\gradlew.bat :26.3-fabric:test --tests '*PreviewBenchmark' --tests '*SurfaceBenchmark' --rerun-tasks -PskipPlaytestSync
}
```

Read the JUnit XML standard output in `versions/26.3-fabric/build/test-results/test`. For the baseline, copy both benchmark sources into a separate checkout of `c3ec00c` and point `-Checkout` there.
