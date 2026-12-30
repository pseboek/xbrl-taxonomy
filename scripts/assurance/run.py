"""Local Arelle analysis. Run with python -B scripts/assurance/run.py."""

import argparse
from contextlib import ExitStack
from io import BytesIO
import json
from zipfile import ZipFile, is_zipfile
from pathlib import Path

from arelle.api.Session import Session
from arelle.RuntimeOptions import RuntimeOptions
from jsonschema import Draft202012Validator, FormatChecker, ValidationError
from model import extract, reconcile
from business import article8, business_rules, cross_report, disclosures, materiality
from audit import evidence, history, issues, regressions
from views import language_comparison, waterfall

ROOT = Path(__file__).resolve().parents[2]
DATES = ("2023-12-22", "2026-08-30")
PANELS = {
    "management": ("Managementbericht", "Technischer Prüfstand, keine Freigabe. Einträge sind Datensätze, keine bestandenen Tests. Testfälle zählen nach Soll/Ist, nicht als Berichtsfehler."),
    "levels": ("Validierungsstufen", "Arelle-Meldungen nach Quelle und Regelgruppe. Keine Prozentwerte ohne Prüfumfang."),
    "regression": ("Regression", "Befund-IDs im Vergleich zum letzten Lauf desselben Profils und Modulumfangs. Änderungen an Meldungen können neue IDs erzeugen."),
    "issues": ("Issue Workbench", "Lokale Bearbeitungsnotizen pro Befund. Vor dem Schließen JSON exportieren. Kein automatischer Prüfnachweis."),
    "evidence": ("Prüfnachweise", "SHA-256 lokaler Eingaben und verfügbarer DTS-Dateien. Remote-URIs ohne Dateipfad sind nicht gehasht."),
    "history": ("Verlauf", "UTC-Läufe derselben ESRS-Version, neueste zuerst. Count = Fact-Vorkommen aller Quellen."),
    "crossReport": ("IFRS ↔ ESRS", "Nur konfigurierte Vergleichspaare mit gleicher Entity, Periode, Einheit und Dimensionen. Differenz = ESRS minus IFRS."),
    "article8": ("EU-Taxonomie Art. 8", "Importierte Beträge: konform / nur fähig / sonstige. Prüfung der Aufteilung, keine rechtliche Klassifizierung."),
    "materiality": ("Doppelte Wesentlichkeit", "Importierte Bewertungen 0–5, keine automatische Festlegung. Punkt anklicken, um nach Standard zu filtern."),
    "disclosures": ("Disclosure-Matrix", "Nur Angaben des importierten Prüfplans. Vorhandene Werte belegen keine vollständige Erfüllung."),
    "business": ("CSRD-Plausibilität", "Interne Beispielregeln an XBRL-Facts. Keine verbindlichen gesetzlichen Regeln."),
    "suite": ("ESEF Conformance", "Ergebnisse einer separat ausgeführten lokalen Testsuite. Kein Nachweis für ein einzelnes Filing."),
    "statements": ("Finanzaufstellungen", "ESEF-Facts in Presentation-Reihenfolge nach Rolle, Periode und Gliederungspfad. Kein Layout-Nachbau."),
    "tagging": ("Inline Tagging", "Inline-Rohtext vor Transformation vs. extrahierter Wert. Hidden bezeichnet ix:hidden, nicht CSS-Sichtbarkeit."),
    "anchors": ("ESEF Anchoring", "Direkte wider-narrower-Beziehungen der angegebenen Extension-Namespaces. Fehlende Anchors sind Prüfhinweise."),
    "esef": ("ESEF-Paket", "Lokales Filing und explizites ESMA-Profil. Laufstatus ist keine Freigabe. Details unter Meldungen → ESEF."),
    "contexts": ("Kontexte", "Entity, Zeitintervalle, Dimensionen und Anzahl der Facts pro Kontext."),
    "units": ("Einheiten", "Einheiten einschließlich Zähler und Nenner und ihre Verwendung im Bericht."),
    "calculations": ("Berechnungen", "Gewichtete Rundungsintervalle je Rolle bei identischem Kontext und Einheit. Ergänzung zur Arelle-Prüfung c11r."),
    "dimensions": ("Dimensionsprüfung", "XDT-Prüfung der konkreten Fact-Kontext-Kombination durch Arelle. Weitere Kontextfehler stehen in Meldungen."),
    "duplicates": ("Duplikate", "Arelle-Duplikatgruppen einschließlich Rundungskonsistenz. Keine automatische Löschung."),
    "reconciliation": ("XBRL ↔ iXBRL", "Abgleich nach QName, Entity, Periode, Dimensionen, Einheit und Sprache. Mehrfachauszeichnung separat prüfen."),
    "findings": ("Meldungen", "Regelcode, Schweregrad und Originalfundstellen."),
    "models": ("Modelle", "Tatsächlich von Arelle geladene Daten."),
    "facts": ("Fact Explorer", "Normalisierte Werte. Zeitintervalle verwenden das exklusive Ende gemäß XBRL."),
    "documents": ("DTS Explorer", "Geladene Dokumente und ihre direkten Referenzen."),
    "typed": ("Typed Dimension Explorer", "Nur typisierte Achsen. Werte und Domain-Elemente nach Kontext, keine expliziten Member."),
    "transformations": ("Transformation Inspector", "Inline-Text → Format, Vorzeichen und Skalierung → von Arelle gelesener Wert. Direkt = ohne Attribute."),
    "timeline": ("Context Timeline", "Kontexte auf einer gemeinsamen Zeitachse. Punkte markieren Stichtage; Enden sind exklusiv."),
    "anchorGraph": ("Extension & Anchoring Graph", "Direkte ESEF-Beziehungen von weiter nach enger. Benötigt --esef mit --extension und --profile."),
    "waterfall": ("Calculation Waterfall", "Gewichtete Beiträge und gemeldete Summe. Fehlende oder mehrdeutige Komponenten sind nicht als null angesetzt."),
    "overlay": ("Tagging Overlay", "Markierungen in Quellreihenfolge mit Zeile und Textumfeld. Kein CSS-Layout; Hidden bezeichnet ix:hidden."),
    "languages": ("Sprachvergleich DE ↔ EN", "iXBRL (DE) und --compare-en nach Konzept, Entity, Periode, Dimensionen und Einheit. Unterschiede sind keine Übersetzungsbewertung."),
}
SHARED_ROWS = {"transformations": "tagging", "timeline": "contexts", "anchorGraph": "anchors", "overlay": "tagging"}
INPUT_HINTS = {
    "regression": "Noch kein früherer Lauf mit demselben Profil und Prüfumfang. Assurance erneut ausführen.",
    "statements": "Finanzaufstellungen stammen aus einem separaten ESEF-Filing, nicht aus den ESRS-Fakten. --esef und --profile angeben.",
    "esef": "Lokales ESEF-Filing mit --esef und zugehörigem --profile angeben.",
    "anchors": "ESEF-Filing mit --esef, --profile und dem Emittenten-Namespace über --extension angeben.",
    "suite": "Eine lokale Testsuite mit --suite und --profile angeben.",
    "crossReport": "ESEF-Filing (--esef, --profile) und Vergleichspaare (pairs im Prüfplan --inputs) erforderlich.",
    "article8": "KPI-Beträge und Tätigkeiten im Abschnitt article8 des Prüfplans (--inputs) angeben.",
    "materiality": "Bewertungen im Abschnitt topics des Prüfplans (--inputs) angeben.",
    "disclosures": "Angaben im Abschnitt disclosures des Prüfplans (--inputs) angeben.",
    "languages": "Englische Berichtsfassung über --compare-en angeben.",
}


