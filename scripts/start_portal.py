"""Build the offline home page from the outputs available on this machine."""

from html import escape
from pathlib import Path

from reference_network import ROOT


PROFILES = {"2023-12-22": "ESRS Set 1", "2026-08-30": "Revised ESRS Draft"}
SECTIONS = {
    "Taxonomie": [
        ("Visualisierungen", "taxonomy-visualization.html"),
        ("Master Dashboard", "taxonomy-visualization-dashboard.html"),
        ("Referenznetz", "taxonomy-reference-network.html"),
    ],
    "Berichte": [
        ("Interaktiver iXBRL-Viewer", "report-interaktiv.html"),
        ("Inline-Bericht · XHTML", "report-ixbrl.xhtml"),
        ("XBRL-Instanz · XML", "report-instance.xml"),
    ],
    "Assurance": [
        ("Assurance Center", "assurance/index.html"),
        ("Finanzaufstellungen", "assurance/index.html#statements"),
        ("Fact Explorer", "assurance/index.html#facts"),
        ("Prüfmeldungen", "assurance/index.html#findings"),
    ],
    "Exporte & Abgabe": [
        ("OIM Data Explorer", "oim/report-oim.html"),
        ("Filing Readiness Dashboard", "report-package/index.html"),
        ("Report Package Explorer", "report-package/index.html#explorer"),
    ],
}


def entry(output: Path, label: str, href: str, optional=False) -> str:
    path = output / href.partition("#")[0]
    available = path.is_file()
    if available and path.name == "report-interaktiv.html":
        available = (path.parent / "ixbrlviewer.js").is_file() and "ixbrlviewer.js" in path.read_text("utf8")
    if not available and optional:
        return ""
    title = escape(label)
    if not available:
        return f'<li class="missing">{title}<small>Nicht erzeugt</small></li>'
    return f'<li><a href="{escape(href)}">{title}<span aria-hidden="true">↗</span></a></li>'


def generate(output: Path) -> Path:
    groups = []
    for date, profile in PROFILES.items():
        sections = []
        for heading, items in SECTIONS.items():
            rows = "".join(entry(output, label, f"{date}/{path}") for label, path in items)
            if heading == "Assurance":
                rows += entry(output, "Synthetischer Test", f"{date}/assurance/synthetic/index.html", optional=True)
            sections.append(f'<section><h3>{escape(heading)}</h3><ul>{rows}</ul></section>')
        groups.append(f'<article><h2>{escape(profile)} <time>{date}</time></h2>{"".join(sections)}</article>')

    comparison = entry(output, "Alle Vergleichsansichten", "comparison/index.html")
    comparison += entry(output, "Qualitätsdashboard", "quality.html", optional=True)
    for script in sorted((ROOT / "templates" / "esrs").glob("[0-9][0-9]-*.js")):
        title = script.read_text("utf8").split(" | ", 1)[0].removeprefix("// ")
        comparison += entry(output, title, f"comparison/taxonomy-{script.stem[3:]}.html")
    groups.append(f'<article><h2>Taxonomie-Vergleich</h2><section><h3>Beide Profile</h3><ul>{comparison}</ul></section></article>')
    template = (ROOT / "templates" / "start-portal.html").read_text("utf8")
    output.mkdir(parents=True, exist_ok=True)
    path = output / "index.html"
    path.write_text(template.replace("{{groups}}", "".join(groups)), "utf8")
    print(path)
    return path


if __name__ == "__main__":
    generate(ROOT / "output")
