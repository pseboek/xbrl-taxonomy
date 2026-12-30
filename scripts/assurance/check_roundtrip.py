"""Check freshly generated sample reports without writing assurance history."""

from argparse import ArgumentParser, Namespace
from pathlib import Path

from model import reconcile
from run import ROOT, empty_result, validate


def check_reports(output: Path, date: str, expected: tuple[int, int]) -> None:
    result = empty_result(date)
    args = Namespace(package=[], extension=[])
    for source, name in (("XBRL", "report-instance.xml"), ("iXBRL", "report-ixbrl.xhtml")):
        validate(output / date / name, source, args, result)
    errors = [row["code"] for row in result["findings"] if row["level"] in ("ERROR", "FATAL", "CRITICAL")]
    if errors:
        raise ValueError(f"{date}: Arelle errors: {errors}")

    groups = reconcile(result["facts"])
    counts = tuple(sum(len(group[source]) for group in groups) for source in ("XBRL", "iXBRL"))
    for group in groups:
        # The layout may repeat facts from the full table once in the summary.
        if group["status"] == "Identisch":
            continue
        if group["status"] == "Abweichung Anzahl" and len(group["iXBRL"]) == 2 * len(group["XBRL"]):
            continue
        raise ValueError(f"{date}: {group['concept']}: {group['status']}")
    if counts != expected:
        raise ValueError(f"{date}: expected XBRL/iXBRL counts {expected}, got {counts}")
    print(f"{date}: {len(groups)} matching aspect groups, XBRL/iXBRL counts {counts}")


if __name__ == "__main__":
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "output")
    options = parser.parse_args()
    check_reports(options.output, "2023-12-22", (40, 78))
    check_reports(options.output, "2026-08-30", (13, 26))
