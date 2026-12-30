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
            if section == "findings" and row["source"] == "Suite":
                continue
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
             args.inputs, args.esef, args.suite, args.compare_en, *args.package]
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
    messages = [f for f in result["findings"] if f["source"] != "Suite"]
    current = dict(run=run, profile=profile, timestamp=now.isoformat(),
                   errors=sum(f["level"] in ("ERROR", "CRITICAL", "FATAL") for f in messages),
                   warnings=sum(f["level"] in ("WARNING", "WARN") for f in messages),
                   conflicts=sum(r["status"] == "Konflikt" for r in result["duplicates"]),
                   differences=sum(r["status"] != "Identisch" for r in result["reconciliation"]),
                   count=len(result["facts"]))
    result["history"] = [current, *reversed(previous)]
    return directory / (run + ".json")


def compare(old, new):
    before = {r["id"]: r for r in old}
    after = {r["id"]: r for r in new}
    for key in sorted(before.keys() | after.keys()):
        a = before[key]["count"] if key in before else 0
        b = after[key]["count"] if key in after else 0
        state = ("Neu" if not a else "Nicht mehr beobachtet" if not b else
                 "Häufiger" if b > a else "Seltener" if b < a else "Unverändert")
        item = after.get(key) or before[key]
        yield dict(status=state, id=key, category=item["category"], finding=item["finding"], before=a, after=b)


def regressions(target, result):
    current, *previous = result["history"]
    current["scope"] = sorted(k for k in ("esef", "suite", "disclosures", "article8", "crossReport", "anchors", "languages")
                              if result[k] is not None)
    for run in previous:
        if run["profile"] == current["profile"] and run.get("scope") == current["scope"]:
            path = target / "evidence" / (run["run"] + ".json")
            baseline = json.loads(path.read_text("utf8"))
            current["baseline"] = run["run"]
            return list(compare(baseline["issues"], result["issues"]))
    return None
