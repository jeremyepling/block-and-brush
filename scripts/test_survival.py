import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch

import survival


class SurvivalTest(unittest.TestCase):
    def test_all_targets(self):
        targets = {p.parent.name for p in survival.ROOT.glob("versions/*/gradle.properties")}
        self.assertEqual(targets, set(survival.INVENTORY["targets"]))
        for target in targets:
            names = survival.select(target)
            extended = target.endswith("-neoforge") and not target.startswith("1.21.1-")
            self.assertEqual(len(set(names)), 17 if extended else 5)
            self.assertIn("block_and_brush:survival_barrel_viewers", names)
            self.assertIn("block_and_brush:survival_creative_tools", names)
            self.assertIn("block_and_brush:survival_mallet_obstructions", names)
            self.assertEqual(len(names), len(set(names)))
            self.assertEqual("block_and_brush:survival_mallet_edit" in names, extended)

    @patch("survival.subprocess.run")
    def test_invalid_selection_never_launches(self, launch):
        for name in ("block_and_brush:survival_mallet_edit", "builders_workshop:survival_chisel"):
            with self.assertRaises(ValueError):
                survival.run("26.3-fabric", name, False)
        launch.assert_not_called()

    def test_exact_report(self):
        with tempfile.TemporaryDirectory() as tmp:
            report = Path(tmp) / "gametest.xml"
            cases = survival.select("26.3-fabric")
            rows = [f'<testcase name="{name}"></testcase>' for name in cases]
            for content in [rows[0], rows[0] * 2, *["".join(rows).replace("</testcase>", f"<{bad}/></testcase>")
                                                      for bad in ("failure", "skipped", "error")]]:
                report.write_text(f"<testsuite>{content}</testsuite>")
                with self.assertRaises(ValueError):
                    survival.verify(report, cases)
            report.write_text("<testsuite>" + "".join(rows) + "</testsuite>")
            survival.verify(report, cases)
            log = Path(tmp) / "latest.log"
            log.write_text(cases[0] + f" All {len(cases)} required tests passed")
            with self.assertRaises(ValueError):
                survival.verify(log, cases)
            log.write_text("".join(f"Running test batch '{name}:0' (1 tests)\n" for name in cases)
                           + f"All {len(cases)} required tests passed")
            survival.verify(log, cases)
