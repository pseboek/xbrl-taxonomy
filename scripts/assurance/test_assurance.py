import unittest
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory

from run import findings, validate
from model import reconcile


class AssuranceTests(unittest.TestCase):
    def test_synthetic_empty_suite_cannot_pass(self):
        with TemporaryDirectory() as tmp:
            index = Path(tmp) / "index.xml"
            index.write_text('<testcases xmlns="http://xbrl.org/2005/conformance"/>', "utf8")
            report = dict(logs={}, findings=[])
            validate(index, "Suite", argparse.Namespace(profile="esef", package=[]), report)
            self.assertIn("ERROR", report["suite"][0]["status"])

    def test_reconciliation_distinguishes_repetitions_and_value_changes(self):
        a = dict(source="XBRL", concept="K", entity=["A"], period="P", dimensions={}, unit="EUR",
                 language="", numeric=True, valid=True, nil=False, value="1.0", decimals="1", line=1)
        b = dict(a, source="iXBRL", value="1.00", context="other")
        self.assertEqual("Identisch", reconcile([a, b])[0]["status"])
        self.assertEqual("Abweichung Anzahl", reconcile([a, b, b])[0]["status"])
        self.assertIn("Wert", reconcile([a, dict(b, value="2")])[0]["status"])
        self.assertEqual(2, len(reconcile([a, dict(b, dimensions={"axis": "member"})])))

    def test_structured_warning_is_not_an_error(self):
        log = {"log": [{"code": "rule:1", "level": "warning", "refs": [{"sourceLine": 12}],
                        "message": {"text": "error margin"}}]}
        row = findings(log, "XBRL")[0]
        self.assertEqual(("WARNING", "rule:1", 12), (row["level"], row["code"], row["refs"][0]["sourceLine"]))
