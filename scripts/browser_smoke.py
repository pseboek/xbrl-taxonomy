"""Exercise generated ESRS pages directly from disk in offline Chromium."""

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

from axe_playwright_python.sync_playwright import Axe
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


JAVA_CONTRAST = ("body{background:#f4f7fb!important}"
                 ".flow-step[data-group]{background:var(--tint)!important}")
TABLE_CONTRAST = ".scroll{max-height:none!important;overflow:visible!important}"


def check_wcag(page: Page, contrast_css: str) -> None:
    results = Axe().run(page, options={
        "runOnly": {"type": "tag", "values": ["wcag2a", "wcag2aa", "wcag21a", "wcag21aa"]},
        "resultTypes": ["violations"],
    }).response
    if results["violations"]:
        failures = [
            f"{rule['id']} ({len(rule['nodes'])}): {node['target']} · {node['failureSummary']}"
            for rule in results["violations"] for node in rule["nodes"][:3]
        ]
        raise AssertionError(f"{page.url}: WCAG 2.1 A/AA\n" + "\n".join(failures))
    if contrast_css:
        check_contrast(page, contrast_css)
    for rule in results["incomplete"]:
        if rule["id"] == "color-contrast" and contrast_css:
            continue
        print(f"Manual review: {page.url}: {rule['id']} · {rule['nodes'][0]['target']}")


def check_contrast(page: Page, css: str) -> None:
    # Recheck gradients at the darkest stops, or expose cells clipped by the scroll region.
    style = page.add_style_tag(content=css)
    try:
        result = Axe().run(page, options={"runOnly": ["color-contrast"], "resultTypes": ["violations"]}).response
        for rule in result["violations"] + result["incomplete"]:
            node = rule["nodes"][0]
            raise AssertionError(f"{page.url}: contrast recheck · {node['target']} · {node['failureSummary']}")
    finally:
        style.evaluate("element => element.remove()")


def accessibility(page: Page, contrast_css: str = "") -> None:
    expect(page.locator("html")).to_have_attribute("lang", re.compile(r"^de(?:-|$)"))
    expect(page).to_have_title(re.compile(r"\S"))
    expect(page.get_by_role("heading", level=1)).to_have_accessible_name(re.compile(r"\S"))
    # Check in one pass: some views contain thousands of controls and links.
    issues, interactive = page.evaluate(r"""() => {
        const issues = [];
        let interactive = false;
        const selector = 'input, select, textarea, button, [role=button], a[href], summary, svg, canvas';
        for (const el of document.querySelectorAll(selector)) {
            if (!el.getClientRects().length || getComputedStyle(el).visibility === 'hidden') continue;
            const graphic = el.matches('svg, canvas');
            if (graphic && el.closest('[aria-hidden=true]')) continue;
            if (!graphic && !el.matches(':disabled')) interactive = true;
            const labelIds = el.getAttribute('aria-labelledby')?.trim();
            const name = labelIds
                ? labelIds.split(/\s+/).map(id => document.getElementById(id)?.textContent).join(' ')
                : el.getAttribute('aria-label') ||
                  Array.from(el.labels || [], label => label.innerText).join(' ') ||
                  (el.matches('button, [role=button], a, summary') && el.textContent);
            const target = el.localName + (el.id ? '#' + el.id : '');
            if (!name || !name.trim()) issues.push(`${target}: missing explicit name`);
            if (el.matches('[role=button]:not(button)') && el.tabIndex < 0)
                issues.push(`${target}: button not in tab order`);
            if (issues.length >= 5) break;
        }
        return [issues, interactive];
    }""")
    if issues:
        raise AssertionError(f"{page.url}: {'; '.join(issues)}")
    check_wcag(page, contrast_css)
    if interactive:
        page.keyboard.press("Tab")
        if not page.evaluate("document.activeElement.matches(':focus-visible:not(body)')"):
            raise AssertionError(f"{page.url}: Tab did not focus a control")


