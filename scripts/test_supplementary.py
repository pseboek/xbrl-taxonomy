"""Synthetic local taxonomy packages; no official packages or network required."""

from contextlib import redirect_stderr
from io import StringIO
import json
from pathlib import Path
from shutil import rmtree
import subprocess
import sys
import unittest
from uuid import uuid4
from zipfile import ZipFile

import supplementary


def package(root, name):
    uri = f"https://example.invalid/{name}"
    files = {
        "META-INF/taxonomyPackage.xml": f"""
<taxonomyPackage xmlns="http://xbrl.org/2016/taxonomy-package" xml:lang="en">
  <identifier>{uri}</identifier><name>{name}</name><version>1</version>
  <entryPoints><entryPoint><name>All</name><entryPointDocument href="{uri}/main.xsd"/>
  </entryPoint></entryPoints>
</taxonomyPackage>""",
        "META-INF/catalog.xml": f"""
<catalog xmlns="urn:oasis:names:tc:entity:xmlns:xml:catalog">
  <rewriteURI uriStartString="{uri}/" rewritePrefix="../schemas/"/>
</catalog>""",
        "schemas/main.xsd": f"""
<schema xmlns="http://www.w3.org/2001/XMLSchema" xmlns:xbrli="http://www.xbrl.org/2003/instance"
        targetNamespace="{uri}" elementFormDefault="qualified">
  <import namespace="http://www.xbrl.org/2003/instance"
          schemaLocation="http://www.xbrl.org/2003/xbrl-instance-2003-12-31.xsd"/>
  <element name="Metric" type="xbrli:booleanItemType" substitutionGroup="xbrli:item"
           xbrli:periodType="instant" nillable="true"/>
</schema>""",
    }
    path = root / f"{name}.zip"
    with ZipFile(path, "w") as archive:
        for file, text in files.items():
            archive.writestr(f"{name}/{file}", text)
    return str(path)


