"""Validate checked-in inputs without starting the reporting pipeline or Arelle."""

import json
from pathlib import Path
import unittest

from jsonschema import Draft202012Validator, FormatChecker, ValidationError

from esrs_views import read_fields


ROOT = Path(__file__).resolve().parents[1]
EXAMPLES = {
    "report-input": ["src/main/resources/testdata/*.json"],
    "mapping": ["mapping/map-*.json", "mapping/domains/**/*.json", "src/test/resources/mapping-*.json"],
    "layout-map": ["mapping/report-layout-map.json"],
    "scope": ["mapping/scopes/*.json"],
    "assurance-plan": ["scripts/assurance/synthetic.json"],
    "assurance-rules": ["scripts/assurance/rules.json"],
}


def load(path):
    return json.loads(path.read_text(encoding="utf-8-sig"))


class SchemaTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.validators = {}
        for name in EXAMPLES:
            schema = load(ROOT / "schemas" / f"{name}.schema.json")
            Draft202012Validator.check_schema(schema)
            cls.validators[name] = Draft202012Validator(schema, format_checker=FormatChecker())

    def test_examples(self):
        # The invalid draft fixture has a nonexistent taxonomy concept, not a structural error.
        for name, patterns in EXAMPLES.items():
            for pattern in patterns:
                paths = sorted(ROOT.glob(pattern))
                self.assertTrue(paths, pattern)
                for path in paths:
                    with self.subTest(path=path.relative_to(ROOT)):
                        self.validators[name].validate(load(path))

    def test_sample_reports_cover_their_project_scopes(self):
        layout = set(load(ROOT / "mapping/report-layout-map.json")["placeholders"].values())
        for date, scope_name, suffix in (("2023-12-22", "full", ""), ("2026-08-30", "draft", "-draft")):
            with self.subTest(date=date):
                scope = load(ROOT / f"mapping/scopes/esrs-{scope_name}-scope.json")
                mapped = read_fields(ROOT / f"mapping/map-esrs-{date}.json").keys()
                report = load(ROOT / f"src/main/resources/testdata/fictive-esrs-input{suffix}.json")
                supplied = {fact["field"] for fact in report["facts"] if str(fact["value"]).strip()}
                self.assertFalse(set(scope["requiredFields"]) - supplied)
                self.assertFalse(supplied - mapped)
                self.assertFalse(set(scope["requiredTemplateFields"]) - (layout & supplied))

    def test_import_graph(self):
        def visit(path, ancestors):
            path = path.resolve()
            self.assertNotIn(path, ancestors, "Cyclic mapping import")
            document = load(path)
            self.validators["mapping"].validate(document)
            for imported in document.get("imports", []):
                visit(path.parent / imported, ancestors + [path])

        for path in (ROOT / "mapping").glob("map-*.json"):
            visit(path, [])

    def test_report(self):
        for section, key, invalid in [
            ("period", "startDate", "2025-02-29"),
            ("entity", "identifier", ""),
            ("facts", "value", " "),
            ("facts", "decimalsOverride", 0.5),
            ("facts", "dimensions", [{"axis": "esrs:A", "member": "esrs:M"}]),
        ]:
            report = load(ROOT / "src/main/resources/testdata/fictive-esrs-input.json")
            target = report["facts"][0] if section == "facts" else report[section]
            target[key] = invalid
            with self.subTest(key=key), self.assertRaises(ValidationError):
                self.validators["report-input"].validate(report)

    def test_mapping(self):
        validator = self.validators["mapping"]
        for imports in ["domain.json", [" "], [42]]:
            with self.subTest(imports=imports), self.assertRaises(ValidationError):
                validator.validate({"imports": imports, "fieldMappings": {}})
        with self.assertRaises(ValidationError):
            validator.validate({"imports": ["domain.json"]})
        for update in [{"concept": "MissingPrefix"}, {"type": "boolean"}, {"period": "forever"},
                       {"dimensions": [{"axis": "esrs:A"}]}]:
            entry = {"concept": "esrs:Example", "type": "text", **update}
            with self.subTest(update=update), self.assertRaises(ValidationError):
                validator.validate({"fieldMappings": {"example": entry}})

    def test_layout_and_scope(self):
        with self.assertRaises(ValidationError):
            self.validators["layout-map"].validate({"placeholders": {"foo": []}})
        for scope in [{"minimumMappedFields": -1}, {"requiredFields": ["x", "x"]},
                      {"requiredTemplateFields": "x"}]:
            with self.subTest(scope=scope), self.assertRaises(ValidationError):
                self.validators["scope"].validate(scope)

    def test_assurance_plan(self):
        validator = self.validators["assurance-plan"]
        plan = load(ROOT / "scripts/assurance/synthetic.json")
        plan["pairs"] = [{"esrs": "Revenue", "ifrs": "{demo}Sales", "tolerance": 0}]
        validator.validate(plan)
        for item, key, invalid in [
            (plan["pairs"][0], "tolerance", -1),
            (plan["pairs"][0], "ifrs", "ifrs:Sales"),
            (plan["topics"][0], "impact", 5.1),
            (plan["disclosures"][0], "decision", "unknown"),
            (plan["article8"][0]["activities"][0], "category", "eligible"),
        ]:
            original = item[key]
            item[key] = invalid
            with self.subTest(key=key), self.assertRaises(ValidationError):
                validator.validate(plan)
            item[key] = original

    def test_assurance_rules(self):
        validator = self.validators["assurance-rules"]
        rule = {"id": "check", "date": "2026-08-30", "concept": "Total", "operator": "sum"}
        config = {"version": "test", "rules": [rule]}
        for parts in [[], ["A", "A"]]:
            rule["parts"] = parts
            with self.subTest(parts=parts), self.assertRaises(ValidationError):
                validator.validate(config)
        rule["parts"] = ["A", "B"]
        validator.validate(config)
        del rule["parts"]
        rule["operator"] = "minimum"
        with self.assertRaises(ValidationError):
            validator.validate(config)


if __name__ == "__main__":
    unittest.main()