def comparison(page: Page, directory: Path) -> None:
    index = (directory / "index.html").as_uri()
    page.goto(index)
    expect(page.locator("a.card")).to_have_count(len(VIEWS))
    accessibility(page)
    for name, selector in VIEWS.items():
        filename = f"taxonomy-{name}.html"
        page.locator(f'a.card[href="{filename}"]').click()
        expect(page).to_have_url((directory / filename).as_uri())
        result = page.locator(f"#app {selector}").first
        result.wait_for(state="visible")
        accessibility(page, TABLE_CONTRAST if name in ("breaking-changes", "datatype-explorer") else "")
        if name in ("evolution-dashboard", "datatype-explorer"):
            result.click()
            expect(page.locator("#details table")).to_have_count(2)
        elif name == "concept-explorer":
            page.locator("#version").select_option(index=1)
            expect(page.locator("#detail")).to_contain_text("2026-08-30")
        elif name == "migration-sankey":
            if not page.locator("#rows table").evaluate("""table =>
                table.tBodies[0].rows.length > 0 && Array.from(table.tBodies[0].rows).every(
                    row => row.cells.length === table.tHead.rows[0].cells.length)"""):
                raise AssertionError("Sankey headers do not match data rows")
            band = page.locator("path[data-click]").first
            size = int(band.locator("title").text_content().split(" · ")[-1])
            expect(band).to_have_accessible_name(re.compile(r"\S"))
            band.press("Enter")
            expect(page.locator("#rows tbody tr")).to_have_count(size)
        elif name in ("treemap", "sunburst"):
            if name == "treemap":
                # SVG labels overlap their rectangles, so axe cannot infer the background.
                for color in page.evaluate("paletteESRS"):
                    channels = [v / 255 for v in bytes.fromhex(color.removeprefix("#"))]
                    linear = [v / 12.92 if v <= 0.04045 else ((v + 0.055) / 1.055) ** 2.4 for v in channels]
                    luminance = sum(v * weight for v, weight in zip(linear, (0.2126, 0.7152, 0.0722), strict=True))
                    if 1.05 / (luminance + 0.05) < 4.5:
                        raise AssertionError(f"Insufficient contrast for white Treemap text on {color}")
                tile = page.locator("svg g[data-click]:has(text)").first
                tile.hover()
                expect(tile).to_have_css("opacity", "1")
            page.locator("#charts button[data-click]").first.click()
            expect(page.locator('[data-depth="1"]')).to_be_visible()
            page.locator('[data-depth="0"]').click()
            expect(page.locator("#charts svg")).to_have_count(2)
            expect(page.locator('[data-depth="1"]')).to_have_count(0)
        elif name in ("disclosure-navigator", "breaking-changes"):
            details = page.locator("#app details").first
            was_open = details.evaluate("element => element.open")
            result.press("Space")
            expect(details).to_have_js_property("open", not was_open)
        elif name == "fact-builder":
            page.locator("#value").fill("12,50")
            expect(page.get_by_role("status")).to_contain_text("ungültig")
            expect(result).to_be_empty()
            page.locator("#entity").fill("A & B <Test>")
            page.locator("#value").fill("12.50")
            xml = ET.fromstring(result.inner_text())
            if xml.findtext(".//{*}identifier") != "A & B <Test>" or xml[-1].text != "12.50":
                raise AssertionError("Fact Builder XML did not preserve entity and value")
        elif name == "dimension-chord":
            pairs = page.locator("#pairs tbody tr")
            count = pairs.count()
            page.locator("#pairs button[data-axis]").first.click()
            if not 0 < pairs.count() < count:
                raise AssertionError("Axis selection did not narrow the pairs")
            page.locator("#clear").click()
            expect(pairs).to_have_count(count)
        elif name == "report-coverage":
            for i, count in enumerate((40, 13)):
                facts = page.locator("#funnels article").nth(i).get_by_role("button", name=f"{count} Facts")
                facts.click(timeout=5000)
                expect(page.locator("#results h2")).to_contain_text("Gesamte Instanz")
                expect(page.locator("#results tbody tr").first).to_be_visible()
        elif name == "arelle-results":
            page.locator("#format").select_option("xbrl")
            expect(page.locator("#app .grid article")).to_have_count(2)
        page.locator("header a").click()
        expect(page).to_have_url(index)


