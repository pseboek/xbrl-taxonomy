from contextlib import redirect_stderr
from datetime import date, datetime
from io import BytesIO, StringIO
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from types import SimpleNamespace
import unittest
from unittest.mock import patch
from zipfile import ZipFile

from jsonschema import ValidationError
from lxml import etree as xml
from openpyxl import Workbook, load_workbook

import check_extension
import excel_import
from extension_taxonomy import NS, TP, WIDER


ROOT = Path(__file__).resolve().parents[1]
TEMPLATE = ROOT / "md-files" / "xbrl" / "meine_extension_vorlage.xlsx"
ENTRY = "beispiel-2026-12-31"
XL = "{" + NS["xlink"] + "}"


def workbook():
    book = Workbook()
    sheet = book.active
    sheet.title = "Report"
    sheet.append(["scheme", "identifier", "name", "startDate", "endDate", "instant"])
    sheet.append(["https://example.org", "001", "Bär AG", date(2026, 1, 1), "2026-12-31", False])
    facts = book.create_sheet("Facts")
    facts.append(["field", "value", "unitOverride", "decimalsOverride", "dimensions"])
    facts.append(["company.totalEnergyConsumption", "123.00", "MWh", 2,
                  '[{"axisQname":"esrs:Axis","memberQname":"esrs:Member"}]'])
    facts.append(["zero", 0, None, 0])
    facts.append(["flag", False])
    return book


