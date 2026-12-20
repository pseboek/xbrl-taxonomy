"""Build offline reference graphs from the two official ESRS packages."""

import json
import posixpath
import re
from collections import Counter, defaultdict
from pathlib import Path
from urllib.parse import urlsplit
from xml.etree import ElementTree
from xml.parsers import expat

ROOT = Path(__file__).resolve().parents[1]
PACKAGES = {
    "2023-12-22": "ESRS Set 1 XBRL Taxonomy",
    "2026-08-30": "Revised-ESRS-Draft-XBRL-Taxonomy-September-2026",
}
URL = re.compile(r"""https?://[^\s<>"']+""", re.I)


def scan(path, add):
    # Keep lexical attribute names (including xmlns) and comments; never load a DTD.
    parser = expat.ParserCreate()
    stack = []
    text = []

    def urls(value, kind, label):
        for url in URL.findall(value):
            add(url.rstrip(").,"), kind, label)

    def flush():
        if stack and text:
            tag = stack[-1]
            kind = "uri" if tag in ("df:linkrole", "df:arcrole", "tp:identifier") else "web"
            urls("".join(text), kind, tag)
        text.clear()

    def start(tag, attrs):
        flush()
        stack.append(tag)
        for key, value in attrs.items():
            if key == "xsi:schemaLocation":
                parts = value.split()
                for namespace, location in zip(parts[::2], parts[1::2], strict=True):
                    urls(namespace, "uri", "Namespace")
                    add(location, "web", key)
            elif key in ("schemaLocation", "xlink:href", "href", "xsi:noNamespaceSchemaLocation"):
                add(value.strip(), "web", tag + " · " + key)
            else:
                urls(value, "uri", key)

    def end(tag):
        flush()
        stack.pop()

    parser.StartElementHandler = start
    parser.EndElementHandler = end
    parser.CharacterDataHandler = text.append
    parser.CommentHandler = lambda value: urls(value, "web", "Kommentar")
    parser.StartDoctypeDeclHandler = lambda name, system, public, subset: urls(system or "", "web", "DOCTYPE")
    with path.open("rb") as stream:
        parser.ParseFile(stream)


def graph(folder):
    catalog = ElementTree.parse(folder / "META-INF" / "catalog.xml")
    rules = [(rule.attrib["uriStartString"], rule.attrib["rewritePrefix"])
             for rule in catalog.findall("{*}rewriteURI")]
    files = sorted(p.relative_to(folder).as_posix()
                   for root in ("META-INF", "xbrl.efrag.org")
                   for p in (folder / root).rglob("*") if p.suffix.lower() in (".xml", ".xsd"))
    nodes = {name: {"path": name, "kind": name[-3:]} for name in files}
    edges = defaultdict(Counter)

    def add(target, kind, label):
        original = target
        parts = urlsplit(target)
        if parts.path.lower().endswith((".xml", ".xsd")) or target.startswith("#"):
            # Internal concept fragments all point at the same package document.
            local = None
            if not parts.scheme:
                local = posixpath.join(posixpath.dirname(source), parts.path) if parts.path else source
            else:
                for prefix, replacement in rules:
                    if target.startswith(prefix):
                        local = posixpath.join("META-INF", replacement, target[len(prefix):].split("#")[0])
                        break
            if local is not None:
                target = posixpath.normpath(local)
                kind = "missing"
            else:
                kind = "external"
        node = nodes.setdefault(target, {"path": target, "kind": kind})
        if parts.scheme and kind == "missing":
            node["url"] = original
        if node["kind"] == "uri" and kind == "web":
            node["kind"] = kind
        edges[source, target][label] += 1

    for source in files:
        scan(folder / source, add)
    ids = {key: index for index, key in enumerate(nodes)}
    return {"nodes": list(nodes.values()),
            "edges": [[ids[a], ids[b], counts] for (a, b), counts in edges.items()]}


if __name__ == "__main__":
    template = (ROOT / "templates" / "reference-network.html").read_text(encoding="utf-8")
    for date, package in PACKAGES.items():
        data = graph(ROOT / "specifications" / package)
        title = package if date == "2023-12-22" else "Revised ESRS Draft XBRL Taxonomy · September 2026"
        payload = json.dumps(data, separators=(",", ":")).replace("<", "\\u003c")
        html = template.replace("{{title}}", title).replace("{{date}}", date).replace("{{data}}", payload)
        output = ROOT / "output" / date / "taxonomy-reference-network.html"
        output.parent.mkdir(exist_ok=True, parents=True)
        output.write_text(html, encoding="utf-8")
        print(output, Counter(n["kind"] for n in data["nodes"]), len(data["edges"]), "edges")
