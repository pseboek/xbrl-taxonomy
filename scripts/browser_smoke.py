"""Exercise generated ESRS pages directly from disk in offline Chromium."""

import argparse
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
    page.goto((directory / "taxonomy-visualization-dashboard.html").as_uri())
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
                dashboard(page, output / date)
        except Exception:
            print(f"Smoke failed at {page.url}", file=sys.stderr)
            raise
        finally:
            browser.close()
            for error in errors:
                print(error, file=sys.stderr)
    if errors:
        return 1
    print(f"Offline Chromium passed: index, {len(VIEWS)} views, 2 networks, 2 dashboards")
    return 0


if __name__ == "__main__":
    sys.exit(main())
