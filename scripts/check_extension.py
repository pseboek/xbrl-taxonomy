"""Exercise generated Formula assertions with the Strict job's offline Draft package."""

from pathlib import Path

from arelle.api.Session import Session
from arelle.RuntimeOptions import RuntimeOptions
from openpyxl import load_workbook

from excel_import import extension


ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "output" / "2026-08-30" / "report-package" / "cache" / "taxonomy-2026-08-30.zip"


def check(folder):
    book = load_workbook(ROOT / "md-files" / "xbrl" / "meine_extension_vorlage.xlsx")
    sheet = book.create_sheet("Bounds")
    sheet.append(["concept", "minimum", "maximum"])
    sheet.append(["mycomp:VerpackungGesamt", 0, 100])
    sheet.append(["mycomp:VerpackungNeu", 0, 50])
    package = folder / "extension.zip"
    package.write_bytes(extension(book))
    report = folder / "bounds.xml"
    report.write_text("""<xbrl xmlns="http://www.xbrl.org/2003/instance"
        xmlns:link="http://www.xbrl.org/2003/linkbase" xmlns:xlink="http://www.w3.org/1999/xlink"
        xmlns:mycomp="http://www.beispiel-ag.de/xbrl/2026-12-31" xmlns:utr="http://www.xbrl.org/2009/utr">
      <link:schemaRef xlink:type="simple" xlink:href="http://www.beispiel-ag.de/xbrl/2026-12-31/beispiel-2026-12-31.xsd"/>
      <context id="c"><entity><identifier scheme="https://example.org">example</identifier></entity>
        <period><startDate>2025-01-01</startDate><endDate>2025-12-31</endDate></period></context>
      <unit id="kg"><measure>utr:kg</measure></unit>
      <mycomp:VerpackungGesamt contextRef="c" unitRef="kg" decimals="0">100</mycomp:VerpackungGesamt>
      <mycomp:VerpackungNeu contextRef="c" unitRef="kg" decimals="0">51</mycomp:VerpackungNeu>
    </xbrl>""", encoding="utf8")
    options = RuntimeOptions(entrypointFile=str(report), validate=True, internetConnectivity="offline",
                             disablePersistentConfig=True, keepOpen=True, logFile="logToBuffer",
                             packages=[str(BASE), str(package)])
    with Session() as session:
        if not session.run(options):
            raise RuntimeError(session.get_logs("json"))
        model, = session.get_models()
        # Arelle records assertion counters in model.errors even when all assertions pass.
        errors = [code for code in model.errors if not isinstance(code, dict)]
        counts = {a.id: (a.countSatisfied, a.countNotSatisfied) for a in model.modelVariableSets}
        if errors or counts != {"bounds_VerpackungGesamt": (1, 0), "bounds_VerpackungNeu": (0, 1)}:
            raise ValueError(f"Unexpected assertion results: {counts}, errors: {errors}")
        print(counts)


if __name__ == "__main__":
    target = ROOT / "target" / "extension-check"
    target.mkdir(parents=True, exist_ok=True)
    check(target)