def summarize(result):
    counts = {}
    for row in result["findings"]:
        code = row["code"].split(":")[0]
        key = row["source"], code, row["level"]
        counts[key] = counts.get(key, 0) + 1
    result["levels"] = [dict(source=s, category=c, level=l, count=n) for (s, c, l), n in counts.items()]


def write_center(path, label, panels):
    template = (ROOT / "templates" / "assurance" / "center.html").read_text("utf8")
    data = json.dumps(panels, separators=(",", ":")).replace("<", "\\u003c")
    path.write_text(template.replace("{{date}}", label).replace("{{data}}", data), "utf8")


def reference_links(target):
    folder = target.parent.parent / "esef-2025"
    links = {}
    for stem, title, keys in (
        ("213800FKA5MF17RJKT63", "British American Tobacco", ("statements", "esef")),
        ("549300PPXHEU2JF0AM85", "Lloyds Banking Group", ("statements", "esef")),
        ("inline_xbrl", "ESMA · Inline XBRL", ("suite",)),
        ("pure_xhtml", "ESMA · XHTML", ("suite",)),
    ):
        source = folder / f"{stem}.json"
        if not source.is_file():
            continue
        reference = json.loads(source.read_text("utf8"))
        panels = []
        for key in keys:
            rows = reference.get(key)
            if not rows:
                continue
            name, description = PANELS[key]
            panels.append(dict(id=key, title=name, description=description, rows=rows))
            links.setdefault(key, []).append(dict(title=f"ESEF-Referenz 2025 · {title} ({len(rows)})",
                                                  href=f"../../esef-2025/{stem}.html#{key}"))
        if panels:
            write_center(folder / f"{stem}.html", f"ESEF-REFERENZ 2025 · {title} · kein ESRS-Prüfergebnis", panels)
    if (target / "synthetic" / "index.html").is_file():
        for key in ("article8", "disclosures", "materiality"):
            links[key] = [dict(title="Synthetisches Beispiel öffnen", href=f"synthetic/index.html#{key}")]
    return links


