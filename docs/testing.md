# Verifying Builder’s Workshop

Use JDK 25 and the local wrapper. Run `./gradlew :26.1.2-neoforge:test :26.1.2-neoforge:assemble -PskipPlaytestSync` and repeat for Fabric. In the Minecraft workspace use Invoke-MinecraftCheck with Build for Gradle checks, Headless for server tests and ScriptedClient for the in-game fixtures. Use a private game directory and check the input guard.

Use `./scripts/test_brush.ps1 -Loader NeoForge -Ecosystem` and repeat with Fabric. Supply -ModsDir or -ModJars for isolated builds. Confirm all five loaded IDs, the held tool’s response to C and J, preview rejection after an external edit and material counts around apply and undo. Run the standalone brush case without -Ecosystem. Filter the NeoForge server tests with `-PgameTestFilter=builders_workshop:survival_*`.

[Integration contracts](../INTEGRATIONS.md) · [Workspace verification](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/docs/testing.md)
