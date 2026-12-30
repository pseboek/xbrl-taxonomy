"""Exercise generated ESRS pages directly from disk in offline Chromium."""

import argparse
import re
import sys
from pathlib import Path

from playwright.sync_api import ConsoleMessage, Page, expect, sync_playwright


VIEWS = {
    "evolution-dashboard": "button[data-key]",
    "concept-explorer": "#detail h2",
    "migration-sankey": "svg path",
    "sunburst": "#charts svg",
    "treemap": "#charts svg",
    "disclosure-navigator": "summary",
    "breaking-changes": "summary",
    "fact-builder": "#xml",
    "datatype-explorer": "button[data-key]",
    "dimension-chord": "#pairs table",
    "report-coverage": "button[data-step]",
    "arelle-results": ".grid article h2",
}

JAVA_VIEWS = {
    "tree": "#hierarchyRoot .role > summary",
    "graph": "#dependencyGraph circle[data-n]",
    "layer": ".layout-table tbody details summary",
    "matrix": "#conceptIndex .search-card",
    "flow": ".flow-step .count",
    "hypercube": ".role[open] .binding-list code",
    "hypercube-3d": "#hypercube3dTable tr code",
    "coverage": ".coverage-row code",
    "enumeration": ".enum-card .node-meta",
    "reference": ".reference-card .node-meta",
    "calculation": ".calc-row code",
    "intersection": ".intersection-row code",
    "validation": ".validation-row",
    "allocation": ".allocation-row code",
    "stats": '.layout-table tbody tr td:last-child:has-text("%")',
    "complexity": ".complexity-row code",
    "impact-heatmap": ".impact-row[data-score] code",
    "hypercube-dimension-inventory": ".hdi-row[data-members] code",
    "mapping-flow": ".mapping-flow-row td:nth-child(3) code",
    "concept-backlog": ".backlog-row code",
    "scope-period-analysis": ".scope-row code",
    "rule-coverage-matrix": ".rule-row code",
    "intersection-risk": ".risk-row code",
    "traceability-matrix": ".trace-row code",
    "dimension-cooccurrence": ".co-row code",
    "default-member-quality": ".def-row .legend-pill",
    "enum-domain-validity": ".enum-domain-row code",
    "external-schemas": "#externalSubstitutionTable .external-substitution-row code",
}


def comparison(page: Page, directory: Path) -> None:
    index = (directory / "index.html").as_uri()
    page.goto(index)
    expect(page.locator("a.card")).to_have_count(len(VIEWS))
    for name, selector in VIEWS.items():
        filename = f"taxonomy-{name}.html"
        page.locator(f'a.card[href="{filename}"]').click()
        expect(page).to_have_url((directory / filename).as_uri())
        result = page.locator(f"#app {selector}").first
        result.wait_for(state="visible")
        if name in ("evolution-dashboard", "datatype-explorer"):
            result.click()
            expect(page.locator("#details table")).to_have_count(2)
        elif name == "concept-explorer":
            page.locator("#version").select_option(index=1)
            expect(page.locator("#detail")).to_contain_text("2026-08-30")
        elif name == "arelle-results":
            page.locator("#format").select_option("xbrl")
            expect(page.locator("#app .grid article")).to_have_count(2)
        page.locator("header a").click()
        expect(page).to_have_url(index)


def network(page: Page, directory: Path) -> None:
    page.goto((directory / "taxonomy-reference-network.html").as_uri())
    node = page.locator("#list button").first
    node.click()
    expect(page.locator("#detail strong")).to_be_visible()
    page.locator("#back").click()
    expect(page.locator("#detail")).to_be_hidden()
    page.locator("#search").fill("no-such-node-smoke-test")
    expect(page.locator("#empty")).to_be_visible()
    page.locator("#reset").click()
    expect(node).to_be_visible()


def dashboard(page: Page, directory: Path) -> None:
    filename = "taxonomy-visualization-dashboard.html"
    page.locator(f'a[href="{filename}"]').click()
    expect(page).to_have_url((directory / filename).as_uri())
    search = page.locator("#dashSearch")
    cards = page.locator(".dash-card:visible")
    expect(cards.first).to_be_visible()
    total = cards.count()
    search.fill("no-such-card-smoke-test")
    expect(cards).to_have_count(0)
    expect(page.locator("#dashEmpty")).to_be_visible()
    search.clear()
    expect(cards).to_have_count(total)
    page.locator("#dashFocusStructure").check()
    expect(page.locator('.dash-card[data-group="struktur"]').first).to_be_visible()
    expect(page.locator('.dash-card:not([data-group="struktur"]):visible')).to_have_count(0)
    page.locator("#dashFocusStructure").uncheck()
    expect(cards).to_have_count(total)


