"""Local Arelle analysis. Run with python -B scripts/assurance/run.py."""

import argparse
import json
from pathlib import Path

from arelle.api.Session import Session
from arelle.RuntimeOptions import RuntimeOptions
from model import extract

ROOT = Path(__file__).resolve().parents[2]
DATES = ("2023-12-22", "2026-08-30")


def findings(log, source):
    rows = []
    for entry in log["log"]:
        severity = entry["level"].upper()
        refs = entry.get("refs", [])
        rows.append(dict(source=source, level=severity, code=entry["code"],
                         message=entry["message"]["text"], refs=refs))
    return rows


def validate(path, source, args, result):
    if not path.is_file():
        raise FileNotFoundError(path)
    options = RuntimeOptions(entrypointFile=str(path.resolve()), validate=True,
                             disablePersistentConfig=True, internetConnectivity="offline",
                             keepOpen=True, logFile="logToBuffer", calcs="c11r",
                             packages=[str(p.resolve()) for p in args.package])
    with Session() as session:
        success = session.run(options)
        log = json.loads(session.get_logs("json"))
        models = session.get_models()
        result["logs"][source] = log
        result["findings"].extend(findings(log, source))
        if not success or not models or models[0].modelDocument is None or not log["log"]:
            raise RuntimeError(f"{source}: Arelle-Lauf unvollständig: {log['log'][:3]}")
        for model in models:
            extract(model, source, result)


def analyze(args, date):
    base = args.output / date
    target = base / "assurance"
    target.mkdir(parents=True, exist_ok=True)
    result = dict(date=date, logs={}, findings=[], facts=[], models=[], documents=[])
    for source, name in [("XBRL", "report-instance.xml"), ("iXBRL", "report-ixbrl.xhtml")]:
        validate(base / name, source, args, result)
    (target / "results.json").write_text(json.dumps(result, ensure_ascii=False, indent=2), "utf8")
    print(date, target, len(result["findings"]), "Meldungen")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "output")
    parser.add_argument("--date", choices=DATES)
    parser.add_argument("--package", action="append", type=Path, default=[])
    args = parser.parse_args()
    for date in [args.date] if args.date else DATES:
        analyze(args, date)


if __name__ == "__main__":
    main()