def network(page: Page, directory: Path) -> None:
    page.goto((directory / "taxonomy-reference-network.html").as_uri())
    accessibility(page)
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
    accessibility(page, JAVA_CONTRAST)
    titles = cards.locator(".title a").all_text_contents()
    if titles != sorted(titles, key=str.casefold):
        raise AssertionError(f"Dashboard cards not sorted: {titles}")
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


def portal(page: Page, output: Path) -> None:
    page.goto((output / "index.html").as_uri())
    expect(page.locator("h1")).to_have_text("ESRS Startportal")
    accessibility(page, "header{background:#104354!important}")
    for href in page.locator("a").evaluate_all("links => links.map(a => a.getAttribute('href'))"):
        if not (output / href.partition("#")[0]).is_file():
            raise AssertionError(f"Missing portal target: {href}")
    page.set_viewport_size({"width": 390, "height": 800})
    page.get_by_role("checkbox").check()
    search = page.get_by_role("searchbox")
    search.fill("draft referenznetz")
    expect(page.locator("a:visible")).to_have_count(1)
    expect(page.locator("a:visible")).to_have_attribute("href", "2026-08-30/taxonomy-reference-network.html")
    if page.evaluate("document.documentElement.scrollWidth > innerWidth"):
        raise AssertionError("Portal overflows mobile viewport")
    search.fill("no-such-view")
    expect(page.locator("#empty")).to_be_visible()
    search.fill("")
    expect(page.locator("#empty")).to_be_hidden()
    page.set_viewport_size({"width": 1280, "height": 720})
    if (output / "quality.html").is_file():
        page.locator('a[href="quality.html"]').click()
        accessibility(page)


