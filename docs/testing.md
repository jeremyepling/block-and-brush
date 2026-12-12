# Verifying Builder’s Workshop

Use JDK 25 and the local wrapper. Run `./gradlew :26.1.2-neoforge:test :26.1.2-neoforge:assemble -PskipPlaytestSync` and repeat for Fabric. In the Minecraft workspace use Invoke-MinecraftCheck with Build for Gradle checks, Headless for server tests and ScriptedClient for the in-game fixtures. Use a private game directory and check the input guard.

Use `./scripts/test_brush.ps1 -Loader NeoForge -Ecosystem` and repeat with Fabric. Supply -ModsDir or -ModJars for isolated builds. Confirm all five loaded IDs, the held tool’s response to C and J, preview rejection after an external edit and material counts around apply and undo. Run the standalone brush case without -Ecosystem. Filter the NeoForge server tests with `-PgameTestFilter=builders_workshop:survival_*`.

The standalone case uses real Use and Pick bindings. It checks a Survival face at exactly 30 blocks, a miss at 30.5, a Creative Mallet anchor at 29.5, a three-color sample with a contrasting offhand, and a wide suggestion in the picker. It also builds and undoes a roof from 30 blocks away. Inspect frames 13–16 for the cyan surface boundary, single-block outline and marked swatches. `PigmentsTest` checks every Creative anchor at the 64/65 and 143/144 transitions. `OutlineEdgesTest` checks seams and openings.

Frames 17 and 18 compare all six hotbar icons with the source texture pixels while the player holds a 3D Paintbrush and Mallet in turn. The NeoForge brush GameTest also round-trips the Creative materials and rotated pillars and checks Survival refuses Creative-only swatches.

[Integration contracts](../INTEGRATIONS.md) · [Workspace verification](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/docs/testing.md)
