import unittest
import argparse
from contextlib import redirect_stderr
from datetime import datetime
from decimal import Decimal
from io import StringIO
from unittest.mock import Mock, patch
import warnings
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
from zipfile import ZipFile

from arelle import ValidateXbrlCalcs, XbrlConst
from arelle.ModelInstanceObject import ModelFact
from arelle.ModelValue import qname
from arelle.XmlValidateConst import VALID

from esef_reference import check_archive, suite_groups
from check_roundtrip import check_reports
from run import analyze, empty_result, findings, main, reference_links, validate
from model import anchors, calculations, reconcile, statements, typed_members
from views import language_comparison, waterfall
from business import article8, business_rules, cross_report, disclosures, esrs, materiality
from audit import compare, issues


class AssuranceTests(unittest.TestCase):
    def test_cli_requires_matching_inputs(self):
        for options, message in [
            (["--compare-en", "en.xml"], "--compare-en benötigt --date"),
            (["--inputs", "plan.json"], "--inputs benötigt --date"),
            (["--extension", "urn:demo"], "--extension benötigt --esef"),
            (["--profile", "esef"], "--profile benötigt --esef"),
            (["--suite", "cases.zip"], "explizites --profile"),
        ]:
            with self.subTest(options=options), patch("sys.argv", ["run.py", *options]), \
                    redirect_stderr(StringIO()) as stderr, self.assertRaises(SystemExit) as error:
                main()
            self.assertEqual(2, error.exception.code)
            self.assertIn(message, stderr.getvalue())

    def test_regression_gate_requires_baseline_and_rejects_increases(self):
        date = "2026-08-30"
        with patch("sys.argv", ["run.py", "--date", date, "--fail-on-new"]), \
                patch("run.analyze") as check:
            for changes in (None, [{"status": "Neu"}], [{"status": "Häufiger"}]):
                check.return_value = changes
                with redirect_stderr(StringIO()) as stderr, self.assertRaises(SystemExit) as error:
                    main()
                self.assertEqual(2, error.exception.code)
                self.assertIn(date, stderr.getvalue())
            check.return_value = [{"status": "Nicht mehr beobachtet"}]
            main()

    def test_inactive_esef_profile_cannot_pass_or_extract_facts(self):
        with TemporaryDirectory() as tmp, patch("run.Session") as session:
            path = Path(tmp) / "report.zip"
            with ZipFile(path, "w") as archive:
                archive.writestr("reports/sample.xhtml", "<html/>")
            engine = session.return_value.__enter__.return_value
            engine.get_logs.return_value = '{"log":[]}'
            engine.get_models.return_value = []
            engine.run.return_value = True
            result = empty_result("demo")
            args = argparse.Namespace(profile="esef", package=[])
            validate(path, "ESEF", args, result)
            row, = result["esef"]
            self.assertFalse(row["activated"])
            self.assertIn("unvollständig", row["status"])
            self.assertEqual(["reports/sample.xhtml"], row["files"])
            with self.assertRaisesRegex(RuntimeError, "unvollständig"):
                validate(path, "XBRL", args, result)
            with self.assertRaises(FileNotFoundError):
                validate(path.with_suffix(".missing"), "XBRL", args, result)

    def test_active_esef_model_exposes_statements_and_extension_anchors(self):
        concept = SimpleNamespace(qname=qname("{ext}Cash"), isItem=True, isAbstract=False,
                                  label=lambda lang: "Cash")
        ctx = SimpleNamespace(isForeverPeriod=True, qnameDims={}, entityIdentifier=("scheme", "id"))
        fact = SimpleNamespace(qname=concept.qname, concept=concept, objectIndex=1, context=ctx,
                               contextID="c", unit=None, unitID=None, isNil=False, isNumeric=False,
                               value="reported", xValue="reported", xValid=VALID, id="f", sourceline=1,
                               xmlLang="en", decimals=None)
        tree = SimpleNamespace(linkRoleUris=["balance"], rootConcepts=[concept],
                               fromModelObject=lambda node: [], modelRelationships=[])
        manager = SimpleNamespace(validateDisclosureSystem=True, disclosureSystem=SimpleNamespace(names=["esef"]))
        model = SimpleNamespace(modelManager=manager, modelDocument=object(), factsInInstance=[fact],
                                factsByQname={concept.qname: [fact]}, qnameConcepts={concept.qname: concept},
                                relationshipSet=lambda *args: tree, roleTypes={}, hasXDT=False,
                                contexts={}, units={}, urlDocs={})
        with patch("run.Session") as session, patch("model.getDuplicateFactSets", return_value=[]):
            engine = session.return_value.__enter__.return_value
            engine.run.return_value = True
            engine.get_models.return_value = [model]
            engine.get_logs.return_value = '{"log":[{"level":"error","code":"demo","message":{"text":"issue"}}]}'
            result = empty_result("demo")
            args = argparse.Namespace(profile="esef", package=[], extension=["ext"])
            validate(Path(__file__), "ESEF", args, result)
        self.assertEqual("ERROR · Meldungen prüfen", result["esef"][0]["status"])
        self.assertEqual("reported", result["statements"][0]["value"])
        self.assertEqual("{ext}Cash", result["anchors"][0]["concept"])
        self.assertIn("ohne direkten Anchor", result["anchors"][0]["status"])

    def test_roundtrip_rejects_errors_value_changes_and_wrong_counts(self):
        fact = dict(concept="K", entity=["A"], period="P", dimensions={}, unit="EUR",
                    language="", numeric=True, valid=True, nil=False, value="1", decimals="0", line=1)
        for findings, value, expected, message in [
            ([dict(level="FATAL", code="bad")], "1", (1, 1), "Arelle errors.*bad"),
            ([], "2", (1, 1), "K: Abweichung Wert"),
            ([], "1", (1, 2), "expected XBRL/iXBRL counts"),
        ]:
            result = dict(findings=findings, facts=[dict(fact, source="XBRL"),
                                                   dict(fact, source="iXBRL", value=value)])
            with self.subTest(message=message), patch("check_roundtrip.validate"), \
                    patch("check_roundtrip.empty_result", return_value=result), \
                    self.assertRaisesRegex(ValueError, message):
                check_reports(Path("."), "demo", expected)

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
            synthetic = target / "synthetic"
            synthetic.mkdir(parents=True)
            (synthetic / "index.html").touch()
            links = reference_links(target)
            for key in ("article8", "disclosures", "materiality"):
                self.assertEqual(f"synthetic/index.html#{key}", links[key][0]["href"])
            self.assertEqual(1, len(links["statements"]))

    def test_typed_context_excludes_explicit_axes(self):
        member = SimpleNamespace(tag="{ns}Code", stringValue="001", sourceline=7)
        ctx = SimpleNamespace(id="a", entityIdentifier=("scheme", "id"), isForeverPeriod=True,
                              qnameDims={qname("{ns}Axis"): SimpleNamespace(isExplicit=False, typedMember=member),
                                         qname("{ns}Other"): SimpleNamespace(isExplicit=True)})
        row, = typed_members(ctx, "XBRL", 3)
        self.assertEqual(("{ns}Axis", "{ns}Code", "001", 3), (row["axis"], row["domain"], row["value"], row["count"]))

    def test_esef_statement_stops_cycles_and_preserves_anchor_direction(self):
        root = SimpleNamespace(qname=qname("{base}Assets"), isItem=True, isAbstract=True)
        child = SimpleNamespace(qname=qname("{ext}Cash"), isItem=True, isAbstract=False,
                                label=lambda lang: "Cash")
        arc = SimpleNamespace(fromModelObject=root, toModelObject=child, linkrole="balance")
        cycle = SimpleNamespace(toModelObject=root)
        tree = SimpleNamespace(linkRoleUris=["balance"], rootConcepts=[root],
                               fromModelObject=lambda node: [arc] if node is root else [cycle])
        context = SimpleNamespace(isForeverPeriod=False, isInstantPeriod=True,
                                  instantDatetime=datetime(2026, 1, 1), qnameDims={})
        fact = SimpleNamespace(qname=child.qname, objectIndex=1, context=context, isNil=False,
                               value="100", unit=None)
        model = SimpleNamespace(roleTypes={"balance": [SimpleNamespace(definition="Assets")]},
                                factsByQname={child.qname: [fact]},
                                qnameConcepts={root.qname: root, child.qname: child})
        model.relationshipSet = lambda kind, *args: tree if kind == XbrlConst.parentChild else \
            SimpleNamespace(modelRelationships=[arc])
        row, = statements(model)
        self.assertEqual((1, ["{base}Assets"], "100", "2026-01-01T00:00:00"),
                         (row["depth"], row["path"], row["value"], row["period"]))
        link, = anchors(model, {"ext"}, [fact])
        self.assertEqual(1, link["count"])
        self.assertEqual([("weiter", "{base}Assets", "balance")], link["anchors"])
        self.assertEqual([], reconcile([{"source": "ESEF"}]))

    def test_calculation_negative_weight_and_ambiguous_components(self):
        ValidateXbrlCalcs.init()
        total, cost = qname("{ns}Total"), qname("{ns}Cost")
        arc = SimpleNamespace(fromModelObject=SimpleNamespace(qname=total), weight=-2,
                              toModelObject=SimpleNamespace(qname=cost), linkrole="expenses")
        model = SimpleNamespace(relationshipSet=lambda kind: SimpleNamespace(
            modelRelationships=[arc] if kind == XbrlConst.summationItem else []))
        context = SimpleNamespace(isEqualTo=lambda other: other is context)
        unit = SimpleNamespace(isEqualTo=lambda other: other is unit)

        def fact(name, value):
            return Mock(spec=ModelFact, qname=name, isNumeric=True, isNil=False, xValid=VALID,
                        context=context, contextID="c", unit=unit, decimals="0", precision=None,
                        value=str(value), xValue=Decimal(value))

        component = fact(cost, 5)
        row, = calculations(model, "XBRL", [fact(total, -10), component])
        self.assertEqual("Intervalle überlappen", row["status"])
        self.assertEqual([Decimal(-11), Decimal(-9)], list(map(Decimal, row["interval"])))
        row, = calculations(model, "XBRL", [fact(total, -15), component])
        self.assertEqual("Abweichung", row["status"])
        row, = calculations(model, "XBRL", [fact(total, -10), component, fact(cost, 6)])
        self.assertEqual(["{ns}Cost"], row["missing"])
        self.assertIsNone(row["interval"])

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
            rules.write_text("{", "utf8")
            with self.assertRaisesRegex(ValueError, r"rules\.json: .*line 1"):
                analyze(args, "2026-08-30")
            args.rules = Path(__file__).with_name("rules.json")
            with self.assertRaisesRegex(ValueError, "Datum stimmen nicht"):
                analyze(args, "2023-12-22")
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
        with self.assertRaisesRegex(ValueError, "Negative"):
            list(cross_report([dict(pair, tolerance=-1)], [row, other], "d"))
        checks = list(cross_report([dict(pair, tolerance=5)], [row, other], "d"))
        self.assertEqual("Innerhalb Toleranz", checks[0]["status"])
        self.assertIn("fehlt", next(cross_report([pair], [other], "d"))["status"])
        self.assertEqual("Nicht prüfbar", next(cross_report([pair], [row, dict(other, nil=True)], "d"))["status"])
        self.assertEqual("-5", next(cross_report([pair], [row, other], "d"))["difference"])
        other["entity"] = ["B"]
        self.assertIsNone(next(cross_report([pair], [row, other], "d"))["difference"])

    def test_synthetic_alignment_requires_evidence_and_reconciliation(self):
        row = dict(kpi="CapEx", currency="EUR", total=100,
                   activities=[dict(nace="D35", category="aligned", amount=75)])
        check = next(article8([row]))
        self.assertEqual(2, len(check["warnings"]))
        self.assertEqual("25", check["difference"])
        with self.assertRaisesRegex(ValueError, "Turnover"):
            list(article8([dict(row, kpi="Other")]))
        negative = dict(row, total=0, activities=[dict(category="other", amount=-1)])
        check, = article8([negative])
        self.assertIn("Negativer Betrag", check["warnings"])
        self.assertEqual({}, check["shares"])

    def test_disclosure_presence_requires_valid_non_nil_values(self):
        item = dict(standard="E1", requirement="E1-1", paragraph="1", concept="A", decision="anwendbar")
        fact = dict(source="XBRL", concept=esrs("d", "A"), valid=True, nil=False, context="c")
        for rows, status in [([], "Fehlt"), ([dict(fact, valid=False)], "Prüfen · Wert ungültig"),
                             ([dict(fact, nil=True)], "Prüfen · nur nil"), ([fact], "Wert vorhanden")]:
            result, = disclosures([item], rows, "d")
            self.assertEqual(status, result["status"])
        with self.assertRaisesRegex(ValueError, "Anwendbarkeit"):
            list(disclosures([dict(item, decision="unknown")], [], "d"))
        with self.assertRaisesRegex(ValueError, "Wesentlichkeitswerte"):
            list(materiality([dict(impact=5, financial=6)], []))

    def test_business_rules_reject_unsafe_operands_and_unknown_operators(self):
        rule = dict(id="R", date="d", concept="A", operator="minimum", limit=2)
        fact = dict(source="XBRL", concept=esrs("d", "A"), valid=True, numeric=True,
                    nil=False, context="c", value="2")
        config = dict(version="demo", rules=[rule])
        for row, status in [(fact, "OK"), (dict(fact, value="NaN"), "Nicht prüfbar"),
                            (dict(fact, nil=True), "Nicht prüfbar")]:
            result, = business_rules(config, [row], "d")
            self.assertEqual(status, result["status"])
        for invalid in [dict(rule, operator="sum", parts=["X", "X"]), dict(rule, operator="other")]:
            with self.assertRaises(ValueError):
                list(business_rules(dict(config, rules=[invalid]), [fact], "d"))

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
        self.assertIn("ungültig", reconcile([a, dict(b, valid=False, value="?")])[0]["status"])
        self.assertEqual("Abweichung Anzahl", reconcile([a, b, b])[0]["status"])
        self.assertIn("Wert", reconcile([a, dict(b, value="2")])[0]["status"])
        self.assertEqual(2, len(reconcile([a, dict(b, dimensions={"axis": "member"})])))

    def test_structured_warning_is_not_an_error(self):
        log = {"log": [{"code": "rule:1", "level": "warning", "refs": [{"sourceLine": 12}],
                        "message": {"text": "error margin"}}]}
        row = findings(log, "XBRL")[0]
        self.assertEqual(("WARNING", "rule:1", 12), (row["level"], row["code"], row["refs"][0]["sourceLine"]))
