import unittest
import argparse
import warnings
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from esef_reference import check_archive, suite_groups
from run import analyze, findings, validate
from model import reconcile
from business import article8, business_rules, cross_report, esrs
from audit import compare, issues


class AssuranceTests(unittest.TestCase):
    def test_invalid_configuration_fails_before_validation_or_archiving(self):
        with TemporaryDirectory() as tmp:
            base = Path(tmp)
            plan = base / "plan.json"
            rules = base / "rules.json"
            args = argparse.Namespace(output=base, inputs=plan, rules=rules)
            plan.write_text('{"date":"2026-08-30","synthetic":"false"}', "utf8")
            with self.assertRaisesRegex(ValueError, r"plan\.json: \$\.synthetic"):
                analyze(args, "2026-08-30")
            plan.write_text('{"date":"2026-08-30"}', "utf8")
            rules.write_text('{"version":"demo","rules":[{}]}', "utf8")
            with self.assertRaisesRegex(ValueError, r"rules\.json: \$\.rules\[0\]"):
                analyze(args, "2026-08-30")
            self.assertFalse((base / "2026-08-30").exists())

    def test_rejects_duplicate_parallel_groups(self):
        with TemporaryDirectory() as tmp:
            path = Path(tmp) / "suite.zip"
            with ZipFile(path, "w") as archive:
                archive.writestr("esef_conformance_suite_2025/index_inline_xbrl.xml",
                                 '<documentation><testcases root="tests">'
                                 '<testcase uri="a/index.xml"/><testcase uri="a/index.xml"/>'
                                 '</testcases></documentation>')
            with self.assertRaisesRegex(ValueError, "duplicate"):
                suite_groups(path, "inline_xbrl")

    def test_rejects_changed_reference_archive(self):
        with TemporaryDirectory() as tmp:
            path = Path(tmp) / "suite.zip"
            with ZipFile(path, "w") as archive:
                archive.writestr("index.xml", "<testcases/>")
            with self.assertRaisesRegex(ValueError, "SHA-256"):
                check_archive(path, "0" * 64)

    def test_synthetic_expected_esef_error_is_not_a_filing_issue(self):
        with TemporaryDirectory() as tmp:
            suite = Path(tmp) / "synthetic.zip"
            with ZipFile(suite, "w") as archive:
                archive.writestr("index.xml", '<testcases xmlns="http://xbrl.org/2005/conformance">'
                                '<testcase uri="case.xml"/></testcases>')
                archive.writestr("case.xml",
                                 '<testcase xmlns="http://xbrl.org/2005/conformance" name="Synthetic">'
                                 '<variation id="SYN1" name="Invalid"><data><instance readMeFirst="true">'
                                 'bad.xhtml</instance></data><result expected="invalid"/></variation></testcase>')
                archive.writestr("bad.xhtml", '<html xmlns="http://www.w3.org/1999/xhtml">'
                                 '<head><title>Synthetic</title></head><body/></html>')
            result = dict(logs={}, findings=[], date="synthetic")
            with warnings.catch_warnings(record=True) as caught:
                warnings.simplefilter("always", ResourceWarning)
                validate(suite, "Suite", argparse.Namespace(profile="esef", package=[]), result)
            self.assertEqual([], [str(w.message) for w in caught if issubclass(w.category, ResourceWarning)])
            self.assertEqual("pass", result["suite"][0]["status"])
            self.assertIn("ESEF.RTS.Art.6.a.noInlineXbrlTags", result["suite"][0]["actual"])
            self.assertEqual([], issues(result))

    def test_regression_detects_frequency_and_identity_changes(self):
        issue = dict(id="a", count=1, category="test", finding="WARN")
        rows = compare([issue, dict(issue, id="b")], [dict(issue, count=2), dict(issue, id="c")])
        self.assertEqual(["Häufiger", "Nicht mehr beobachtet", "Neu"], [r["status"] for r in rows])

    def test_synthetic_cross_report_respects_entity(self):
        pair = {"esrs": "Revenue", "ifrs": "{demo}Sales"}
        row = dict(source="XBRL", concept=esrs("d", "Revenue"), unit="EUR", entity=["A"], dimensions={},
                   period="P", valid=True, numeric=True, nil=False, value="100")
        other = dict(row, source="ESEF", concept=pair["ifrs"], value="105")
        self.assertEqual("-5", next(cross_report([pair], [row, other], "d"))["difference"])
        other["entity"] = ["B"]
        self.assertIsNone(next(cross_report([pair], [row, other], "d"))["difference"])

    def test_synthetic_alignment_requires_evidence_and_reconciliation(self):
        row = dict(kpi="CapEx", currency="EUR", total=100,
                   activities=[dict(nace="D35", category="aligned", amount=75)])
        check = next(article8([row]))
        self.assertEqual(2, len(check["warnings"]))
        self.assertEqual("25", check["difference"])

    def test_synthetic_sum_never_mixes_units(self):
        rule = dict(id="SYN", operator="sum", date="d", concept="Total", parts=["A", "B"])
        config = dict(version="test", rules=[rule])
        rows = [dict(source="XBRL", concept=esrs("d", name), context="x", unit="kg", value=v, valid=True,
                     numeric=True, nil=False, decimals="0", entity=["X"], period="P", dimensions={})
                for name, v in [("A", "3"), ("B", "4"), ("Total", "8")]]
        self.assertEqual("OK", next(business_rules(config, rows, "d"))["status"])
        rows[0]["unit"] = "t"
        self.assertIn("Komponenten", next(business_rules(config, rows, "d"))["status"])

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
