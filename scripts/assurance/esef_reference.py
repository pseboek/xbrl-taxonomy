"""Run ESMA's 2025 conformance suite and two public filings separately from ESRS histories."""

import argparse
from collections import Counter
from concurrent.futures import ProcessPoolExecutor, as_completed
import json
import os
from pathlib import Path
from shutil import copyfileobj
from tempfile import TemporaryDirectory
from time import monotonic
from urllib.request import urlopen
from xml.etree import ElementTree
from zipfile import ZipFile

from audit import digest
from run import ROOT, empty_result, validate

TARGET = ROOT / "output" / "esef-2025"
SUITE = "https://www.esma.europa.eu/sites/default/files/2026-04/esef_conformance_suite_2025.zip"
PACKAGES = (
    "esef_taxonomy_2017.zip", "IFRST_2017-03-09.zip",
    "esef_taxonomy_2019.zip", "IFRST_2019-03-27.zip",
    "esef_taxonomy_2020.zip", "IFRST_2020-03-16.zip",
    "esef_taxonomy_2021.zip", "IFRST_2021-03-24.zip",
    "esef_taxonomy_2022_v1.1.zip", "IFRSAT-2022-03-24.zip",
    "esef_taxonomy_2024.zip", "IFRSAT-2024-03-27_29.08.24.zip",
    "esef_taxonomy-2025_12_31.zip", "IFRSAT-2025.zip",
)
FILINGS = {
    "213800FKA5MF17RJKT63": ("d1fa01f304b0098ebb624939926bf411f523e10b9bb0e6d12a58422971da7fc9", 895),
    "549300PPXHEU2JF0AM85": ("1c1bd32d8eff58dd78e3873d96abd3c4749792b5879be1ab4a945b0708d7132a", 1112),
}


def check_archive(path, expected):
    if expected and digest(path) != expected:
        raise ValueError(f"Unexpected SHA-256: {path}")
    with ZipFile(path) as archive:
        if not archive.namelist():
            raise ValueError(f"Empty ZIP: {path}")


def asset(name, url, download, expected=None):
    path = TARGET / name
    if not path.exists() and download:
        with TemporaryDirectory(dir=TARGET) as tmp:
            partial = Path(tmp) / name
            with urlopen(url, timeout=90) as response, partial.open("xb") as stream:
                copyfileobj(response, stream)
            check_archive(partial, expected)
            partial.replace(path)
    else:
        check_archive(path, expected)
    return path


def historical_cache(package):
    # ESEF 2019 imports the same LEI files under /CR/, absent from the published ZIP catalog.
    cache = TARGET / "cache"
    alias = cache / "http" / "www.xbrl.org" / "taxonomy" / "int" / "lei" / "CR" / "2018-11-01"
    alias.mkdir(parents=True, exist_ok=True)
    with ZipFile(package) as archive:
        for name in archive.namelist():
            if name.count("/") == 1 and name.endswith((".xml", ".xsd")):
                (alias / Path(name).name).write_bytes(archive.read(name))
    return cache


def suite_groups(suite, kind):
    root = "esef_conformance_suite_2025"
    with ZipFile(suite) as archive:
        index = ElementTree.fromstring(archive.read(f"{root}/index_{kind}.xml")).find("testcases")
        groups = [f"{root}/{index.attrib['root']}/{case.attrib['uri']}" for case in index.findall("testcase")]
    if not groups or len(set(groups)) != len(groups):
        raise ValueError(f"Missing or duplicate ESMA test groups: {kind}")
    return groups


def validate_group(suite, group, options, cache):
    result = empty_result("2025")
    validate(suite, "Suite", options, result, suite_index=group, cache=cache)
    return result


