"""Compare deterministic first viewports of the generated sample pages in offline Chromium."""

import argparse
from collections.abc import Iterator
from io import BytesIO
from pathlib import Path

from PIL import Image, ImageChops
from playwright.sync_api import sync_playwright

from browser_smoke import JAVA_VIEWS, VIEWS


ROOT = Path(__file__).resolve().parents[1]
BASELINES = ROOT / "scripts" / "visual-baselines"
FAILURES = ROOT / "target" / "visual-diffs"
MAX_CHANNEL_DELTA = 32
MAX_CHANGED_RATIO = 0.003


def cases(output: Path) -> Iterator[tuple[str, Path, str]]:
    comparison = output / "comparison"
    yield "portal", comparison / "index.html", "a.card"
    for name in ("migration-sankey", "sunburst", "treemap", "dimension-chord", "fact-builder", "report-coverage"):
        yield name, comparison / f"taxonomy-{name}.html", VIEWS[name]
    for date in ("2023-12-22", "2026-08-30"):
        directory = output / date
        yield f"{date}-report", directory / "report-ixbrl.xhtml", ".hero"
        for name in ("dashboard", "graph", "tree", "external-schemas", "impact-heatmap"):
            selector = ".dash-card" if name == "dashboard" else JAVA_VIEWS[name]
            yield f"{date}-{name}", directory / f"taxonomy-visualization-{name}.html", selector


def compare(actual: Image.Image, baseline: Path, failures: Path) -> bool:
    expected = None
    mask = None
    reason = "missing baseline"
    if baseline.is_file():
        with Image.open(baseline) as image:
            expected = image.convert("RGB")
        reason = f"expected {expected.size}, got {actual.size}"
        if expected.size == actual.size:
            r, g, b = ImageChops.difference(expected, actual).split()
            delta = ImageChops.lighter(ImageChops.lighter(r, g), b)
            mask = delta.point(lambda value: 255 if value > MAX_CHANNEL_DELTA else 0)
            ratio = mask.histogram()[255] / (actual.width * actual.height)
            if ratio <= MAX_CHANGED_RATIO:
                return True
            reason = f"{ratio:.3%} changed pixels (limit {MAX_CHANGED_RATIO:.3%})"
    failures.mkdir(parents=True, exist_ok=True)
    actual.save(failures / "actual.png")
    if expected is not None:
        expected.save(failures / "expected.png")
        if mask is not None:
            diff = expected.convert("L").convert("RGB")
            diff.paste((255, 0, 80), mask=mask)
            diff.save(failures / "diff.png")
    print(f"{baseline.name}: {reason}; see {failures}")
    return False


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=ROOT / "output")
    parser.add_argument("--update", action="store_true", help="Replace tracked baselines after intentional changes")
    args = parser.parse_args()
    snapshots = list(cases(args.output.resolve()))
    failed = 0
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(args=["--disable-lcd-text", "--font-render-hinting=none"])
        page = browser.new_page(offline=True, viewport={"width": 1280, "height": 900},
                                device_scale_factor=1, locale="de-DE", timezone_id="UTC",
                                color_scheme="light", reduced_motion="reduce")
        for name, path, selector in snapshots:
            page.goto(path.as_uri())
            page.locator(selector).first.wait_for(state="visible")
            page.evaluate("document.fonts.ready")
            png = page.screenshot(animations="disabled", caret="hide")
            baseline = BASELINES / f"{name}.png"
            if args.update:
                BASELINES.mkdir(parents=True, exist_ok=True)
                baseline.write_bytes(png)
            else:
                with Image.open(BytesIO(png)) as image:
                    if not compare(image.convert("RGB"), baseline, FAILURES / name):
                        failed += 1
        browser.close()
    action = "updated" if args.update else "checked"
    print(f"{len(snapshots)} visual baselines {action}, {failed} failures")
    return int(failed > 0)


if __name__ == "__main__":
    raise SystemExit(main())