def java_views(page: Page, directory: Path) -> None:
    overview = (directory / "taxonomy-visualization.html").as_uri()
    page.goto(overview)
    expect(page.locator("h1")).to_have_text("ESRS Taxonomie-Visualisierungen")
    accessibility(page, JAVA_CONTRAST)
    for group in ("struktur", "quality", "coverage"):
        titles = page.locator(f"#{group} .view-card .title a").all_text_contents()
        if not titles or titles != sorted(titles, key=str.casefold):
            raise AssertionError(f"{group} cards missing or not sorted: {titles}")
    if (directory / "taxonomy-reference-network.html").is_file():
        expect(page.locator('nav[aria-label="Direktzugriff"] a[href="taxonomy-reference-network.html"]')).to_have_count(1)
    expect(page.locator(".summary .value").first).to_have_text(re.compile(r"[1-9]\d*"))
    links = page.locator('.view-card a[href^="taxonomy-visualization-"]')
    expect(links).to_have_count(len(JAVA_VIEWS))
    for name in JAVA_VIEWS:
        expect(page.locator(f'.view-card a[href="taxonomy-visualization-{name}.html"]')).to_have_count(1)

    dashboard(page, directory)
    hub = page.url
    targets = set()
    links_to_check = set()
    for name, selector in JAVA_VIEWS.items():
        filename = f"taxonomy-visualization-{name}.html"
        page.locator(f'.dash-card a[href="{filename}"]').click()
        expect(page).to_have_url((directory / filename).as_uri())
        # Large views expose controls before their trailing scripts attach handlers.
        page.wait_for_load_state()
        accessibility(page, JAVA_CONTRAST)
        if name in ("coverage", "reference", "traceability-matrix"):
            targets.update(page.locator("[id]").evaluate_all(
                "els => els.map(e => location.href + '#' + e.id)"))
        if name in ("concept-backlog", "impact-heatmap"):
            links_to_check.update(page.locator('a[href*=".html#"]').evaluate_all(
                "links => links.map(a => a.href)"))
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
            elif name == "flow":
                expect(page.locator(".flow-step .count")).to_have_count(5)
            elif name == "stats":
                shares = page.locator(".layout-table").first.locator("tbody tr td:last-child").all_inner_texts()
                if abs(sum(float(s.removesuffix("%")) for s in shares) - 100) > 0.5:
                    raise AssertionError(f"Layer percentages do not add up: {shares}")
            elif name == "hypercube":
                toggle = page.locator(".role > summary").first
                toggle.click()
                expect(page.locator(".role").first).to_have_js_property("open", False)
                toggle.click()
                expect(result).to_be_visible()
            elif name == "layer":
                result.click()
                expect(page.locator("details[open] .layout-row code").first).to_be_visible()
            elif name == "graph":
                node = result.get_attribute("data-n")
                if not node:
                    raise AssertionError("Graph node has no identifier")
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
            if name in ("mapping-flow", "validation"):
                toggle = page.locator("button[data-hidden-count]").first
                label = toggle.inner_text()
                toggle.click()
                expect(toggle).to_have_text("weniger anzeigen")
                toggle.click()
                expect(toggle).to_have_text(label)
            if name not in ("graph", "hypercube-3d", "impact-heatmap", "concept-backlog",
                            "flow", "stats", "hypercube", "layer"):
                search = page.locator('input[id$="Search"]').first
                search.fill("no-such-concept-smoke-test")
                expect(result).to_be_hidden()
                search.clear()
                expect(result).to_be_visible()
        page.go_back()
        expect(page).to_have_url(hub)
    missing = links_to_check - targets
    if not links_to_check or missing:
        raise AssertionError(f"{directory}: checked {len(links_to_check)} links, missing: {sorted(missing)[:3]}")


def assurance(page: Page, directory: Path, fact_count: int) -> None:
    result = json.loads((directory / "results.json").read_text(encoding="utf8"))
    page.goto((directory / "index.html").as_uri())
    accessibility(page, TABLE_CONTRAST)
    header = expect(page.locator("header"))
    if directory.name == "synthetic":
        header.to_contain_text("SYNTHETISCHER TEST")
    else:
        header.not_to_contain_text("SYNTHETISCHER TEST")
    buttons = page.locator("#nav button")
    expect(buttons).to_have_count(33)
    for button in buttons.all():
        button.click()
        expect(page.locator("#title")).to_have_text(button.inner_text())
        expect(page.locator("#chips strong")).to_have_text(re.compile(r"\d+ / \d+"))
        if button.get_attribute("data-id") == "statements" and result["statements"] is None:
            expect(page.locator("#empty")).to_contain_text("--esef")
            expect(page.locator("#download")).to_be_disabled()
    page.set_viewport_size({"width": 390, "height": 800})
    for key in ("typed", "timeline", "overlay", "transformations", "anchorGraph", "waterfall", "languages"):
        page.locator(f'#nav [data-id="{key}"]').click()
        expect(page.locator("#nav [aria-current=page]")).to_have_attribute("data-id", key)
        if not page.locator("#body tr").count():
            expect(page.locator("#empty")).not_to_be_empty()
            continue
        chart = page.locator("#extra .visual")
        expect(chart).to_be_visible()
        if key == "timeline":
            chart.locator("summary").first.click()
            expect(chart.locator("details .tile").first).to_be_visible()
        elif key == "overlay":
            chart.locator("button").nth(1).press("Enter")
            expect(chart.locator("mark")).to_have_text(result["tagging"][1]["raw"])
        elif chart.locator("option").count() > 1:
            chart.locator("select").select_option(index=1)
            expect(chart.locator(".detail")).not_to_be_empty()
        if page.evaluate("document.documentElement.scrollWidth > innerWidth"):
            raise AssertionError(f"{directory}: {key} overflows mobile viewport")
        page.locator("#search").fill("no-such-fact-smoke-test")
        expect(chart).to_have_count(0)
    page.set_viewport_size({"width": 1280, "height": 720})
    page.locator('#nav [data-id="facts"]').click()
    rows = page.locator("#body tr")
    fact_count += sum(row["source"] not in ("XBRL", "iXBRL") for row in result["facts"])
    expect(rows).to_have_count(fact_count)
    page.locator("#search").fill("no-such-fact-smoke-test")
    expect(rows).to_have_count(0)
    expect(page.locator("#empty")).to_have_text("Keine Treffer")
    page.locator("#search").clear()
    expect(rows).to_have_count(fact_count)
    with page.expect_download() as download:
        page.locator("#download").click()
    exported = json.loads(download.value.path().read_text(encoding="utf8"))
    if exported != result["facts"]:
        raise AssertionError(f"{directory}: Fact Explorer export differs from assurance results")


