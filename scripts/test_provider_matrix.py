import io
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import provider_matrix as matrix


class StorageMatrixTest(unittest.TestCase):
    def test_absence_requires_explicit_loader_results(self):
        receipt = "".join(f"Block & Brush storage mod {name}=absent\n" for name in matrix.MODS)
        self.assertEqual(matrix.loaded_versions(receipt, set()), {})
        with self.assertRaises(ValueError):
            matrix.loaded_versions("", set())
        with self.assertRaises(ValueError):
            matrix.loaded_versions(receipt, {"ae2"})
        ae = receipt.replace("ae2=absent", "ae2=26.4.1-alpha")
        with self.assertRaises(ValueError):
            matrix.loaded_versions(ae, {"ae2"})  # Missing GuideME
        complete = ae.replace("guideme=absent", "guideme=26.4.3-alpha")
        self.assertEqual(matrix.loaded_versions(complete, {"ae2"}), {"ae2": "26.4.1-alpha"})
        with self.assertRaises(ValueError):
            matrix.loaded_versions(complete, set())

    def test_legacy_requires_exact_batch_and_summary(self):
        batch = "Running test batch 'block_and_brush:survival_storage_curios:0' (1 tests)..."
        summary = "All 1 required tests passed :)"
        expected = {"survival_storage_curios"}
        self.assertEqual(matrix.verify(batch + summary, None, expected), sorted(expected))
        for log in [batch, summary, batch + batch + summary]:
            with self.subTest(log=log), self.assertRaises(ValueError):
                matrix.verify(log, None, expected)

    def test_xml_requires_named_passing_case(self):
        expected = {"survival_storage_refined"}
        case = '<testcase name="block_and_brush:survival_storage_refined">{}</testcase>'
        for body in ["", case.format("<skipped/>"), case.format("<failure/>"), case.format("") * 2]:
            with self.subTest(body=body), self.assertRaises(ValueError):
                matrix.verify("", io.StringIO(f"<testsuite>{body}</testsuite>"), expected)
        self.assertEqual(matrix.verify("", io.StringIO(case.format("")), expected), sorted(expected))

    def test_successful_exit_cannot_reuse_previous_reports(self):
        with tempfile.TemporaryDirectory() as tmp, patch.object(matrix, "ROOT", Path(tmp)), patch.object(
                matrix.subprocess, "run"):
            directory = Path(tmp) / "versions/26.1.2-fabric/run/gameTestServer"
            (directory / "logs").mkdir(parents=True)
            (directory / "gametest.xml").touch()
            (directory / "logs/latest.log").touch()
            with self.assertRaisesRegex(ValueError, "Missing fresh"):
                matrix.run_mode("26.1.2-fabric", {"refinedstorage"}, None, True)


if __name__ == "__main__":
    unittest.main()
