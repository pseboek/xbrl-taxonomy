"""Persist comparable local run summaries separately from synthetic checks."""

from datetime import datetime, timezone
import json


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
