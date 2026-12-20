"""Persist comparable local run summaries separately from synthetic checks."""

from datetime import datetime, timezone
from hashlib import file_digest, sha256
from importlib.metadata import version
from pathlib import Path
import subprocess
import json


def digest(path):
    with path.open("rb") as stream:
        return file_digest(stream, "sha256").hexdigest()


def issues(result):
    groups = {}
    for section, accepted in {
        "findings": {"INFO", "DEBUG"},
        "reconciliation": {"Identisch"},
        "duplicates": {"Konsistent", "Identisch"},
        "dimensions": {"Zulässig"},
        "calculations": {"Intervalle überlappen", "Keine Summe berichtet"},
        "business": {"OK"},
        "article8": {"Rechnerisch konsistent"},
        "crossReport": {"Innerhalb Toleranz"},
        "disclosures": {"Wert vorhanden", "nicht wesentlich", "nicht anwendbar", "freiwillig", "Übergang"},
        "suite": {"pass"},
        "esef": {"Lauf abgeschlossen"},
        "anchors": {"Verknüpft"},
    }.items():
        for row in result.get(section) or []:
            state = row.get("status", row.get("level"))
            if state in accepted:
                continue
            key = json.dumps([result["date"], section, row], sort_keys=True)
            code = sha256(key.encode()).hexdigest()[:20]
            if code not in groups:
                groups[code] = dict(id=code, status="Offen", category=section, finding=state,
                                    source=row.get("source"), details=row, count=0)
            groups[code]["count"] += 1
    return list(groups.values())


def evidence(args, result, base):
    git = subprocess.run(["git", "rev-parse", "HEAD"], cwd=Path(__file__).parent,
                         capture_output=True, text=True, check=False)
    run = result["history"][0]
    run["arelle"] = version("arelle-release")
    run["commit"] = git.stdout.strip() if git.returncode == 0 else "Git-Stand nicht verfügbar"
    yield dict(type="Lauf", run=run["run"], commit=run["commit"], arelle=run["arelle"],
               profile=run["profile"], calculation="c11r", connectivity="offline",
               plugin="validate/ESEF (gebündelt)" if args.esef or args.suite else "–")
    paths = [base / "report-instance.xml", base / "report-ixbrl.xhtml", args.rules,
             args.inputs, args.esef, args.suite, *args.package]
    for path in paths:
        if path is not None:
            yield dict(type="Eingabe", file=str(path.resolve()), sha256=digest(path))
    for uri in sorted({doc["uri"] for doc in result["documents"]}):
        path = Path(uri)
        if path.is_file():
            yield dict(type="DTS", file=uri, sha256=digest(path))
        else:
            yield dict(type="DTS · kein lokaler Dateipfad", file=uri, sha256=None)


def history(target, result, profile):
    now = datetime.now(timezone.utc)
    run = now.strftime("%Y%m%dT%H%M%S%fZ")
    directory = target / "history"
    directory.mkdir(exist_ok=True)
    previous = [json.loads(p.read_text("utf8")) for p in sorted(directory.glob("*.json"))]
    current = dict(run=run, profile=profile, timestamp=now.isoformat(),
                   errors=sum(f["level"] in ("ERROR", "CRITICAL", "FATAL") for f in result["findings"]),
                   warnings=sum(f["level"] in ("WARNING", "WARN") for f in result["findings"]),
                   conflicts=sum(r["status"] == "Konflikt" for r in result["duplicates"]),
                   differences=sum(r["status"] != "Identisch" for r in result["reconciliation"]),
                   count=len(result["facts"]))
    result["history"] = [current, *reversed(previous)]
    return directory / (run + ".json")
