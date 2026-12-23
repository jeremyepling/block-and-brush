"""Run and verify the standalone Survival cases for a single Stonecutter target."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
INVENTORY = json.loads((ROOT / "gradle/survival.json").read_text(encoding="utf-8"))
ALL = "block_and_brush:survival_*"


def select(target, selector=ALL):
    cases = INVENTORY["cases"].get(INVENTORY["targets"].get(target))
    if not cases or (selector != ALL and selector not in cases):
        raise ValueError(f"Unsupported Survival GameTest {selector} on {target}")
    return sorted(cases) if selector == ALL else [selector]


def verify(report, expected):
    if report.suffix == ".log":
        log = report.read_text(encoding="utf-8")
        found = sorted(re.findall(r"Running test batch '([^']+):\d+' ", log))
        if f"All {len(expected)} required tests passed" not in log or found != expected:
            raise ValueError("Legacy GameTest batch incomplete")
        return
    xml = ET.parse(report)
    names = sorted(case.get("name", "") for case in xml.iter("testcase"))
    if names != expected or any(x.tag in {"failure", "error", "skipped"} for x in xml.iter()):
        raise ValueError(f"Expected all passing {expected}, check {report} for results of {names}")


def run(target, selector, offline):
    expected = select(target, selector)
    directory = ROOT / "versions" / target / "run/gameTestServer"
    report = directory / ("logs/latest.log" if target == "1.21.1-neoforge" else "gametest.xml")
    before = report.stat().st_mtime_ns if report.exists() else None
    command = [str(ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")),
               f":{target}:runGameTestServer", f"-PgameTestFilter={selector}", "-PskipPlaytestSync"]
    subprocess.run(command + (["--offline"] if offline else []), cwd=ROOT, check=True)
    if not report.exists() or report.stat().st_mtime_ns == before:
        raise ValueError(f"Missing fresh GameTest result at {report}")
    verify(report, expected)
    print(f"{target} passed {len(expected)} Survival GameTests", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=INVENTORY["targets"])
    parser.add_argument("--case", default=ALL)
    parser.add_argument("--offline", action="store_true")
    parser.add_argument("--plan", action="store_true")
    args = parser.parse_args()
    if args.plan:
        print(json.dumps(select(args.target, args.case)))
    else:
        run(args.target, args.case, args.offline)
