Read the Minecraft workspace guide and use its feature, check and publishing workflow.
Use the shared minecraft-item-custody skill for edits, history and transfers. Use minecraft-scenario-authoring and minecraft-mod-playtest for gameplay fixtures and headless verification. Prefer deterministic JUnit tests with no game bootstrap. Use minecraft-version-parity for ports and minecraft-mod-compatibility for external storage providers.
Use JDK 25 and the checked-in wrapper. Keep gameplay shared across all eight Stonecutter targets. Default to 26.1.2 NeoForge. Run test and assemble with -PskipPlaytestSync via workspace/Invoke-MinecraftCheck.ps1. Keep client code out of the dedicated server. Never bypass the shared edit engine to change blocks with a tool.

## Shared Minecraft Toolkit

Read the workspace minecraft-toolkit skill when changing shared code. Check module selection and revision in `gradle/toolkit/toolkit.properties`. Edit shared Java in `minecraft-toolkit` and use its `Sync-Toolkit.ps1` to refresh the checked-in snapshot. The build generates private classes per target. Run final tests and packaging without the local `toolkitDir` override. Players need no separate toolkit jar.

## Engineering context

[Architecture](ARCHITECTURE.md) · [Integrations](INTEGRATIONS.md) · [Testing](docs/testing.md) · [Ecosystem](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/ARCHITECTURE.md)
For shared changes, check the workspace impact report and the participating repositories before editing. Verify standalone behavior as well as each affected contract.
