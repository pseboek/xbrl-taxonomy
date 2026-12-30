"""Offline xBRL-JSON and xBRL-CSV export with semantic readback."""

import argparse
import json
from pathlib import Path
from tempfile import TemporaryDirectory
from urllib.parse import urlsplit

from arelle.api.Session import Session
from arelle.plugin.saveLoadableOIM import saveLoadableOIM
from arelle.RuntimeOptions import RuntimeOptions

from model import fact_row, reconcile


def read_facts(path: Path, export_dir: Path | None = None):
    options = RuntimeOptions(entrypointFile=str(path), validate=True, validateXmlOim=bool(export_dir),
                             disablePersistentConfig=True, internetConnectivity="offline",
                             keepOpen=True, logFile="logToBuffer")
    with Session() as session:
        success = session.run(options)
        models = session.get_models()
        errors = [entry for entry in json.loads(session.get_logs("json"))["log"]
                  if entry["level"].upper() in ("ERROR", "CRITICAL", "FATAL")]
        if not success or errors or len(models) != 1 or not models[0].facts:
            raise ValueError(f"{path}: Arelle validation failed: {errors[:3]}")
        model = models[0]
        if export_dir:
            for suffix in ("json", "csv"):
                saveLoadableOIM(model, str(export_dir / f"report-oim.{suffix}"))
        return [fact_row(fact, "XBRL" if export_dir else "iXBRL", number)
                for number, fact in enumerate(model.facts, 1)]


def explorer(facts: dict) -> str:
    data = json.dumps(facts, ensure_ascii=False).replace("<", "\\u003c")
    return """<!doctype html><html lang="de"><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>OIM Data Explorer</title><style>
body{font:16px system-ui;color:#163653;background:#f2f7fb;margin:3%}
section{overflow:auto}table{border-collapse:collapse;background:white;width:100%}
th,td{padding:.65rem;border-bottom:1px solid #cadbe6;text-align:left;overflow-wrap:anywhere;min-width:9rem}
th{background:#163653;color:white}input,select{padding:.5rem;max-width:100%}
</style><h1>OIM Data Explorer</h1>
<label>Suche <input type="search" id="query"></label>
<label>Einheit <select id="unit"><option value="">Alle</option></select></label>
<output aria-live="polite"></output><section tabindex="0" aria-label="Fakten">
<table><thead><tr><th>ID<th>Konzept<th>Wert<th>Dezimalstellen<th>Einheit<th>Zeitraum<th>Weitere Aspekte
</thead><tbody></tbody></table></section><script>
const facts = """ + data + """;
const rows=Object.entries(facts).map(([id,f])=>{
  const {concept,unit,period,...rest}=f.dimensions;
  return [id,concept,f.value??'NIL',f.decimals??'',unit??'',period??'',JSON.stringify(rest)];
});
const search=document.querySelector('#query'), units=document.querySelector('#unit');
for(const u of new Set(rows.map(r=>r[4]).filter(Boolean))) units.add(new Option(u,u));
function render(){
  const body=document.querySelector('tbody');body.replaceChildren();
  for(const row of rows){
    if(units.value && units.value!==row[4]) continue;
    if(!row.join(' ').toLowerCase().includes(search.value.toLowerCase())) continue;
    const tr=body.insertRow();
    for(const value of row) tr.insertCell().textContent=value;
  }
  document.querySelector('output').textContent=`${body.rows.length} / ${rows.length} Fakten`;
}
search.oninput=units.onchange=render;render();
</script></html>"""


def export(instance: Path) -> None:
    instance = instance.resolve(strict=True)
    if instance.suffix.lower() != ".xml":
        raise ValueError("Expected XBRL XML instance")
    with TemporaryDirectory(dir=instance.parent) as tmp:
        stage = Path(tmp)
        original = read_facts(instance, stage)
        for file in ("report-oim.json", "report-oim-metadata.json"):
            path = stage / file
            document = json.loads(path.read_text(encoding="utf-8-sig"))
            refs = document["documentInfo"]["taxonomy"]
            # Arelle exports schema references relative to the source instance.
            document["documentInfo"]["taxonomy"] = [
                ref if urlsplit(ref).scheme or ref.startswith("/") else "../" + ref for ref in refs
            ]
            path.write_text(json.dumps(document, ensure_ascii=False, indent=2), encoding="utf-8")
            differences = [group["concept"] for group in reconcile(original + read_facts(path))
                           if group["status"] != "Identisch"]
            if differences:
                raise ValueError(f"{file}: semantic differences: {differences}")
            if file == "report-oim.json":
                (stage / "report-oim.html").write_text(explorer(document["facts"]), encoding="utf-8")
        destination = instance.parent / "oim"
        destination.mkdir(exist_ok=True)
        for artifact in stage.iterdir():
            artifact.replace(destination / artifact.name)
        print(f"{instance}: {len(original)} facts verified in JSON and CSV")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("instances", type=Path, nargs="+")
    for instance in parser.parse_args().instances:
        export(instance)
