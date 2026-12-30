import json
import unittest
from concurrent.futures import ThreadPoolExecutor
from contextlib import redirect_stderr, redirect_stdout
from hashlib import sha256
from io import BytesIO, StringIO
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import ANY, patch
from zipfile import ZipFile

import esef_reference as reference


def archive_bytes(entries):
    stream = BytesIO()
    with ZipFile(stream, "w") as archive:
        for name, content in entries.items():
            archive.writestr(name, content)
    return stream.getvalue()


class ReferenceTests(unittest.TestCase):
    def setUp(self):
        self.target = Path(self.enterContext(TemporaryDirectory(dir="."))) / "reference"
        self.enterContext(patch.object(reference, "TARGET", self.target))
        self.urlopen = self.enterContext(patch.object(reference, "urlopen", side_effect=AssertionError("offline")))
        self.enterContext(redirect_stdout(StringIO()))
        self.stderr = self.enterContext(redirect_stderr(StringIO()))

    def test_download_checks_before_publishing_and_reuses_verified_copy(self):
        self.target.mkdir()
        with self.assertRaises(FileNotFoundError):
            reference.asset("suite.zip", "mock", False)
        self.urlopen.assert_not_called()
        data = archive_bytes({"index.xml": "<index/>"})
        checksum = sha256(data).hexdigest()
        self.urlopen.side_effect = [BytesIO(archive_bytes({})), BytesIO(data), BytesIO(data)]
        with self.assertRaisesRegex(ValueError, "Empty ZIP"):
            reference.asset("suite.zip", "mock", True)
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            reference.asset("suite.zip", "mock", True, "0" * 64)
        self.assertEqual([], list(self.target.iterdir()))
        path = reference.asset("suite.zip", "mock", True, checksum)
        self.assertEqual(data, path.read_bytes())
        self.assertEqual(path, reference.asset("suite.zip", "mock", True, checksum))
        self.assertEqual(3, self.urlopen.call_count)

    def test_invalid_workers_rejected_before_accessing_assets(self):
        for workers in ("0", "9"):
            with self.subTest(workers=workers), patch("sys.argv", ["esef_reference", "--workers", workers]):
                with self.assertRaises(SystemExit) as exit_info:
                    reference.main()
                self.assertEqual(2, exit_info.exception.code)
        self.assertIn("--workers", self.stderr.getvalue())
        self.assertFalse(self.target.exists())
        self.urlopen.assert_not_called()

    def run_reference(self, *, failing=False):
        self.target.mkdir()
        index = ('<documentation><testcases root="tests"><testcase uri="b.xml"/>'
                 '<testcase uri="a.xml"/></testcases></documentation>')
        suite = archive_bytes({f"esef_conformance_suite_2025/index_{kind}.xml": index
                               for kind in ("pure_xhtml", "inline_xbrl")})
        (self.target / "suite.zip").write_bytes(suite)
        package = archive_bytes({"lei/id.xsd": "schema", "lei/labels.xml": "labels",
                                 "lei/extra/id.xsd": "nested", "lei/readme.txt": "ignore"})
        legacy = "lei-taxonomy-CR-2018-11-01.zip"
        current = "lei-taxonomy-REC-2020-07-02.zip"
        packages = ("taxonomy-2024.zip", "taxonomy-2025.zip")
        for name in (*packages, legacy, current):
            (self.target / name).write_bytes(package)
        filings = {lei: (sha256(package).hexdigest(), 2) for lei in ("ONE", "TWO")}
        for lei in filings:
            (self.target / f"{lei}-2025-12-31.xbri").write_bytes(package)

        def validate(path, source, options, result, *, suite_index=None, cache=None):
            names = [p.name for p in options.package]
            if source == "ESEF":
                self.assertEqual([packages[0], legacy, current], names)
                self.assertEqual("esef-2025", options.profile)
                error = failing and path.name.startswith("ONE")
                result["esef"] = [{"status": "ERROR" if error else "Lauf abgeschlossen"}]
                result["facts"] = [{"value": 1}] * (1 if failing and not error else 2)
                result["findings"] = [{"level": "WARNING"}]
                return

            self.assertEqual(self.target / "suite.zip", path)
            self.assertEqual(self.target / "cache", cache)
            inline = options.profile == "esef-2025"
            self.assertEqual([*packages, legacy, current] if inline else [], names)
            first = suite_index.endswith("b.xml")
            size = 1 if first else (190 if inline else 23)
            rows = [dict(file=suite_index, case=i, status="pass") for i in range(size)]
            if failing and not first:
                if inline:
                    result["findings"].append({"code": "IOerror"})
                else:
                    rows[-1] = rows[0].copy()
            result["suite"] = rows
            result["logs"]["Suite"] = {"log": [suite_index]}

        # Only the public suite checksum is hard-coded; verify all other local ZIPs normally.
        digest = reference.digest
        with (patch("sys.argv", ["esef_reference", "--workers", "2"]),
              patch.object(reference, "PACKAGES", packages),
              patch.object(reference, "FILINGS", filings),
              patch.object(reference, "digest", lambda p: ANY if p.name == "suite.zip" else digest(p)),
              patch.object(reference, "ProcessPoolExecutor", ThreadPoolExecutor),
              patch.object(reference, "as_completed", reversed),
              patch.object(reference, "validate", validate)):
            if failing:
                with self.assertRaises(SystemExit) as exit_info:
                    reference.main()
                self.assertEqual(1, exit_info.exception.code)
                self.assertIn("summary.json", self.stderr.getvalue())
            else:
                reference.main()
        self.urlopen.assert_not_called()
        return self.report("summary")

    def report(self, name):
        return json.loads((self.target / f"{name}.json").read_text("utf8"))

    def test_offline_reports_follow_index_order_even_when_workers_finish_in_reverse(self):
        summary = self.run_reference()
        self.assertEqual({"pure_xhtml", "inline_xbrl", "ONE", "TWO"}, set(summary))
        self.assertTrue(all(row["passed"] for row in summary.values()))
        self.assertEqual("esef-unconsolidated-2025", summary["pure_xhtml"]["profile"])
        self.assertEqual({"pass": 191}, summary["inline_xbrl"]["counts"])
        self.assertEqual({"WARNING": 1}, summary["ONE"]["levels"])
        self.assertEqual(2, len(self.report("ONE")["facts"]))
        report = self.report("inline_xbrl")
        groups = [f"esef_conformance_suite_2025/tests/{name}.xml" for name in ("b", "a")]
        self.assertEqual(groups, report["logs"]["Suite"]["log"])
        self.assertEqual(groups, [row["file"] for row in report["suite"][:2]])
        alias = self.target / "cache/http/www.xbrl.org/taxonomy/int/lei/CR/2018-11-01"
        self.assertEqual({"id.xsd": "schema", "labels.xml": "labels"},
                         {p.name: p.read_text("utf8") for p in alias.iterdir()})

    def test_review_exit_preserves_reports_for_independent_failures(self):
        summary = self.run_reference(failing=True)
        self.assertEqual({"pass": 24}, summary["pure_xhtml"]["counts"])
        self.assertFalse(summary["pure_xhtml"]["passed"])  # Repeated case, despite 24 passes.
        self.assertEqual(1, summary["inline_xbrl"]["io_errors"])
        self.assertEqual([{"code": "IOerror"}], self.report("inline_xbrl")["findings"])
        self.assertFalse(summary["inline_xbrl"]["passed"])
        self.assertEqual(2, summary["ONE"]["facts"])
        self.assertFalse(summary["ONE"]["passed"])
        self.assertEqual("Lauf abgeschlossen", summary["TWO"]["status"])
        self.assertEqual(1, summary["TWO"]["facts"])
        self.assertFalse(summary["TWO"]["passed"])
