"""Convert report data or the DTS/Concepts extension workbook without executing formulas."""

import argparse
from datetime import date, datetime
from decimal import Decimal
import json
from pathlib import Path
from zipfile import BadZipFile

from jsonschema import Draft202012Validator, FormatChecker, ValidationError
from openpyxl import load_workbook
from openpyxl.utils.exceptions import InvalidFileException

from extension_taxonomy import taxonomy_package


def rows(book, sheet):
    if sheet not in book:
        raise ValueError(f"Missing worksheet: {sheet}")
    for row in book[sheet].rows:
        for cell in row:
            if cell.data_type in ("f", "e"):
                raise ValueError(f"{sheet}!{cell.coordinate}: formulas and errors are not supported")
        if any(c.value is not None for c in row):
            yield tuple(c.value for c in row)


def table(book, sheet, required, optional=()):
    data = rows(book, sheet)
    headers = next(data, ())
    if (not set(required) <= set(headers) <= set(required).union(optional)
            or len(set(headers)) != len(headers)):
        raise ValueError(f"{sheet}: invalid columns {headers}; required: {required}")
    return [dict(zip(headers, row)) for row in data]


def text(value):
    if isinstance(value, datetime):
        if value.time() != datetime.min.time():
            raise ValueError("Expected a date without time")
        value = value.date()
    if isinstance(value, bool):
        return str(value).lower()
    if isinstance(value, float):
        return format(Decimal(str(value)), "f")
    return str(value) if value is not None else None


def report(book):
    metadata = table(book, "Report", ("scheme", "identifier", "name", "startDate", "endDate", "instant"))
    if len(metadata) != 1:
        raise ValueError("Report: expected exactly one data row")
    row = metadata[0]
    entity = {key: row[key] for key in ("scheme", "identifier", "name")}
    period = {key: text(row[key]) for key in ("startDate", "endDate")}
    period["instant"] = row["instant"]
    facts = table(book, "Facts", ("field", "value"), ("unitOverride", "decimalsOverride", "dimensions", "period"))
    for fact in facts:
        fact["value"] = text(fact["value"])
        for key in ("dimensions", "period"):
            raw = fact.pop(key, None)
            if raw is not None:
                if not isinstance(raw, str):
                    raise ValueError(f"Facts: {key} must be JSON")
                fact[key] = json.loads(raw)
    result = {"entity": entity, "period": period, "facts": facts}
    schema = Path(__file__).resolve().parents[1] / "schemas" / "report-input.schema.json"
    Draft202012Validator(json.loads(schema.read_text("utf-8")), format_checker=FormatChecker()).validate(result)
    for interval in [period, *(f["period"] for f in facts if f.get("period"))]:
        if date.fromisoformat(interval["startDate"]) > date.fromisoformat(interval["endDate"]):
            raise ValueError("Report: startDate is after endDate")
    return (json.dumps(result, indent=2, ensure_ascii=False) + "\n").encode()


def extension(book):
    dts = rows(book, "DTS")
    if next(dts, ()) != (
        "specification", "file type", "prefix (schema) / type (linkbase) / argument (other)",
        "file, href or role definition", "namespace URI",
    ):
        raise ValueError("Expected DTS template headers")
    concepts = rows(book, "Concepts")
    heading = next(concepts, ())
    if not heading or next(concepts, ()) != (
        "label", "prefix", "name", "type", "substitutionGroup", "periodType", "abstract",
        "depth", "calculation parent", "calculation weight",
    ):
        raise ValueError("Expected Concepts template headers")
    anchors = table(book, "Anchors", ("wider", "narrower")) if "Anchors" in book else []
    bounds = table(book, "Bounds", ("concept", "minimum", "maximum")) if "Bounds" in book else []
    return taxonomy_package(list(dts), heading[0], list(concepts), anchors, bounds)


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=["report", "extension"])
    parser.add_argument("workbook", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args(argv)
    try:
        suffix = ".json" if args.mode == "report" else ".zip"
        if args.output.suffix.lower() != suffix or args.output.resolve() == args.workbook.resolve():
            raise ValueError(f"Expected a separate {suffix} output")
        book = load_workbook(args.workbook, read_only=True)
        try:
            data = report(book) if args.mode == "report" else extension(book)
        finally:
            book.close()
        args.output.parent.mkdir(parents=True, exist_ok=True)
        args.output.write_bytes(data)
    except (ValueError, ValidationError, OSError, BadZipFile, InvalidFileException) as exc:
        parser.error(str(exc))


if __name__ == "__main__":
    main()
