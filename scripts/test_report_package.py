import json
from hashlib import sha256
from tempfile import TemporaryDirectory
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import report_package as rp


VERSION = "2023-12-22"
INPUT = b"""<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="de"
xmlns:link="http://www.xbrl.org/2003/linkbase" xmlns:xlink="http://www.w3.org/1999/xlink"
xmlns:ix="http://www.xbrl.org/2013/inlineXBRL" xmlns:i="http://www.xbrl.org/2003/instance">
<head><link rel="stylesheet" href="assets/report.css"/></head>
<body><script src="assets/report.js"/>
<link:schemaRef xlink:href="../../specifications/ESRS Set 1 XBRL Taxonomy/xbrl.efrag.org/taxonomy/esrs/2023-12-22/common/esrs_cor.xsd"/>
<i:identifier>529900T8BM49AURSDO55</i:identifier><i:endDate>2025-12-31</i:endDate>
<ix:nonNumeric>Test</ix:nonNumeric></body></html>"""


class ReportPackageTests(unittest.TestCase):
    def test_generated_dimensions_nil_and_design(self):
        markup = b"""<i:scenario xmlns:d="http://xbrl.org/2006/xbrldi"
            xmlns:esrs="https://xbrl.efrag.org/taxonomy/esrs/2023-12-22">
            <d:typedMember dimension="esrs:Example"><esrs:TYP>Europa</esrs:TYP></d:typedMember>
            </i:scenario><ix:nonFraction xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
            xsi:nil="true" unitRef="u_MWh"/>"""
        with TemporaryDirectory() as directory:
            assets = rp.Path(directory)
            (assets / "report.css").write_text("body{color:#abcdef}", encoding="utf8")
            _, report, _, count = rp.prepare(INPUT.replace(b"</body>", markup + b"</body>"), VERSION, assets)
            self.assertEqual(count, 2)
            for text in (b"#abcdef", b"Europa", b'xsi:nil="true"'):
                self.assertIn(text, report)

    def test_portable_archive_and_digest(self):
        name, report, uri, _ = rp.prepare(INPUT, VERSION)
        self.assertIn(b'https://xbrl.efrag.org/', report)
        self.assertIn(uri.encode(), report)
        self.assertIn(b"<style", report)
        for excluded in (b"<script", b"../", b"assets/", b"DOCTYPE"):
            self.assertNotIn(excluded, report)
        with TemporaryDirectory(dir=rp.ROOT) as directory:
            target = rp.Path(directory)
            path, digest, _ = rp.write_package(target, name, report)
            self.assertEqual(sha256(path.read_bytes()).hexdigest(), digest)
            self.assertEqual(path.with_suffix(".xbri.sha256").read_text().split(), [digest, path.name])
            with ZipFile(path) as package:
                manifest = name + "/META-INF/reportPackage.json"
                self.assertEqual(package.namelist(), [manifest, name + "/reports/report.xhtml"])
                self.assertEqual(json.loads(package.read(manifest))["documentInfo"]["documentType"],
                                 "https://xbrl.org/report-package/2023/xbri")
            self.assertEqual(rp.write_package(target, name, report)[1], digest)

    def test_disallow_resources_and_unsafe_paths(self):
        for markup in (b"<img src='file:///test'/>", b"<div onclick='alert()'/>",
                       b"<script>evil()</script>", b"<style>@import 'other.css';</style>",
                       br"<style>div { background:u\72l(https://example.org) }</style>",
                       b"<meta http-equiv='refresh' content='1'/>", b"<a href='../foo'/>"):
            with self.subTest(markup), self.assertRaises(ValueError):
                rp.prepare(INPUT.replace(b"</body>", markup + b"</body>"), VERSION)
        with self.assertRaises(ValueError):
            rp.prepare(INPUT, "2026-08-30")
        for name in ("../x", "C:\\test", "a" * 130):
            with self.assertRaises(ValueError):
                rp.write_package(rp.ROOT, name, INPUT)

    def test_dashboard_keeps_validation_failures_and_escapes_data(self):
        with TemporaryDirectory(dir=rp.ROOT) as directory:
            target = rp.Path(directory)
            result = dict(files=[dict(path="example")], facts=1, schema="test",
                          validation=dict(status="Fehler", models=0, facts=0, log=["</script><script>"]))
            rp.publish(target, result)
            self.assertNotIn("</script><script>", (target / "index.html").read_text("utf8"))
            checks = json.loads((target / "results.json").read_text("utf8"))["checks"]
            self.assertIn("Fehler", [check["status"] for check in checks])

    @patch.object(rp, "Session")
    def test_validator_does_not_infer_success_from_exit_alone(self, session):
        run = session.return_value.__enter__.return_value
        run.run.return_value = True
        run.get_logs.return_value = '{"log":[]}'
        run.get_models.return_value = []
        self.assertEqual(rp.validate(rp.ROOT, rp.ROOT, 1)["status"], "Fehler")
        model = unittest.mock.Mock(facts=[1], errors=[])
        run.get_models.return_value = [model]
        for level, state in (("error", "Fehler"), ("warning", "Warnung"), ("info", "OK")):
            run.get_logs.return_value = json.dumps({"log": [{"level": level}]})
            self.assertEqual(rp.validate(rp.ROOT, rp.ROOT, 1)["status"], state)
