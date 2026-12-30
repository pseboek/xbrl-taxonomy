"""Export a standalone Inline Report Package from a generated ESRS example."""

import argparse
from datetime import date, datetime, timezone
from hashlib import sha256
import json
from pathlib import Path
import re
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

from arelle.api.Session import Session
from arelle.RuntimeOptions import RuntimeOptions
from lxml import etree as ET
import tinycss2


ROOT = Path(__file__).resolve().parents[1]
SCHEMAS = {
    "2023-12-22": ("ESRS Set 1 XBRL Taxonomy", "common/esrs_cor.xsd"),
    "2026-08-30": ("Revised-ESRS-Draft-XBRL-Taxonomy-September-2026", "esrs.xsd"),
}
HTML = "{http://www.w3.org/1999/xhtml}"
IX = "{http://www.xbrl.org/2013/inlineXBRL}"
XBRL = "{http://www.xbrl.org/2003/instance}"
REF = "{http://www.xbrl.org/2003/linkbase}schemaRef"
HREF = "{http://www.w3.org/1999/xlink}href"
LANG = "{http://www.w3.org/XML/1998/namespace}lang"
TYPE = "https://xbrl.org/report-package/2023/xbri"
MANIFEST = {"documentInfo": {"documentType": TYPE}}
ALLOWED = {
    HTML: "html head meta title body div h1 h2 h3 p span b strong em table thead tbody tr th td br section",
    IX: "header references resources hidden nonFraction nonNumeric continuation exclude",
    XBRL: "context entity identifier period instant startDate endDate scenario unit measure divide unitNumerator unitDenominator",
    "{http://xbrl.org/2006/xbrldi}": "explicitMember typedMember",
    "{https://xbrl.efrag.org/taxonomy/esrs/2023-12-22}": "TYP LIT",
    "{https://xbrl.efrag.org/taxonomy/esrs/2026-08-30}": "esrs_TYP",
}
ELEMENTS = {ns + tag for ns, tags in ALLOWED.items() for tag in tags.split()} | {REF}
ATTRS = set("id name class type scheme contextRef decimals unitRef scale sign format escape continuedAt".split())
ATTRS.update({LANG, "{http://www.w3.org/1999/xlink}type", "dimension",
              "{http://www.w3.org/2001/XMLSchema-instance}nil"})


def check_css(tokens):
    for token in tokens:
        if (token.type in {"url", "error"}
                or token.type == "at-keyword" and token.lower_value != "media"
                or token.type == "function" and token.lower_name not in {
                    "var", "radial-gradient", "linear-gradient"}):
            raise ValueError("Unsupported CSS resource or expression")
        for field in ("content", "arguments"):
            check_css(getattr(token, field, ()))


def prepare(source, version, assets=ROOT / "templates" / "assets"):
    folder, entry = SCHEMAS[version]
    relative = f"xbrl.efrag.org/taxonomy/esrs/{version}/{entry}"
    uri = "https://" + relative
    parser = ET.XMLParser(no_network=True, resolve_entities=False, remove_pis=True)
    root = ET.fromstring(source, parser)
    dtd = root.getroottree().docinfo.internalDTD
    if root.tag != HTML + "html" or (dtd is not None and list(dtd.iterentities())):
        raise ValueError("Expected XHTML without entity declarations")
    for script in root.iter(HTML + "script"):
        if script.get("src") != "assets/report.js" or len(script) or (script.text or "").strip():
            raise ValueError("Unexpected script")
        script.getparent().remove(script)
    for link in root.iter(HTML + "link"):
        if dict(link.attrib) != {"href": "assets/report.css", "rel": "stylesheet"} or len(link):
            raise ValueError("Unexpected stylesheet")
        css = (assets / "report.css").read_text("utf8")
        check_css(tinycss2.parse_component_value_list(css))
        link.tag = HTML + "style"
        link.attrib.clear()
        link.set("type", "text/css")
        link.text = css
    references = list(root.iter(REF))
    if len(references) != 1 or references[0].get(HREF) not in {
            uri, f"../../specifications/{folder}/{relative}"}:
        raise ValueError("Expected one matching ESRS schemaRef")
    references[0].set(HREF, uri)
    for node in root.iter("*"):
        if node.tag == HTML + "style":
            check_css(tinycss2.parse_component_value_list(node.text or ""))
            if len(node):
                raise ValueError("Unexpected stylesheet content")
        elif node.tag not in ELEMENTS:
            raise ValueError(f"Unexpected element: {node.tag}")
        for key, value in node.items():
            if key in ATTRS or key == HREF and node.tag == REF:
                continue
            if key == "style" and value == "display:none":
                continue
            if node.tag == HTML + "meta" and (key == "content" or
                    key == "http-equiv" and value.lower() == "content-type"):
                continue
            raise ValueError(f"Unexpected attribute: {key}")

    entities = {n.text for n in root.iter(XBRL + "identifier")}
    lang = root.get(LANG, "")
    if (len(entities) != 1 or not re.fullmatch("[A-Z0-9]{20}", next(iter(entities)) or "")
            or not re.fullmatch("[a-z]{2}", lang)):
        raise ValueError("Expected one 20-character entity and a two-letter language")
    end = max(date.fromisoformat(n.text or "") for n in root.iter(XBRL + "endDate", XBRL + "instant"))
    facts = sum(1 for _ in root.iter(IX + "nonFraction", IX + "nonNumeric"))
    if not facts:
        raise ValueError("No inline facts")
    name = f"{entities.pop()}-{end}-{lang}"
    return name, ET.tostring(root, encoding="UTF-8", xml_declaration=True), uri, facts