def render(target, result):
    links = {} if result["synthetic"] else reference_links(target)
    panels = [dict(id=k, title=t, description=desc,
                   hint=INPUT_HINTS.get(SHARED_ROWS.get(k, k), "Keine passende Auswertung verfügbar."),
                   links=links.get(k, []),
                   **({"reference": SHARED_ROWS[k]} if k in SHARED_ROWS else {"rows": result[k]}))
              for k, (t, desc) in PANELS.items()]
    panels[0]["metrics"] = result["history"][0]
    label = result["date"] + (" · SYNTHETISCHER TEST" if result["synthetic"] else "")
    write_center(target / "index.html", "ESRS · " + label, panels)


def findings(log, source):
    rows = []
    for entry in log["log"]:
        severity = entry["level"].upper()
        refs = entry.get("refs", [])
        rows.append(dict(source=source, level=severity, code=entry["code"],
                         message=entry["message"]["text"], refs=refs))
    return rows


def validate(path, source, args, result, *, suite_index=None, cache=None):
    if not path.is_file():
        raise FileNotFoundError(path)
    options = RuntimeOptions(entrypointFile=str(path.resolve()), validate=True,
                             disablePersistentConfig=True, internetConnectivity="offline",
                             keepOpen=True, logFile="logToBuffer", calcs="c11r",
                             packages=[str(p.resolve()) for p in args.package])
    if source in ("ESEF", "Suite"):
        options.plugins = "validate/ESEF"
        options.disclosureSystemName = args.profile
    if suite_index:
        with ZipFile(path) as archive:
            archive.getinfo(suite_index)
        options.entrypointFile = f"{path.resolve()}/{suite_index}"
        options.baseTaxonomyValidationMode = "none"
        options.testcaseResultOptions = "match-any"
        options.testcaseResultsCaptureWarnings = True
    if cache:
        options.cacheDirectory = str(cache)
    with ExitStack() as stack:
        stream = None
        if source == "Suite" and not suite_index and is_zipfile(path):
            # Keep small standalone suites in memory; nested ESMA packages need their file paths.
            stream = stack.enter_context(BytesIO(path.read_bytes()))
            with ZipFile(stream) as archive:
                archive.getinfo("index.xml")
            stream.seek(0)
            options.entrypointFile = "index.xml"
        session = stack.enter_context(Session())
        success = session.run(options, sourceZipStream=stream)
        log = json.loads(session.get_logs("json"))
        models = session.get_models()
        if stream is not None:
            for model in models:
                if not model.closeFileSource:
                    stack.callback(model.fileSource.close)
                stack.callback(model.close)
        result["logs"][source] = log
        result["findings"].extend(findings(log, source))
        if source in ("ESEF", "Suite"):
            active = bool(models) and all(m.modelManager.validateDisclosureSystem and
                                          args.profile in (m.modelManager.disclosureSystem.names or []) for m in models)
            if source == "Suite":
                results = []
                for model in models:
                    for doc in model.urlDocs.values():
                        for case in getattr(doc, "testcaseVariations", ()):
                            results.append(dict(status=case.status or "Nicht geprüft", file=doc.uri,
                                                case=case.id or case.name, expected=str(case.expected),
                                                actual=[str(code) for code in case.actual]))
                if not success or not active or not results:
                    results.insert(0, dict(status="ERROR · keine vollständige Suite", file=path.name,
                                           profile=args.profile, active=active))
                result["suite"] = results
                return
            members = []
            if is_zipfile(path):
                with ZipFile(path) as package:
                    members = package.namelist()
            errors = any(e["level"].lower() in ("error", "fatal", "critical") for e in log["log"])
            status = ("ERROR · Lauf unvollständig" if not active or not success else
                      "ERROR · Meldungen prüfen" if errors else "Lauf abgeschlossen")
            result["esef"] = [dict(status=status, profile=args.profile, report=path.name, files=members,
                                   count=len(log["log"]), activated=active)]
            if not active or not success:
                return
        if not success or not models or models[0].modelDocument is None or not log["log"]:
            raise RuntimeError(f"{source}: Arelle-Lauf unvollständig: {log['log'][:3]}")
        for model in models:
            extract(model, source, result, args.extension)