def check_export(page: Page, name: str) -> None:
    impact = name == "impact-heatmap"
    rows = page.locator(".impact-row" if impact else ".backlog-row")
    concept = rows.first.locator("code").nth(1 if impact else 0).inner_text()
    search = page.locator('input[type="search"]')
    search.fill(concept)
    visible = rows.evaluate_all("rows => rows.filter(r => !r.hidden).length")
    if not 0 < visible < rows.count():
        raise AssertionError(f"{name}: filter returned {visible} rows")
    with page.expect_download() as download:
        page.get_by_role("button", name="TSV-Export").click()
    file = download.value
    lines = file.path().read_text(encoding="utf8").splitlines()
    if file.suggested_filename != f"{name}.tsv" or len(lines) != visible + 1:
        raise AssertionError(f"{name}: expected header and {visible} TSV records")
    columns = 8 if impact else 7
    if any(len(line.split("\t")) != columns for line in lines) or concept not in lines[1]:
        raise AssertionError(f"{name}: malformed TSV or wrong concept")
    search.clear()


def java_views(page: Page, directory: Path) -> None:
    overview = (directory / "taxonomy-visualization.html").as_uri()
    page.goto(overview)
    expect(page.locator("h1")).to_have_text("ESRS Taxonomie-Visualisierungen")
    expect(page.locator(".summary .value").first).to_have_text(re.compile(r"[1-9]\d*"))
    links = page.locator('.view-card a[href^="taxonomy-visualization-"]')
    expect(links).to_have_count(len(JAVA_VIEWS))
    for name in JAVA_VIEWS:
        expect(page.locator(f'.view-card a[href="taxonomy-visualization-{name}.html"]')).to_have_count(1)

    dashboard(page, directory)
    hub = page.url
    for name, selector in JAVA_VIEWS.items():
        filename = f"taxonomy-visualization-{name}.html"
        page.locator(f'.dash-card a[href="{filename}"]').click()
        expect(page).to_have_url((directory / filename).as_uri())
        # Large views expose controls before their trailing scripts attach handlers.
        page.wait_for_load_state()
        if directory.name == "2026-08-30" and name in ("validation", "rule-coverage-matrix"):
            expect(page.locator("tbody td.muted").first).to_contain_text("keine Formula-Linkbases")
            if name == "validation":
                expect(page.locator("tbody .legend-pill").first).to_be_visible()
        else:
            result = page.locator(selector).first
            expect(result).to_be_visible()
            expect(result).to_contain_text(re.compile(r"\S"))
            if name == "tree":
                result.click()
                expect(page.locator(".role[open] .node-children .taxonomy-node").first).to_be_visible()
            elif name == "layer":
                result.click()
                expect(page.locator("details[open] .layout-row code").first).to_be_visible()
            elif name == "graph":
                node = result.get_attribute("data-n")
                search = page.locator("#graphSearch")
                search.fill("no-such-node-smoke-test")
                expect(page.locator("#dependencyGraph circle[data-n]")).to_have_count(0)
                expect(page.locator("#nodeInfo")).to_contain_text("keine Kanten")
                search.fill(node)
                expect(page.locator(f'circle[data-n="{node}"]')).to_be_visible()
                page.locator('button[onclick="clearGraphSearch()"]').click()
                expect(search).to_have_value("")
                expect(result).to_be_visible()
            elif name == "hypercube-3d":
                expect(page.locator("#hypercube3dCanvas")).to_be_visible()
                search = page.locator("#cubeSearch")
                cubes = page.locator("#hypercube3dTable code")
                count = cubes.count()
                cube = cubes.first.inner_text()
                search.fill("no-such-cube-smoke-test")
                expect(page.locator("#hypercube3dTable")).to_contain_text("Keine Hypercubes")
                search.fill(cube)
                expect(cubes.first).to_have_text(cube)
                search.clear()
                expect(cubes).to_have_count(count)
            elif name in ("impact-heatmap", "concept-backlog"):
                check_export(page, name)
            elif name in ("coverage", "reference", "intersection"):
                search = page.locator(f"#{name}Search")
                search.fill("no-such-concept-smoke-test")
                expect(result).to_be_hidden()
                search.clear()
                expect(result).to_be_visible()
        page.go_back()
        expect(page).to_have_url(hub)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path(__file__).resolve().parents[1] / "output")
    output = parser.parse_args().output.resolve()
    errors = []
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(headless=True)
        page = browser.new_page(offline=True)
        def log_console(message: ConsoleMessage) -> None:
            if message.type == "error":
                errors.append(f"{message.location.get('url') or page.url}: {message.text}")

        page.on("pageerror", lambda error: errors.append(f"{page.url}: {error}"))
        page.on("console", log_console)
        try:
            comparison(page, output / "comparison")
            for date in ("2023-12-22", "2026-08-30"):
                network(page, output / date)
                java_views(page, output / date)
        except Exception:
            print(f"Smoke failed at {page.url}", file=sys.stderr)
            raise
        finally:
            browser.close()
            for error in errors:
                print(error, file=sys.stderr)
    if errors:
        return 1
    print(f"Offline Chromium passed: index, {len(VIEWS)} comparison views, "
          f"2 networks, 2 overviews, 2 dashboards, {2 * len(JAVA_VIEWS)} Java views")
    return 0


if __name__ == "__main__":
    sys.exit(main())