def write_package(target, name, report):
    members = {
        f"{name}/META-INF/reportPackage.json": json.dumps(MANIFEST).encode(),
        f"{name}/reports/report.xhtml": report,
    }
    if not re.fullmatch("[A-Z0-9]{20}-[0-9]{4}-[0-9]{2}-[0-9]{2}-[a-z]{2}", name) or max(
            map(len, members)) > 128:
        raise ValueError("Unsafe or excessive archive path")
    target.mkdir(parents=True, exist_ok=True)
    archive = target / (name + ".xbri")
    with ZipFile(archive, "w") as package:
        for path, data in members.items():
            package.writestr(ZipInfo(path), data, compress_type=ZIP_DEFLATED)
    with ZipFile(archive) as package:
        if package.namelist() != list(members) or any(
                package.read(path) != data for path, data in members.items()):
            raise ValueError("Archive read-back failed")
    digest = sha256(archive.read_bytes()).hexdigest()
    archive.with_suffix(".xbri.sha256").write_text(f"{digest}  {archive.name}\n", "ascii")
    files = [dict(path=path, size=len(data), hash=sha256(data).hexdigest(),
                  content=data.decode()) for path, data in members.items()]
    return archive, digest, files


def validate(archive, taxonomy, expected):
    options = RuntimeOptions(entrypointFile=str(archive.resolve()), reportPackage=True,
                             validate=True, utrValidate=True, calcs="c11r", internetConnectivity="offline",
                             disablePersistentConfig=True, keepOpen=True, logFile="logToBuffer",
                             packages=[str(taxonomy.resolve())])
    with Session() as session:
        success = session.run(options)
        log = json.loads(session.get_logs("json"))["log"]
        models = session.get_models()
        loaded = sum(len(m.facts) for m in models)
        errors = [code for m in models for code in m.errors]
        failed = not success or len(models) != 1 or loaded != expected or errors or any(
            row["level"].upper() in {"ERROR", "CRITICAL", "FATAL"} for row in log)
        status = "Fehler" if failed else "Warnung" if any(
            row["level"].upper() == "WARNING" for row in log) else "OK"
        return dict(status=status, models=len(models), facts=loaded, errors=errors, log=log)


def validate_offline(archive, version, expected):
    folder = ROOT / "specifications" / SCHEMAS[version][0]
    taxonomy = archive.parent / "cache" / f"taxonomy-{version}.zip"
    taxonomy.parent.mkdir(exist_ok=True)
    with ZipFile(taxonomy, "w", ZIP_DEFLATED) as package:
        for subdir in ("META-INF", "xbrl.efrag.org"):
            for path in (folder / subdir).rglob("*"):
                if path.is_file():
                    package.write(path, "esrs/" + path.relative_to(folder).as_posix())
    return validate(archive, taxonomy, expected)


def publish(target, result):
    files = result["files"]
    validation = result["validation"]
    longest = max(len(file["path"]) for file in files)
    result["checked"] = datetime.now(timezone.utc).isoformat(timespec="seconds")
    result["checks"] = [
        dict(name="Paketstruktur", status="OK",
             detail=f"{len(files)} ZIP-Einträge bytegenau zurückgelesen · {longest} / 128 Zeichen · {TYPE}"),
        dict(name="Berichtsressourcen", status="OK",
             detail="XHTML und CSS gegen das lokale Positivprofil geprüft. Einzige Schema-Referenz: "
                    + result["schema"]),
        dict(name="Arelle · offline · c11r", status=validation["status"],
             detail=f'{validation["models"]} Modell(e) · {validation["facts"]} von {result["facts"]} Facts geladen.'),
        dict(name="Fachliche Freigabe", status="Offen",
             detail="Sichtprüfung, inhaltliche Vollständigkeit und Vorgaben der Annahmestelle separat klären."),
    ]
    payload = json.dumps(result, indent=2)
    (target / "results.json").write_text(payload, "utf8")
    template = (ROOT / "templates" / "report-package.html").read_text("utf8")
    (target / "index.html").write_text(template.replace("{{data}}", payload.replace("<", "\\u003c")), "utf8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--date", choices=SCHEMAS, default="2023-12-22")
    parser.add_argument("--input", type=Path, help="Generated report-ixbrl.xhtml")
    parser.add_argument("--output", type=Path, help="Dedicated package directory")
    args = parser.parse_args()
    base = ROOT / "output" / args.date
    source = args.input or base / "report-ixbrl.xhtml"
    target = args.output or base / "report-package"
    try:
        name, report, uri, facts = prepare(source.read_bytes(), args.date, source.parent / "assets")
        archive, digest, files = write_package(target, name, report)
    except (ET.XMLSyntaxError, ValueError, OSError) as exc:
        parser.error(str(exc))
    try:
        validation = validate_offline(archive, args.date, facts)
    except (OSError, ValueError, ET.XMLSyntaxError) as exc:
        validation = dict(status="Fehler", models=0, facts=0, errors=[str(exc)], log=[])
    result = dict(archive=archive.name, sha256=digest, files=files, version=args.date,
                  schema=uri, facts=facts, validation=validation)
    publish(target, result)
    print(archive, digest, "Arelle:", validation["status"])
    return int(validation["status"] == "Fehler")


if __name__ == "__main__":
    raise SystemExit(main())
