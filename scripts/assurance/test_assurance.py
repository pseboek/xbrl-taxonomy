import unittest
import argparse
import warnings
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from zipfile import ZipFile

from arelle.ModelValue import qname

from esef_reference import check_archive, suite_groups
from run import analyze, findings, reference_links, validate
from model import reconcile, typed_members
from views import language_comparison, waterfall
from business import article8, business_rules, cross_report, esrs
from audit import compare, issues


class AssuranceTests(unittest.TestCase):
    def test_public_statements_remain_separate_from_esrs_results(self):
        with TemporaryDirectory() as tmp:
            target = Path(tmp) / "2026-08-30" / "assurance"
            self.assertEqual({}, reference_links(target))
            folder = Path(tmp) / "esef-2025"
            folder.mkdir()
            (folder / "213800FKA5MF17RJKT63.json").write_text(
                '{"statements":[{"label":"</script>example"}],"esef":[]}', "utf8")
            links = reference_links(target)
            self.assertEqual({"statements"}, set(links))
            self.assertEqual("../../esef-2025/213800FKA5MF17RJKT63.html#statements",
                             links["statements"][0]["href"])
            html = (folder / "213800FKA5MF17RJKT63.html").read_text("utf8")
            self.assertIn("kein ESRS-Prüfergebnis", html)
            self.assertNotIn("</script>example", html)

    def test_typed_context_excludes_explicit_axes(self):
        member = SimpleNamespace(tag="{ns}Code", stringValue="001", sourceline=7)
        ctx = SimpleNamespace(id="a", entityIdentifier=("scheme", "id"), isForeverPeriod=True,
                              qnameDims={qname("{ns}Axis"): SimpleNamespace(isExplicit=False, typedMember=member),
                                         qname("{ns}Other"): SimpleNamespace(isExplicit=True)})
        row, = typed_members(ctx, "XBRL", 3)
        self.assertEqual(("{ns}Axis", "{ns}Code", "001", 3), (row["axis"], row["domain"], row["value"], row["count"]))

    def test_waterfall_uses_signed_decimal_contributions_without_filling_gaps(self):
        original = dict(components=[dict(weight="1", value="0.1"), dict(weight="-2", value="0.3")],
                        missing=["Other"], interval=None)
        row, = waterfall([original])
        self.assertEqual("-0.5", row["subtotal"])
        self.assertEqual("0.1", row["components"][1]["start"])
        self.assertEqual(["Other"], row["missing"])
        self.assertNotIn("change", original["components"][0])

    def test_language_comparison_matches_aspects_not_context_ids_or_language(self):
        de = dict(source="iXBRL", concept="K", entity=["A"], period="P", dimensions={}, unit="EUR",
                  context="a", language="de-AT", numeric=True, valid=True, nil=False, value="1.0", decimals="1", line=1)
        en = dict(de, source="EN", language="en", context="b", value="1.00")
        row, = language_comparison([de, en, dict(de, source="XBRL")])
        self.assertEqual("Identisch", row["status"])
        row, = language_comparison([de, dict(en, value="0.7")])
        self.assertEqual("-0.3", row["delta"])
        row, = language_comparison([de, de, dict(en, value="2")])
        self.assertIsNone(row["delta"])
        self.assertEqual(["Abweichung Wert/Nil/Genauigkeit", "Abweichung Anzahl"], row["differences"])
        rows = language_comparison([de, dict(en, dimensions={"axis": "Europe"})])
        self.assertEqual(["Fehlt in EN", "Fehlt in DE"], [r["status"] for r in rows])
        row, = language_comparison([dict(de, numeric=False, value="Strom"), dict(en, numeric=False, value="Power")])
        self.assertEqual("Text/Wert verschieden", row["status"])
        self.assertEqual("Power", row["EN"][0]["value"])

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
