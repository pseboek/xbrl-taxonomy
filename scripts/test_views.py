import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch

import esrs_views
import start_portal
from reference_network import graph


class ViewTests(unittest.TestCase):
    def setUp(self):
        directory = TemporaryDirectory(dir=Path(__file__).parent)
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)

    def write(self, name, text):
        path = self.root / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding="utf-8")
        return path

    def test_portal_only_links_existing_pages_and_skips_fallback_viewer(self):
        self.write("2023-12-22/assurance/index.html", "Assurance")
        self.write("2023-12-22/ixbrlviewer.js", "old script")
        viewer = self.write("2023-12-22/report-interaktiv.html", "Viewer export fallback")
        page = start_portal.generate(self.root)
        html = page.read_text("utf8")
        self.assertIn('href="2023-12-22/assurance/index.html#statements"', html)
        self.assertNotIn('href="2026-08-30/', html)
        self.assertNotIn('href="2023-12-22/report-interaktiv.html"', html)
        viewer.write_text('<script src="ixbrlviewer.js"></script>', "utf8")
        self.assertIn('href="2023-12-22/report-interaktiv.html"', start_portal.generate(self.root).read_text("utf8"))

    def test_graph_merges_local_fragments_but_preserves_external_targets(self):
        self.write("META-INF/catalog.xml", """
            <catalog xmlns="urn:oasis:names:tc:entity:xmlns:xml:catalog">
              <rewriteURI uriStartString="https://xbrl.efrag.org/" rewritePrefix="../xbrl.efrag.org/"/>
            </catalog>""")
        schema = "xbrl.efrag.org/base.xsd"
        source = "xbrl.efrag.org/links/ref.xml"
        self.write(schema, "<schema/>")
        self.write(source, """
            <links xmlns:xlink="http://www.w3.org/1999/xlink">
              <loc xlink:href="../base.xsd#A"/>
              <loc xlink:href="https://xbrl.efrag.org/base.xsd#B"/>
              <loc xlink:href="#self"/>
              <loc xlink:href="../absent.xsd#C"/>
              <loc xlink:href="https://other.example/base.xsd#A"/>
              <loc xlink:href="https://other.example/base.xsd#B"/>
            </links>""")

        data = graph(self.root)
        nodes = data["nodes"]
        targets = {nodes[b]["path"]: (nodes[b]["kind"], sum(counts.values()))
                   for a, b, counts in data["edges"] if nodes[a]["path"] == source}
        self.assertEqual(targets, {
            schema: ("xsd", 2),
            source: ("xml", 1),
            "xbrl.efrag.org/absent.xsd": ("missing", 1),
            "https://other.example/base.xsd#A": ("external", 1),
            "https://other.example/base.xsd#B": ("external", 1),
            "http://www.w3.org/1999/xlink": ("uri", 1),
        })

    def test_report_matches_namespace_and_keeps_zero_but_not_blank_input(self):
        self.write("mapping/scopes/esrs-full-scope.json", '{"requiredFields":["current"]}')
        self.write("mapping/map-esrs-2023-12-22.json", """
            {"fieldMappings":{"current":{"concept":"esrs:Revenue"},
                              "prior":{"concept":"esrs:Revenue"}}}""")
        self.write("src/main/resources/testdata/fictive-esrs-input.json", """
            {"facts":[{"field":"current","value":0},{"field":"prior","value":" "}]}""")
        self.write("output/2023-12-22/report-instance.xml", """
            <xbrl xmlns="http://www.xbrl.org/2003/instance"
                  xmlns:e="https://xbrl.efrag.org/taxonomy/esrs/2023-12-22">
              <unit id="money"><measure>iso4217:EUR</measure></unit>
              <e:Revenue contextRef="year" unitRef="money">0</e:Revenue>
              <Revenue contextRef="other">42</Revenue>
            </xbrl>""")
        revenue = dict(fields=[], scope=[], filled=[], facts=[])
        with patch.object(esrs_views, "ROOT", self.root):
            self.assertTrue(esrs_views.add_report("2023-12-22", {"Revenue": revenue}))
        self.assertCountEqual(revenue["fields"], ["current", "prior"])
        self.assertEqual(revenue["scope"], ["current"])
        self.assertEqual(revenue["filled"], ["current"])
        self.assertEqual(revenue["facts"], [
            {"context": "year", "value": "0", "unit": "iso4217:EUR"}
        ])

    def test_arelle_log_joins_continuations_and_parses_decimal_comma(self):
        path = self.write("arelle.log", "\ufeff[warning] missing label\n  line 4\n\n"
                          "[info] validated in 1,25 secs\n")
        warning, timing = esrs_views.arelle_log(path)
        self.assertEqual(warning["level"], "Warnung")
        self.assertEqual(warning["message"], "missing label\nline 4")
        self.assertEqual((timing["phase"], timing["seconds"]), ("validated", 1.25))


if __name__ == "__main__":
    unittest.main()