def management(result):
    for key, (title, _) in PANELS.items():
        if key in ("management", "history", "issues", "levels"):
            continue
        rows = result[SHARED_ROWS.get(key, key)]
        count = sum(r["count"] for r in result["issues"] if r["category"] == key)
        if rows is None:
            status = "Nicht geprüft"
        elif count:
            status = "Prüfen"
        elif not rows:
            status = "Keine Einträge"
        else:
            status = "Ausgewertet"
        yield dict(status=status, analysis=title, count=len(rows) if rows is not None else None,
                   findings=count if rows is not None else None, detail=key)


def empty_result(date):
    return dict(date=date, logs={}, findings=[], facts=[], models=[], documents=[], duplicates=[], esef=None,
                typed=[], languages=None,
                dimensions=[], calculations=[], contexts=[], units=[], anchors=None, tagging=[], statements=None, suite=None)


def load_config(path: Path, schema_name: str) -> dict:
    schema = ROOT / "schemas" / f"assurance-{schema_name}.schema.json"
    validator = Draft202012Validator(json.loads(schema.read_text("utf8")), format_checker=FormatChecker())
    try:
        document = json.loads(path.read_text("utf-8-sig"))
        validator.validate(document)
    except json.JSONDecodeError as error:
        raise ValueError(f"{path}: {error}") from error
    except ValidationError as error:
        raise ValueError(f"{path}: {error.json_path}: {error.message}") from error
    return document


