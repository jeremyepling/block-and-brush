"""Run the pinned Block & Brush storage integrations under the workspace headless guard."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
MATRIX = json.loads((ROOT / "gradle/providers.json").read_text(encoding="utf8"))
TARGETS = sorted(p.parent.name for p in ROOT.glob("versions/*/gradle.properties"))
DEPENDENCIES = {"ae2": "guideme", "sophisticatedbackpacks": "sophisticatedcore"}
MODS = set(MATRIX["providers"]) | set(DEPENDENCIES.values())
CONTROL = "survival_material_freedom"
NAMESPACE = "block_and_brush:"


def supported(target):
    version, loader = target.rsplit("-", 1)
    return {name for name, row in MATRIX["versions"][version].items() if row.get(loader)}


def loaded_versions(log, selected):
    versions = {}
    for name, version in re.findall(r"Block & Brush storage mod (\w+)=(\S+)", log):
        if versions.setdefault(name, version) != version:
            raise ValueError(f"Conflicting versions for {name}")
    loaded = {name for name, version in versions.items() if version != "absent"}
    expected = selected | {dep for name, dep in DEPENDENCIES.items() if name in selected}
    if versions.keys() != MODS or loaded != expected:
        raise ValueError(f"Expected {sorted(expected)}, got {versions}")
    return {name: versions[name] for name in sorted(selected)}


def verify(log, report, expected):
    if report is None:  # NeoForge 1.21.1 only emits named batches and a summary.
        names = re.findall(r"Running test batch '([^']+):\d+' \(1 tests\)", log)
        if f"All {len(expected)} required tests passed" not in log:
            raise ValueError("Incomplete legacy GameTest summary")
    else:
        suite = ET.parse(report)
        if any(suite.find(f".//{tag}") is not None for tag in ("failure", "error", "skipped")):
            raise ValueError(f"Failed or skipped GameTest in {report}")
        names = [case.get("name", "") for case in suite.iter("testcase")]
    if sorted(names) != sorted(NAMESPACE + name for name in expected):
        raise ValueError(f"Expected {sorted(expected)}, got {names}")
    return sorted(name.removeprefix(NAMESPACE) for name in names)


def run_mode(target, selected, evidence, offline):
    directory = ROOT / "versions" / target / "run/gameTestServer"
    log = directory / "logs/latest.log"
    report = None if target == "1.21.1-neoforge" else directory / "gametest.xml"
    files = [log] if report is None else [log, report]
    previous = {p: p.stat().st_mtime_ns for p in files if p.exists()}
    mode = "present" if selected else "absent"
    selector = "survival_storage_*" if selected else CONTROL
    wrapper = [str(ROOT / "gradlew.bat")] if os.name == "nt" else ["bash", "gradlew"]
    command = [*wrapper, f":{target}:runGameTestServer", "-PskipPlaytestSync",
               f"-PworkshopStorageTests={str(bool(selected)).lower()}", f"-PgameTestFilter={NAMESPACE}{selector}"]
    if offline:
        command.append("--offline")
    result = subprocess.run(command, cwd=ROOT)
    fresh = [p for p in files if p.exists() and p.stat().st_mtime_ns != previous.get(p)]
    if evidence:
        for p in fresh:
            shutil.copy2(p, evidence / (mode + p.suffix))
    result.check_returncode()
    if files != fresh:
        raise ValueError(f"Missing fresh {mode} evidence: {set(files) - set(fresh)}")
    text = log.read_text(encoding="utf8", errors="replace")
    versions = loaded_versions(text, selected)
    expected = {test for name in selected for test in MATRIX["providers"][name]["tests"]} if selected else {CONTROL}
    return versions, verify(text, report, expected)


def build_hash(target):
    """Fingerprint the standalone classes and resources used by the development server."""
    build = ROOT / "versions" / target / "build"
    digest = hashlib.sha256()
    for source in ("classes/java/main", "resources/main"):
        files = sorted(p for p in (build / source).rglob("*") if p.is_file())
        if not files:
            raise ValueError(f"Missing {target} build output: {source}")
        for path in files:
            digest.update(path.relative_to(build).as_posix().encode() + b"\0")
            digest.update(hashlib.sha256(path.read_bytes()).digest())
    return digest.hexdigest()


def run(target, evidence, offline):
    selected = supported(target)
    if not selected:
        raise ValueError(f"No supported storage providers on {target}")
    absent = []
    if evidence:
        evidence.mkdir(parents=True, exist_ok=False)
        _, absent = run_mode(target, set(), evidence, offline)
        before = build_hash(target)
    versions, tests = run_mode(target, selected, evidence, offline)
    result = dict(target=target, providers=versions, tests=tests, absentTests=absent, status="passed")
    if evidence:
        after = build_hash(target)
        if before != after:
            raise ValueError("Adding a storage provider changed the Block & Brush build")
        result.update(order=["absent", "present"], builds={"absent": before, "present": after})
        (evidence / "result.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf8")
    print(json.dumps(result), flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    commands.add_parser("plan")
    cmd = commands.add_parser("run")
    cmd.add_argument("targets", choices=TARGETS, nargs="+")
    cmd.add_argument("--evidence", type=Path)
    cmd.add_argument("--offline", action="store_true")
    args = parser.parse_args()
    if args.command == "plan":
        print(json.dumps({"include": [{"id": t, "java": 21 if t.startswith("1.21.1-") else 25}
                                       for t in TARGETS if supported(t)]}))
    else:
        if args.evidence and len(args.targets) != 1:
            parser.error("--evidence requires exactly one target")
        for key in args.targets:
            run(key, args.evidence, args.offline)