class ProfileTests(unittest.TestCase):
    def setUp(self):
        self.root = Path.cwd() / f"fixture-{uuid4().hex}"
        self.root.mkdir()
        self.addCleanup(rmtree, self.root)

    def run_cli(self, *args):
        # Isolate Arelle package handles so Windows can remove the fixture ZIPs.
        script = Path(__file__).with_name("supplementary.py")
        run = subprocess.run([sys.executable, "-B", script, *args], capture_output=True, text=True)
        self.assertIn(run.returncode, (0, 1), run.stderr)
        self.assertTrue(run.stdout, run.stderr)
        return run.returncode, json.loads(run.stdout)

    def report(self, **values):
        refs = "".join(f'<link:schemaRef xlink:type="simple" xlink:href="https://example.invalid/{n}/main.xsd"/>'
                       for n in values)
        facts = "".join(f'<Metric xmlns="https://example.invalid/{n}" contextRef="c">{v}</Metric>'
                        for n, v in values.items() if v is not None)
        path = self.root / "report.xbrl"
        path.write_text(f"""
<xbrl xmlns="http://www.xbrl.org/2003/instance" xmlns:link="http://www.xbrl.org/2003/linkbase"
      xmlns:xlink="http://www.w3.org/1999/xlink">
  {refs}
  <context id="c"><entity><identifier scheme="https://example.invalid">abc</identifier></entity>
    <period><instant>2025-12-31</instant></period></context>
  {facts}
</xbrl>""", "utf8")
        return str(path)

    def test_combined_needs_both_packages_facts_not_just_schema_refs(self):
        args = ["--article8", package(self.root, "article8"), "--esrs", package(self.root, "esrs")]
        code, data = self.run_cli(*args, "--report", self.report(article8="false", esrs="true"))
        self.assertEqual(0, code, data)
        self.assertEqual(1, data["profiles"]["esrs"]["facts"])
        code, data = self.run_cli(*args, "--report", self.report(article8="false", esrs=None))
        self.assertEqual(1, code)
        self.assertEqual(0, data["profiles"]["esrs"]["facts"])

    def test_discovery_and_vsme_mapping(self):
        args = ["--vsme", package(self.root, "vsme")]
        code, data = self.run_cli(*args)
        self.assertEqual(["https://example.invalid/vsme/main.xsd"],
                         data["packages"]["vsme"]["entryPoints"][0]["documents"])
        mapping = self.root / "mapping.json"
        args.extend(["--report", self.report(vsme="true"), "--mapping", str(mapping)])
        for namespace, expected in [("vsme", 0), ("esrs", 1)]:
            row = dict(profile="vsme", concept=f"{{https://example.invalid/{namespace}}}Metric")
            mapping.write_text(json.dumps(dict(fieldMappings=dict(example=row))), "utf8")
            code, data = self.run_cli(*args)
            self.assertEqual(expected, code, data)
            self.assertEqual(expected, len(data["profiles"]["vsme"]["unmapped"]))

    def test_invalid_fact_is_a_failure(self):
        code, data = self.run_cli("--vsme", package(self.root, "vsme"), "--report", self.report(vsme="bad"))
        self.assertEqual(1, code)
        self.assertTrue(data["findings"])

    def test_rejects_incomplete_package_manifests(self):
        path = self.root / "invalid.zip"
        for manifest, message in [
            (None, "Expected one package manifest"),
            ("<taxonomyPackage/>", "Missing taxonomy package identifier or entry points"),
            ('<taxonomyPackage xmlns="http://xbrl.org/2016/taxonomy-package">'
             '<entryPoints><entryPoint><entryPointDocument/></entryPoint></entryPoints>'
             '</taxonomyPackage>', "Missing entry point document"),
        ]:
            with self.subTest(message=message):
                with ZipFile(path, "w") as archive:
                    if manifest:
                        archive.writestr("profile/META-INF/taxonomyPackage.xml", manifest)
                with self.assertRaisesRegex(ValueError, message):
                    supplementary.discover(path)

    def test_schema_is_not_a_report(self):
        source = package(self.root, "vsme")
        schema = self.root / "main.xsd"
        with ZipFile(source) as archive:
            schema.write_bytes(archive.read("vsme/schemas/main.xsd"))
        code, data = self.run_cli("--vsme", source, "--report", schema)
        self.assertEqual(1, code)
        self.assertFalse(data["passed"])
        self.assertIn("Expected one loaded XBRL or inline report", data["error"])

    def test_rejects_invalid_profile_and_report_inputs(self):
        source = package(self.root, "vsme")
        args = ["--vsme", source]
        for options, message in [
            ([*args, "--esrs", source], "--esrs requires --article8"),
            ([*args, "--mapping", "fields.json"], "--mapping requires --report"),
            (["--article8", source, "--esrs", source], "Use distinct packages"),
            ([*args, "--report", str(self.root / "missing.xbrl")], "missing.xbrl"),
        ]:
            with self.subTest(options=options), redirect_stderr(StringIO()) as stderr:
                with self.assertRaises(SystemExit) as error:
                    supplementary.main(options)
                self.assertEqual(2, error.exception.code)
                self.assertIn(message, stderr.getvalue())

    def test_rejects_empty_mapping_wrong_profile_and_prefixed_name(self):
        mapping = self.root / "mapping.json"
        for fields, message in [
            ({}, "non-empty fieldMappings"),
            ({"x": {"profile": "esrs", "concept": "{urn:test}Metric"}}, "selected profile"),
            ({"x": {"profile": "vsme", "concept": "vsme:Metric"}}, "Clark QName"),
        ]:
            with self.subTest(fields=fields):
                mapping.write_text(json.dumps({"fieldMappings": fields}), "utf8")
                with self.assertRaisesRegex(ValueError, message):
                    supplementary.read_mapping(mapping, {"vsme"})

    def test_unresolved_reference_fails_offline_even_with_profile_fact(self):
        report = self.report(vsme="true", unknown=None)
        code, data = self.run_cli("--vsme", package(self.root, "vsme"), "--report", report)
        self.assertEqual(1, code)
        self.assertTrue(data["findings"])