class ExcelTests(unittest.TestCase):
    def setUp(self):
        folder = TemporaryDirectory(dir=ROOT / "scripts")
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)

    def test_formula_check_rejects_failed_session_and_unexpected_results(self):
        with patch("check_extension.Session") as session:
            engine = session.return_value.__enter__.return_value
            engine.run.return_value = False
            engine.get_logs.return_value = "validation interrupted"
            with self.assertRaisesRegex(RuntimeError, "validation interrupted"):
                check_extension.check(self.folder)
            engine.get_models.assert_not_called()

            engine.run.return_value = True
            passed = SimpleNamespace(id="bounds_VerpackungGesamt", countSatisfied=1, countNotSatisfied=0)
            failed = SimpleNamespace(id="bounds_VerpackungNeu", countSatisfied=0, countNotSatisfied=1)
            for assertions, errors in [([passed], []), ([passed, failed], ["xbrl:invalid"])]:
                with self.subTest(errors=errors):
                    engine.get_models.return_value = [SimpleNamespace(modelVariableSets=assertions, errors=errors)]
                    with self.assertRaisesRegex(ValueError, "Unexpected assertion results"):
                        check_extension.check(self.folder)

    def test_report_cli(self):
        source = self.folder / "input.xlsx"
        target = self.folder / "input.json"
        workbook().save(source)
        excel_import.main(["report", str(source), str(target)])
        result = json.loads(target.read_text("utf-8"))
        self.assertEqual(result["entity"]["identifier"], "001")
        self.assertEqual(result["period"]["startDate"], "2026-01-01")
        first, zero, flag = result["facts"]
        self.assertEqual(first["value"], "123.00")
        self.assertEqual(first["dimensions"][0]["memberQname"], "esrs:Member")
        self.assertEqual(first["unitOverride"], "MWh")
        self.assertEqual(zero["value"], "0")
        self.assertEqual(zero["decimalsOverride"], 0)
        self.assertEqual(flag["value"], "false")

    def test_report_rejects_bad_cells(self):
        for sheet, cell, value in [
            ("Report", "D2", datetime(2026, 1, 1, 12)), ("Report", "A3", "duplicate"),
            ("Facts", "E2", 42),
            ("Report", "B2", 100), ("Report", "E2", "2026-02-30"), ("Report", "D2", "2027-01-01"),
            ("Facts", "B2", "=1+1"), ("Facts", "B2", None), ("Facts", "E2", "[{}]"),
            ("Facts", "D2", 1.5), ("Facts", "C1", "value"),
        ]:
            with self.subTest(sheet=sheet, cell=cell), self.assertRaises((ValidationError, ValueError)):
                book = workbook()
                book[sheet][cell] = value
                excel_import.report(book)

    def test_blank_rows_and_small_numbers(self):
        book = workbook()
        book["Facts"].append([None, None])
        book["Facts"].append(["ratio", 1e-7])
        facts = json.loads(excel_import.report(book))["facts"]
        self.assertEqual(4, len(facts))
        self.assertEqual("0.0000001", facts[-1]["value"])

    def test_extension_rejects_changed_template_headers(self):
        for sheet, cell in [("DTS", "A1"), ("Concepts", "A2")]:
            with self.subTest(sheet=sheet):
                book = load_workbook(TEMPLATE)
                self.addCleanup(book.close)
                book[sheet][cell] = "wrong"
                with self.assertRaisesRegex(ValueError, f"Expected {sheet} template headers"):
                    excel_import.extension(book)

    def test_report_refuses_zip_output_before_writing(self):
        target = self.folder / "existing.zip"
        target.write_bytes(b"original")
        with redirect_stderr(StringIO()) as stderr, self.assertRaises(SystemExit):
            excel_import.main(["report", str(TEMPLATE), str(target)])
        self.assertIn("Expected a separate .json output", stderr.getvalue())
        self.assertEqual(b"original", target.read_bytes())

    def test_no_facts_in_extension_template(self):
        output = self.folder / "saved.json"
        output.write_bytes(b"saved")
        with redirect_stderr(StringIO()), self.assertRaises(SystemExit):
            excel_import.main(["report", str(TEMPLATE), str(output)])
        self.assertEqual(output.read_bytes(), b"saved")

    def test_template_package_cli(self):
        target = self.folder / "extension.zip"
        excel_import.main(["extension", str(TEMPLATE), str(target)])
        with ZipFile(target) as archive:
            docs = {name: xml.fromstring(archive.read(name)) for name in archive.namelist()}
        metadata = docs["extension/META-INF/taxonomyPackage.xml"]
        href = metadata.find(f".//{{{TP}}}entryPointDocument").get("href")
        catalog = docs["extension/META-INF/catalog.xml"][0]
        self.assertEqual(href, catalog.get("uriStartString") + ENTRY + ".xsd")
        stem = "extension/taxonomy/" + ENTRY
        schema = docs[stem + ".xsd"]
        self.assertEqual(len(schema.findall("xs:element", NS)), 4)
        self.assertNotIn(stem + "_def.xml", docs)
        labels = docs[stem + "_lab.xml"].findall(".//link:label", NS)
        self.assertEqual(labels[1].text, "Verpackungsgewicht gesamt")
        for kind, suffix, count in [("presentation", "_pre", 3), ("calculation", "_cal", 2)]:
            network = docs[stem + suffix + ".xml"]
            refs = {loc.get(XL + "label"): loc.get(XL + "href") for loc in network.findall(".//link:loc", NS)}
            arcs = network.findall(f".//link:{kind}Arc", NS)
            self.assertEqual(len(arcs), count)
            for arc in arcs[-2:]:
                self.assertTrue(refs[arc.get(XL + "from")].endswith("#mycomp_VerpackungGesamt"))
                if kind == "calculation":
                    self.assertEqual(arc.get("weight"), "1")

    def test_bounds_require_known_numeric_concepts_and_ordered_limits(self):
        book = load_workbook(TEMPLATE)
        sheet = book.create_sheet("Bounds")
        sheet.append(["concept", "minimum", "maximum"])
        sheet.append(["mycomp:VerpackungGesamt", -0.25, 100])
        with ZipFile(BytesIO(excel_import.extension(book))) as archive:
            stem = "extension/taxonomy/" + ENTRY
            schema = xml.fromstring(archive.read(stem + ".xsd"))
            self.assertIn(ENTRY + "_for.xml", schema.xpath("//link:linkbaseRef/@xlink:href", namespaces=NS))
            formula = xml.fromstring(archive.read(stem + "_for.xml"))
            self.assertEqual(formula.find(".//{*}valueAssertion").get("test"), "$value ge -0.25 and $value le 100")
            self.assertEqual(formula.find(".//{*}qname").text, sheet["A2"].value)
        sheet["B2"] = 101
        with self.assertRaisesRegex(ValueError, "Invalid bounds"):
            excel_import.extension(book)
        sheet["A2"] = "mycomp:VerpackungenAbstract"
        with self.assertRaisesRegex(ValueError, "numeric concept"):
            excel_import.extension(book)

    def test_explicit_anchors_only(self):
        book = load_workbook(TEMPLATE)
        anchors = book.create_sheet("Anchors")
        anchors.append(["wider", "narrower"])
        anchors.append(["esrs:DesignedRecyclabilityRateOfTheKeyProductsPackaging", "mycomp:VerpackungNeu"])
        with ZipFile(BytesIO(excel_import.extension(book))) as archive:
            tree = xml.fromstring(archive.read("extension/taxonomy/" + ENTRY + "_def.xml"))
        arc = tree.find(".//link:definitionArc", NS)
        self.assertEqual(arc.get(XL + "arcrole"), WIDER)
        loc = tree.find(".//link:loc", NS)
        self.assertEqual(loc.get(XL + "label"), arc.get(XL + "from"))
        self.assertIn("esrs.xsd#esrs_DesignedRecyclability", loc.get(XL + "href"))
        other = "esrs:PercentageOfKeyMaterialFromTotalWeightOfAllKeyMaterials"
        anchors.append(["mycomp:VerpackungNeu", other])
        anchors.append([other, "mycomp:VerpackungGesamt"])
        anchors.append(["mycomp:VerpackungGesamt", anchors["A2"].value])
        with self.assertRaisesRegex(ValueError, "Cyclic"):
            excel_import.extension(book)
        anchors["A2"] = "esrs:Unknown"
        with self.assertRaisesRegex(ValueError, "Invalid anchor"):
            excel_import.extension(book)

    def test_invalid_extension_inputs(self):
        for sheet, cell, value in [
            ("DTS", "D4", "../escape.xml"), ("DTS", "D5", "beispiel-2026-12-31_pre.xml"),
            ("Concepts", "C4", "VerpackungenAbstract"), ("Concepts", "H4", 3),
            ("Concepts", "I5", "mycomp:Unknown"), ("Concepts", "J5", 0),
        ]:
            with self.subTest(sheet=sheet, cell=cell), self.assertRaises(ValueError):
                book = load_workbook(TEMPLATE)
                book[sheet][cell] = value
                excel_import.extension(book)
