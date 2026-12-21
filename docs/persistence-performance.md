# Saving Block & Brush history and surface samples

Each edit still writes a complete journal synchronously. The server closes the temporary file before replacing the old snapshot atomically. The writer reuses Gson's encoding of up to 256 immutable cells and emits integer point fields directly. Repeated cells share only their encoded text. The file still contains every before and after cell, piece and layer.

Personal samples keep the existing gzip JSON format. Pages retain point insertion order to keep neighboring coordinates together during compression. Writes use a buffered writer and fast compression. The linked map adds two references per cached entry. Compressed sizes depend on stroke order and material variety.

## Local measurements

Baseline `d200822` and the optimized writers ran in separate JVMs on Windows with Temurin 25.0.1, Gson 2.14.0, a 256–512 MiB heap and the same 26.3 Fabric classes. Each row shows 31 timed replacements after 10 warmups. Times include serialization, file close and atomic replacement. Sample times also include assigning palettes and grouping positions. Reopen checks run outside the timer.

| Write | Cells | Baseline median / p95 (ms) | Optimized median / p95 (ms) | Baseline bytes | Optimized bytes |
| --- | ---: | ---: | ---: | ---: | ---: |
| Journal | 64 | 2.94 / 4.11 | 3.58 / 5.82 | 9,202 | 9,202 |
| Journal | 4,096 | 10.90 / 12.03 | 7.19 / 11.43 | 581,116 | 581,116 |
| Journal | 32,768 | 63.20 / 67.57 | 30.45 / 34.10 | 4,676,540 | 4,676,540 |
| Samples | 64 | 3.33 / 4.49 | 3.31 / 4.04 | 306 | 314 |
| Samples | 4,096 | 13.88 / 18.34 | 7.30 / 10.65 | 12,448 | 10,812 |
| Samples | 32,768 | 88.29 / 97.87 | 24.45 / 52.59 | 110,881 | 86,388 |

The journal contains one player's single white-to-red wool edit. Sample writes alternate between white and red over the same horizontal points, spanning two pages at the largest size. The benchmark checks the reloaded journal and every painted position. It excludes game ticks, world changes, inventory, networking and rendering. A small journal took longer in this run. The largest sample p95 alone exceeded a 50 ms tick. Mixed materials, multiple histories, complex roofs and concurrent disk activity can change these numbers.

## Shared edit journal

The writer now passes each complete member or change to Gson in one call. The table compares the same extended benchmark on `f8c7104` and this writer on 26.3 Fabric. Each row uses ten warmups and 31 timed saves, including closing and replacing the file. The four-player fixture includes 16 painted roofs, 4,096 members and 12,288 changes across undo and redo. Both writers produced the same file sizes. Each fixture was reloaded and checked for equality.

| Fixture | Previous median / p95 (ms) | Updated median / p95 (ms) | Bytes |
| --- | ---: | ---: | ---: |
| 64 changes | 2.28 / 2.93 | 1.38 / 1.83 | 9,202 |
| 4,096 changes | 4.62 / 6.26 | 3.02 / 4.06 | 581,116 |
| 32,768 changes | 22.39 / 27.47 | 11.47 / 15.17 | 4,676,540 |
| Four players | 17.25 / 22.63 | 8.56 / 14.55 | 7,752,193 |

These are local write times. A separate baseline run for 32,768 changes measured 16.80 / 25.43 ms. Disk load and JVM warmup can affect the results. The server still writes the full snapshot synchronously.

## Reproduce

From the workspace directory in a fresh PowerShell session, set the checkout path and run the opt-in benchmark.

```powershell
$env:WORKSHOP_BENCHMARK = '1'
.\Invoke-MinecraftCheck.ps1 -Kind Build -Checkout ..\builders-workshop\main -Run {
    .\gradlew.bat :26.3-fabric:test --tests '*PersistenceBenchmark' --rerun-tasks -PskipPlaytestSync
}
```

Read standard output in the checkout's `versions/26.3-fabric/build/test-results/test/TEST-net.j40climb.mallet.edit.PersistenceBenchmark.xml`. For the shared journal comparison, use the current benchmark in a separate checkout of `f8c7104`. The older sample comparison used `d200822`. Run each independently on the same volume. Timings are diagnostic and never gate CI. The regular `PersistenceTest` checks schema equivalence after cache eviction, preservation of the previous snapshot on save failure, and palette recovery and retry.
