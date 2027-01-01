Read the Minecraft workspace guide and use its feature, check and publishing workflow.

Use a fresh matching Field Day save for save-based playtests. See [testing instructions](docs/testing.md) for `scripts/new_field_day_world.ps1` and rebuild missing baselines with the workspace recipe. Keep generated saves out of Git.

Start integration on **1.21.1 NeoForge**. Every feature, control, UI change and fix must reach every supported version and both loaders in this checkout. Keep one shared implementation and regression case. Limit version-specific adapters to API, resource format and provider differences. After focused checks, run `./Invoke-MinecraftParity.ps1 -Checkout <this-checkout>` from the Minecraft workspace to test, assemble and compile scripted fixtures for every declared target. Verify affected gameplay paths on the applicable targets. Report build, server and client coverage separately.

CI runs in the background. Never wait for CI or the automatic patch workflow to merge, package or finish a task. Follow the workspace publishing rules after focused local checks. Report CI failures with the affected commit and run link, then defer repairs until requested.
Use the shared minecraft-item-custody skill for edits, history and transfers. Use minecraft-scenario-authoring and minecraft-mod-playtest for gameplay fixtures and headless verification. Prefer deterministic JUnit tests with no game bootstrap. Use minecraft-version-parity for ports and minecraft-mod-compatibility for external storage providers.
Use JDK 25 and the checked-in wrapper. Keep gameplay shared across all Stonecutter targets. Run targeted tests and assemble with -PskipPlaytestSync via workspace/Invoke-MinecraftCheck.ps1. Keep client code out of the dedicated server. Never bypass the shared edit engine to change blocks with a tool.

## Shared Minecraft Toolkit

Read the workspace minecraft-toolkit skill when changing shared code. Check module selection and revision in `gradle/toolkit/toolkit.properties`. Edit shared Java in `minecraft-toolkit` and use its `Sync-Toolkit.ps1` to refresh the checked-in snapshot. The build generates private classes per target. Run final tests and packaging without the local `toolkitDir` override. Players need no separate toolkit jar.

## Engineering context

[Architecture](ARCHITECTURE.md) · [Integrations](INTEGRATIONS.md) · [Testing](docs/testing.md) · [Ecosystem](https://github.com/jeremyepling/minecraft-workspace/blob/main/workspace/ARCHITECTURE.md)
For shared changes, check the workspace impact report and the participating repositories before editing. Verify standalone behavior as well as each affected contract.