def analyze(args, date):
    base = args.output / date
    target = base / "assurance"
    inputs = load_config(args.inputs, "plan") if args.inputs else {}
    config = load_config(args.rules, "rules")
    if args.inputs and inputs["date"] != date:
        raise ValueError("Prüfplan und ESRS-Datum stimmen nicht überein")
    if inputs.get("synthetic"):
        target = target / "synthetic"
    target.mkdir(parents=True, exist_ok=True)
    result = empty_result(date)
    for source, name in [("XBRL", "report-instance.xml"), ("iXBRL", "report-ixbrl.xhtml")]:
        validate(base / name, source, args, result)
    if args.esef:
        validate(args.esef, "ESEF", args, result)
    if args.suite:
        validate(args.suite, "Suite", args, result)
    if args.compare_en:
        validate(args.compare_en, "EN", args, result)
        result["languages"] = list(language_comparison(result["facts"]))
    result["waterfall"] = list(waterfall(result["calculations"]))
    result["reconciliation"] = reconcile(result["facts"])
    result["business"] = list(business_rules(config, result["facts"], date))
    result["synthetic"] = inputs.get("synthetic", False)
    result["article8"] = list(article8(inputs["article8"])) if inputs.get("article8") else None
    result["crossReport"] = (list(cross_report(inputs["pairs"], result["facts"], date))
                             if inputs.get("pairs") and result["statements"] is not None else None)
    result["disclosures"] = list(disclosures(inputs["disclosures"], result["facts"], date)) if inputs.get("disclosures") else None
    result["materiality"] = (list(materiality(inputs["topics"], result["disclosures"] or []))
                             if inputs.get("topics") else None)
    summarize(result)
    result["issues"] = issues(result)
    archive = history(target, result, args.profile or "XBRL")
    result["regression"] = regressions(target, result)
    result["evidence"] = list(evidence(args, result, base))
    result["rules"] = config
    result["management"] = list(management(result))
    render(target, result)
    results = json.dumps(result, ensure_ascii=False, indent=2)
    (target / "results.json").write_text(results, "utf8")
    snapshots = target / "evidence"
    snapshots.mkdir(exist_ok=True)
    with (snapshots / archive.name).open("x", encoding="utf8") as stream:
        stream.write(results)
    archive.write_text(json.dumps(result["history"][0]), "utf8")
    print(date, target, len(result["findings"]), "Meldungen")
    return result["regression"]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "output")
    parser.add_argument("--rules", type=Path, default=Path(__file__).with_name("rules.json"))
    parser.add_argument("--inputs", type=Path, help="Unternehmensspezifischer Prüfplan (JSON)")
    parser.add_argument("--date", choices=DATES)
    parser.add_argument("--package", action="append", type=Path, default=[])
    parser.add_argument("--fail-on-new", action="store_true", help="Exit 2 bei fehlender Baseline oder neuen/häufigeren Befunden")
    parser.add_argument("--esef", type=Path, help="Zusätzliches lokales ESEF-Paket")
    parser.add_argument("--compare-en", type=Path, help="Lokale englische XBRL/iXBRL-Fassung zum Vergleich mit iXBRL (DE)")
    parser.add_argument("--suite", type=Path, help="Lokale ESEF-Testsuite: Index-XML oder einfache ZIP mit index.xml")
    parser.add_argument("--extension", action="append", default=[], help="Extension-Namespace des Emittenten")
    parser.add_argument("--profile", help="Arelle Disclosure System, z. B. esef-2024")
    args = parser.parse_args()
    if args.compare_en and not args.date:
        parser.error("--compare-en benötigt --date")
    if args.inputs and not args.date:
        parser.error("--inputs benötigt --date")
    if args.extension and not args.esef:
        parser.error("--extension benötigt --esef")
    if args.profile and not (args.esef or args.suite):
        parser.error("--profile benötigt --esef oder --suite")
    if (args.esef or args.suite) and (not args.date or not args.profile or not args.profile.startswith("esef")):
        parser.error("--esef/--suite benötigt --date und ein explizites --profile esef…")
    failed = []
    for date in [args.date] if args.date else DATES:
        changes = analyze(args, date)
        if args.fail_on_new and (changes is None or any(r["status"] in ("Neu", "Häufiger") for r in changes)):
            failed.append(date)
    if failed:
        parser.exit(2, "Keine Baseline oder neue/häufigere Befunde: " + ", ".join(failed) + "\n")


if __name__ == "__main__":
    main()