def validate_suite(pool, suite, kind, options, cache):
    groups = suite_groups(suite, kind)
    tasks = {pool.submit(validate_group, suite, group, options, cache): group for group in groups}
    completed = {}
    for task in as_completed(tasks):
        completed[tasks[task]] = task.result()
        print(f"{kind}: {len(completed)}/{len(groups)}", flush=True)
    result = empty_result("2025")
    result["suite"] = []
    result["logs"]["Suite"] = {"log": []}
    for group in groups:
        part = completed[group]
        result["suite"].extend(part["suite"])
        result["findings"].extend(part["findings"])
        result["logs"]["Suite"]["log"].extend(part["logs"]["Suite"]["log"])
    return result


def main():
    start = monotonic()
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--download", action="store_true", help="Fetch missing public archives")
    parser.add_argument("--workers", type=int, default=min(6, os.cpu_count() or 1),
                        help="Parallel Arelle processes for ESMA test groups (1-8)")
    args = parser.parse_args()
    if not 1 <= args.workers <= 8:
        parser.error("--workers must be between 1 and 8")
    TARGET.mkdir(parents=True, exist_ok=True)
    suite = asset("suite.zip", SUITE, args.download,
                  "6d4cb9fdb2565de886825627dd0fcd2c3acdb9c403265fe5369e95fd91a275e8")
    packages = [asset(name, f"https://arelle-public.s3.amazonaws.com/ci/taxonomy_packages/{name}",
                      args.download) for name in PACKAGES]
    lei_root = "https://www.xbrl.org/taxonomy/int/lei/"
    legacy = asset("lei-taxonomy-CR-2018-11-01.zip", lei_root + "lei-taxonomy-CR-2018-11-01.zip", args.download)
    packages.append(legacy)
    packages.append(asset("lei-taxonomy-REC-2020-07-02.zip", lei_root + "lei-taxonomy-REC-2020-07-02.zip", args.download))
    cache = historical_cache(legacy)
    summary = {}
    for kind, profile, expected in (("pure_xhtml", "esef-unconsolidated-2025", 24),
                                    ("inline_xbrl", "esef-2025", 191)):
        options = argparse.Namespace(profile=profile, package=packages if kind == "inline_xbrl" else [])
        with ProcessPoolExecutor(max_workers=args.workers) as pool:
            result = validate_suite(pool, suite, kind, options, cache)
        rows = result["suite"]
        counts = Counter(row["status"] for row in rows)
        io_errors = sum(row["code"] == "IOerror" for row in result["findings"])
        unique = len({(row["file"], row.get("case")) for row in rows})
        summary[kind] = dict(profile=profile, expected=expected, counts=counts, io_errors=io_errors,
                             passed=not io_errors and unique == len(rows) == expected == counts["pass"])
        (TARGET / f"{kind}.json").write_text(json.dumps(result, indent=2), "utf8")
        print(kind, counts, flush=True)
    for lei, (checksum, expected) in FILINGS.items():
        name = f"{lei}-2025-12-31.xbri"
        report = asset(name, f"https://filings.xbrl.org/{lei}/2025-12-31/ESEF/GB/0/{name}", args.download, checksum)
        result = empty_result("2025-12-31")
        dependencies = [p for p in packages if "2024" in p.name or p.name.startswith("lei-")]
        options = argparse.Namespace(profile="esef-2025", package=dependencies, extension=[])
        validate(report, "ESEF", options, result)
        status = result["esef"][0]["status"]
        count = len(result["facts"])
        summary[lei] = dict(status=status, facts=count, expected=expected,
                            levels=Counter(r["level"] for r in result["findings"]),
                            passed=status == "Lauf abgeschlossen" and count == expected)
        (TARGET / f"{lei}.json").write_text(json.dumps(result, indent=2), "utf8")
        print(lei, summary[lei], flush=True)
    (TARGET / "summary.json").write_text(json.dumps(summary, indent=2), "utf8")
    print(f"{args.workers} workers, {monotonic() - start:.1f} s")
    if not all(row["passed"] for row in summary.values()):
        parser.exit(1, "ESEF reference checks require review. See summary.json.\n")


if __name__ == "__main__":
    main()
