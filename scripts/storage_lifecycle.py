"""Run Block & Brush's private Survival servers under Invoke-MinecraftCheck.ps1 -Kind Headless."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import uuid


ROOT = Path(__file__).resolve().parents[1]
WORKSPACE = ROOT.parents[2 if ROOT.parent.name == "worktrees" else 1] / "workspace"
TARGETS = sorted(p.parent.name for p in (ROOT / "versions").glob("*/gradle.properties"))
PHASES = ("seed", "reopen", "verify")
WORLD = "workshop-lifecycle"


def properties():
    # The flat layers put the surface at y=127. Keep the two test sites free of structures.
    terrain = {
        "biome": "minecraft:plains", "features": False, "lakes": False, "structure_overrides": [],
        "layers": [
            {"block": "minecraft:bedrock", "height": 1},
            {"block": "minecraft:stone", "height": 123},
            {"block": "minecraft:dirt", "height": 3},
            {"block": "minecraft:grass_block", "height": 1},
        ],
    }
    return "\n".join([
        "server-ip=127.0.0.1", "server-port=0", "online-mode=false", "view-distance=3",
        "simulation-distance=3", "spawn-protection=0", "pause-when-empty-seconds=-1",
        "sync-chunk-writes=true", "gamemode=survival", "difficulty=peaceful", "generate-structures=false",
        f"level-name={WORLD}", "level-seed=7723119", "level-type=minecraft:flat",
        "generator-settings=" + json.dumps(terrain, separators=(",", ":")), "",
    ])


def marker(server, phase):
    return f"PASS {phase} {server.parent.name} {server.name}"


def checkpoint(server, phase, providers):
    level = server / WORLD / "level.dat"
    if level.resolve() != level or not level.is_file() or not level.stat().st_size:
        raise ValueError(f"Missing or redirected private world: {level}")
    return {"result": marker(server, phase), "providers": providers,
            "level": hashlib.sha256(level.read_bytes()).hexdigest()}


def prepare(server, phase, args):
    if server.resolve() != server:
        raise ValueError(f"Redirected server directory: {server}")
    if phase == "seed":
        server.mkdir()
        shutil.copyfile(args.eula, server / "eula.txt")
    else:
        previous = PHASES[PHASES.index(phase) - 1]
        receipt = json.loads((server / "checkpoint.json").read_text(encoding="utf8"))
        if (receipt != checkpoint(server, previous, args.providers)
                or (server / "phase.txt").read_text() != previous
                or (server / f"result-{previous}.txt").read_text(encoding="utf8").strip() != marker(server, previous)):
            raise ValueError(f"Expected matching {previous} checkpoint in {server}")
    for name in (f"result-{phase}.txt", f"{phase}.log", "logs/latest.log"):
        if (server / name).exists():
            raise ValueError(f"Refusing stale {name} in {server}. Start a new run.")
    if "eula=true" not in (server / "eula.txt").read_text(encoding="utf8").splitlines():
        raise ValueError("Use --eula with an existing accepted EULA file")


def provider_versions(target, lines, providers):
    version, loader = target.split("-")
    expected = set()
    if providers:
        if version in ("1.21.1", "26.1.2"):
            expected.add("refinedstorage")
        if loader == "neoforge":
            expected.add("ae2")
            if version in ("1.21.1", "26.1.2", "26.3"):
                expected.add("sophisticatedbackpacks")
    loaded = {}
    for name in ("ae2", "refinedstorage", "sophisticatedbackpacks"):
        pattern = (rf"^\s*- {name} (\S+)$" if loader == "fabric"
                   else rf"^\s+[^\n]+ (\S+) \({name}\)$")
        match = re.search(pattern, lines, re.MULTILINE)
        if match:
            loaded[name] = match.group(1)
    if set(loaded) != expected:
        raise ValueError(f"Expected {sorted(expected)} on {target}, loaded {loaded}")
    return loaded


def finish(server, phase, providers):
    log = server / f"{phase}.log"
    latest = server / "logs/latest.log"
    if latest.is_file():
        latest.rename(log)
    result = (server / f"result-{phase}.txt").read_text(encoding="utf8").strip()
    if result != marker(server, phase):
        raise ValueError(f"Unexpected receipt: {result[:500]}")
    lines = log.read_text(encoding="utf8", errors="replace")
    versions = re.findall(r"Starting minecraft server version (\S+)", lines)
    if phase != "reopen":
        shutdown = lines.partition("Stopping server")[2]
        if "Saving chunks for level" not in shutdown or (
                server.name.startswith("1.21.1-") and "All dimensions are saved" not in shutdown):
            raise ValueError(f"Incomplete server shutdown in {log}")
    loaded = provider_versions(server.name, lines, providers)
    expected = bool(loaded)
    observed = re.findall(r"Block & Brush lifecycle (\w+) providers=(true|false)", lines)
    if observed != [(phase, str(expected).lower())]:
        raise ValueError(f"Unexpected lifecycle launch {observed} in {log}")
    if versions != [server.name.split("-")[0]]:
        raise ValueError(f"Unexpected server version(s) {versions} in {log}")
    receipt = checkpoint(server, phase, providers)
    (server / "checkpoint.json").write_text(json.dumps(receipt), encoding="utf8")
    print(result, loaded, log, flush=True)


def run(args):
    root = ROOT / ".tmp" / "lifecycle" / args.id
    print("Private run", root, flush=True)
    if root.resolve() != root:
        raise ValueError(f"Redirected lifecycle directory: {root}")
    if args.phases[0] == "seed":
        if "eula=true" not in args.eula.read_text(encoding="utf8").splitlines():
            raise ValueError("Use --eula with an existing accepted EULA file")
        root.mkdir(parents=True)  # Never seed an existing run, even after a failed launch.
    servers = [root / target for target in args.targets]
    if args.providers:
        for target in args.targets:
            if target in ("26.3-fabric", "26.4.1-fabric"):
                print(target, "standalone only (no compatible providers configured)", flush=True)
    failed = False
    for phase in args.phases:
        for server in servers:
            prepare(server, phase, args)
        wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
        command = [str(wrapper), *(f":{s.name}:runLifecycleServer" for s in servers),
                   f"-PworkshopLifecycle={args.id}", f"-PlifecycleProviders={str(args.providers).lower()}",
                   "--continue", "-PskipPlaytestSync", "--console=plain", "--parallel", "--max-workers=3"]
        if args.offline:
            command.append("--offline")
        log = root / f"{phase}-{servers[0].name}.gradle.log"
        print(phase, *(s.name for s in servers), "Gradle log", log, flush=True)
        with log.open("xb") as output:
            # Check every checkpoint before advancing any target to the next phase.
            for server in servers:
                (server / "server.properties").write_text(properties(), encoding="utf8")
                (server / "phase.txt").write_text(phase, encoding="ascii")
            status = subprocess.run(command, cwd=ROOT, stdin=subprocess.DEVNULL, stdout=output,
                                    stderr=subprocess.STDOUT).returncode
        if status:
            failed = True
            print(f"FAIL {phase} Gradle exited {status}. See {log}", flush=True)
        passed = []
        for server in servers:
            try:
                finish(server, phase, args.providers)
                passed.append(server)
            except (OSError, ValueError) as error:
                failed = True
                print(f"FAIL {phase} {server.name} {error}. See {server} and {log}", flush=True)
        if not passed:
            break
        servers = passed
    return int(failed)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("targets", nargs="+", choices=TARGETS)
    parser.add_argument("--offline", action="store_true")
    parser.add_argument("--providers", action="store_true", help="Load configured providers where supported")
    parser.add_argument("--id", help="32 lowercase hex digits, required to continue a partial run")
    parser.add_argument("--phases", default="seed,reopen,verify",
                        help="Consecutive phases. Reopen halts its private server after a checkpoint.")
    parser.add_argument("--eula", type=Path, default=WORKSPACE / "manual-playtests/frenchies-field-day/fabric/eula.txt",
                        help="Existing accepted dedicated-server eula.txt to copy at seed")
    args = parser.parse_args()
    if len(set(args.targets)) != len(args.targets):
        parser.error("Duplicate target")
    args.phases = tuple(args.phases.split(","))
    if not any(args.phases == PHASES[i:i + len(args.phases)] for i in range(len(PHASES))):
        parser.error("Choose consecutive phases from seed,reopen,verify in order")
    if args.id is None and args.phases[0] == "seed":
        args.id = uuid.uuid4().hex
    if not re.fullmatch("[0-9a-f]{32}", args.id or ""):
        parser.error("Supply --id with the run's 32 lowercase hex digits")
    try:
        return run(args)
    except (OSError, ValueError) as error:
        parser.exit(1, f"FAIL {error}\n")


if __name__ == "__main__":
    raise SystemExit(main())
