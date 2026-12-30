"""Discover local taxonomy entry points or check a supplementary report offline."""

import argparse
from collections import Counter
import json
from pathlib import Path
import re
from xml.etree import ElementTree
from zipfile import BadZipFile, ZipFile

from arelle.api.Session import Session
from arelle.ModelDocument import Type
from arelle.RuntimeOptions import RuntimeOptions
from arelle.XmlValidateConst import VALID


TP = "{http://xbrl.org/2016/taxonomy-package}"
MANIFEST = "META-INF/taxonomyPackage.xml"


def discover(path):
    with ZipFile(path) as archive:
        manifests = [name for name in archive.namelist() if name.endswith("/" + MANIFEST)]
        if len(manifests) != 1:
            raise ValueError(f"Expected one package manifest in {path}")
        xml = archive.read(manifests[0])
    root = ElementTree.fromstring(xml)
    points = []
    for point in root.findall(f"{TP}entryPoints/{TP}entryPoint"):
        hrefs = [doc.get("href") for doc in point.findall(TP + "entryPointDocument")]
        if not hrefs or not all(hrefs):
            raise ValueError(f"Missing entry point document in {path}")
        points.append(dict(name=point.findtext(TP + "name"), documents=hrefs))
    identifier = root.findtext(TP + "identifier")
    if root.tag != TP + "taxonomyPackage" or not identifier or not points:
        raise ValueError(f"Missing taxonomy package identifier or entry points in {path}")
    return dict(source=str(path), identifier=identifier, version=root.findtext(TP + "version"),
                entryPoints=points)


def read_mapping(path, roles):
    data = json.loads(path.read_text("utf-8-sig"))
    fields = data.get("fieldMappings") if isinstance(data, dict) else None
    if not isinstance(fields, dict) or not fields:
        raise ValueError("Expected non-empty fieldMappings")
    for field, row in fields.items():
        if (not field.strip() or not isinstance(row, dict) or row.get("profile") not in roles
                or not isinstance(row.get("concept"), str)
                or not re.fullmatch(r"\{[^{}\s]+\}[^{}:\s]+", row["concept"])):
            raise ValueError(f"Expected selected profile and Clark QName for {field!r}")
    return fields


def coverage(model, roles, fields):
    concepts = {}
    for qname, concept in model.qnameConcepts.items():
        if not concept.isItem or concept.isAbstract:
            continue
        # Use the resolved schema path, not a prefix chosen by the report author.
        path = Path(concept.modelDocument.filepath)
        for role, package in roles.items():
            if path.is_relative_to(package):
                concepts[qname.clarkNotation] = role
    facts = Counter(f.qname.clarkNotation for f in model.factsInInstance
                    if not f.isNil and f.xValid >= VALID and f.context is not None)
    result = {}
    for role in roles:
        available = {q for q, owner in concepts.items() if owner == role}
        reported = available.intersection(facts)
        mapped = {row["concept"] for row in fields.values() if row["profile"] == role}
        result[role] = dict(items=len(available), facts=sum(facts[q] for q in reported),
                            reported=sorted(reported), unmapped=sorted(reported - mapped) if fields else None)
    checks = {}
    for name, row in fields.items():
        qname = row["concept"]
        if concepts.get(qname) != row["profile"]:
            status = "not-in-profile-dts"
        else:
            status = "covered" if facts[qname] else "missing-fact"
        checks[name] = dict(concept=qname, profile=row["profile"], status=status)
    return result, checks


def validate(report, roles, packages, fields):
    if not report.is_file():
        raise FileNotFoundError(report)
    options = RuntimeOptions(entrypointFile=str(report.resolve()), packages=packages,
                             disablePersistentConfig=True, internetConnectivity="offline",
                             validate=True, formulaUnsatisfiedAsserError=True,
                             keepOpen=True, logFile="logToBuffer")
    with Session() as session:
        success = session.run(options)
        messages = json.loads(session.get_logs("json"))["log"]
        findings = [m for m in messages if m["level"].lower() not in ("info", "debug")]
        models = session.get_models()
        if (not success or len(models) != 1 or models[0].modelDocument is None
                or models[0].modelDocument.type not in (Type.INSTANCE, Type.INLINEXBRL)):
            return dict(passed=False, error="Expected one loaded XBRL or inline report", findings=findings)
        model = models[0]
        profiles, checks = coverage(model, roles, fields)
        passed = (not any(isinstance(error, str) for error in model.errors)
                  and all(m["level"].lower() == "warning" for m in findings)
                  and all(row["facts"] for row in profiles.values())
                  and all(row["status"] == "covered" for row in checks.values()))
        return dict(passed=passed, profiles=profiles, fields=checks, findings=findings)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    profile = parser.add_mutually_exclusive_group(required=True)
    profile.add_argument("--article8", type=Path, help="Local Article 8 taxonomy ZIP")
    profile.add_argument("--vsme", type=Path, help="Local VSME taxonomy ZIP")
    parser.add_argument("--esrs", type=Path, help="Also require ESRS facts with Article 8")
    parser.add_argument("--package", action="append", type=Path, default=[], help="Additional local dependency")
    parser.add_argument("--report", type=Path, help="Local XBRL/iXBRL file; omit for discovery only")
    parser.add_argument("--mapping", type=Path, help="Expected fieldMappings JSON for this report")
    args = parser.parse_args(argv)
    if args.esrs and not args.article8:
        parser.error("--esrs requires --article8")
    if args.mapping and not args.report:
        parser.error("--mapping requires --report")
    roles = {key: path.resolve() for key, path in vars(args).items()
             if key in ("article8", "vsme", "esrs") and path}
    try:
        packages = {key: discover(path) for key, path in roles.items()}
        if len({p["identifier"] for p in packages.values()}) != len(roles):
            raise ValueError("Use distinct packages for each profile")
        dependencies = [discover(path.resolve()) for path in args.package]
        result = dict(packages=packages, dependencies=dependencies)
        if args.report:
            fields = read_mapping(args.mapping, roles) if args.mapping else {}
            sources = [p["source"] for p in [*packages.values(), *dependencies]]
            result.update(validate(args.report, roles, sources, fields))
    except (OSError, ValueError, BadZipFile, ElementTree.ParseError) as error:
        parser.error(str(error))
    print(json.dumps(result, indent=2))
    return 0 if result.get("passed", True) else 1


if __name__ == "__main__":
    raise SystemExit(main())