def report_exports(page: Page, output: Path) -> None:
    for date, count in (("2023-12-22", 40), ("2026-08-30", 13)):
        directory = output / date
        page.goto((directory / "oim" / "report-oim.html").as_uri())
        expect(page.locator("tbody tr")).to_have_count(count)
        accessibility(page)
        page.get_by_role("searchbox").fill("not-a-sample-concept")
        expect(page.locator("tbody tr")).to_have_count(0)
        package = directory / "report-package"
        page.goto((package / "index.html").as_uri())
        accessibility(page)
        page.locator("#filter").select_option("Offen")
        expect(page.locator("#checks article")).to_have_count(1)
        page.locator("#members button").last.click()
        page.locator("#query").fill("schemaRef")
        expect(page.locator("#source")).to_contain_text("https://xbrl.efrag.org/")
        archive = json.loads((package / "results.json").read_text("utf8"))["archive"]
        page.locator("#file").set_input_files(package / archive)
        expect(page.locator("#match")).to_have_text("Identischer SHA-256")
        page.locator("#file").set_input_files(package / "results.json")
        expect(page.locator("#match")).to_have_text("Abweichender SHA-256")


def strict_reports(page: Page, output: Path) -> None:
    for date, xbrl, inline in (("2023-12-22", 40, 78), ("2026-08-30", 13, 26)):
        directory = output / date
        page.goto((directory / "report-ixbrl.xhtml").as_uri())
        expect(page.locator("[contextRef]")).to_have_count(inline)
        expect(page.locator(".hero")).to_be_visible()
        page.goto((directory / "report-interaktiv.html").as_uri())
        report = page.frame_locator('iframe[title="iXBRL document view"]')
        expect(report.locator(".ixbrl-element")).to_have_count(inline, timeout=15000)
        assurance(page, directory / "assurance", xbrl + inline)
        if date == "2026-08-30":
            assurance(page, directory / "assurance" / "synthetic", xbrl + inline)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path(__file__).resolve().parents[1] / "output")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--reports-only", action="store_true", help="Check strict reports, viewers and assurance pages")
    mode.add_argument("--exports-only", action="store_true", help="Check OIM and package dashboards")
    args = parser.parse_args()
    output = args.output.resolve()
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
            if args.exports_only:
                report_exports(page, output)
            elif args.reports_only:
                strict_reports(page, output)
            else:
                portal(page, output)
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
    if args.exports_only:
        print("Offline Chromium passed: 2 OIM explorers, 2 package dashboards")
        return 0
    if args.reports_only:
        print("Offline Chromium passed: 2 inline reports, 2 viewers, 3 assurance centers")
        return 0
    print(f"Offline Chromium passed: start portal, index, {len(VIEWS)} comparison views, "
          f"2 networks, 2 overviews, 2 dashboards, {2 * len(JAVA_VIEWS)} Java views")
    return 0


if __name__ == "__main__":
    sys.exit(main())
