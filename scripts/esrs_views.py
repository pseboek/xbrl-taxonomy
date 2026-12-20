"""Generate the ESRS comparison portal and standalone views, without network access."""

import json
import re
from collections import Counter, defaultdict
from html import escape
from xml.etree import ElementTree as ET

from reference_network import PACKAGES, ROOT

TEMPLATES = ROOT / "templates" / "esrs"
OUTPUT = ROOT / "output" / "comparison"
XL = "{http://www.w3.org/1999/xlink}"


def local(name):
    return name.rsplit("}", 1)[-1]


def standard(text):
    match = re.match(r"(?:\[\d+\]\s*)?(?:ESRS\s*)?([ESG]\d|[12])\b", text)
    if match:
        code = match[1]
        return "ESRS " + code if code.isdigit() else code
    return ""


def read_fields(path):
    doc = json.loads(path.read_text("utf-8-sig"))
    result = {}
    for child in doc.get("imports", []):
        result.update(read_fields(path.parent / child))
    result.update(doc["fieldMappings"])
    return result


def add_report(date, concepts):
    draft = date.startswith("2026")
    scope = "esrs-draft-scope.json" if draft else "esrs-full-scope.json"
    required = set(json.loads((ROOT / "mapping" / "scopes" / scope).read_text("utf-8-sig"))["requiredFields"])
    sample = "fictive-esrs-input-draft.json" if draft else "fictive-esrs-input.json"
    source = ROOT / "src" / "main" / "resources" / "testdata" / sample
    values = {f["field"] for f in json.loads(source.read_text("utf-8-sig"))["facts"]
              if f.get("value") is not None and str(f["value"]).strip()}
    for field, spec in read_fields(ROOT / "mapping" / f"map-esrs-{date}.json").items():
        name = spec["concept"].split(":")[-1]
        if name in concepts:
            concepts[name]["fields"].append(field)
            if field in required:
                concepts[name]["scope"].append(field)
            if field in values:
                concepts[name]["filled"].append(field)
    path = ROOT / "output" / date / "report-instance.xml"
    if not path.exists():
        return False
    report = ET.parse(path)
    units = {u.get("id"): " ".join(u.itertext()).strip() for u in report.findall("{*}unit")}
    for fact in report.findall(f"{{https://xbrl.efrag.org/taxonomy/esrs/{date}}}*"):
        name = local(fact.tag)
        if name in concepts:
            concepts[name]["facts"].append(dict(value=fact.text, context=fact.get("contextRef"),
                                                unit=units.get(fact.get("unitRef"), "")))
    return True


def resolve_dimensions(concepts):
    # A targetRole redirects the next traversal into another definition network.
    graph = defaultdict(list)
    for c in concepts.values():
        for rel, target, role, _, next_role, usable in c["links"]:
            graph[c["name"], role, rel].append((target, next_role or role, usable))

    def descendants(name, role, relation):
        pending = list(graph[name, role, relation])
        seen = set()
        while pending:
            item, network, usable = pending.pop()
            if (item, network, usable) in seen:
                continue
            seen.add((item, network, usable))
            if usable:
                yield item
            pending.extend(graph[item, network, "domain-member"])

    for c in concepts.values():
        c["axes"], c["members"] = {}, []
        attrs = c["attrs"]
        if "domain" in attrs:
            head = attrs["domain"].split(":")[-1]
            members = set(descendants(head, attrs["linkrole"], "domain-member"))
            if attrs.get("headUsable") in ("true", "1"):
                members.add(head)
            c["members"] = sorted(members)
    for (name, role, rel), cubes in list(graph.items()):
        if rel != "all":
            continue
        items = {name, *descendants(name, role, "domain-member")}
        for cube, network, _ in cubes:
            for axis, domain_role, _ in graph[cube, network, "hypercube-dimension"]:
                members = set(descendants(axis, domain_role, "dimension-domain"))
                for item in items:
                    axes = concepts[item]["axes"]
                    axes[axis] = sorted(members.union(axes.get(axis, [])))


def arelle_log(path):
    if not path.exists():
        return None
    entries = []
    for line in path.read_text("utf-8-sig").splitlines():
        if not line.strip():
            continue
        line = line.replace(str(ROOT), ".").replace(ROOT.as_posix(), ".")
        match = re.match(r"\[([^]]+)]\s*(.*)", line)
        if not match and entries and line[0].isspace():
            entries[-1]["message"] += "\n" + line.strip()
            continue
        code, message = match.groups() if match else ("–", line)
        severity = re.search(r"\b(error|fatal|critical|warn(?:ing)?|info|debug)\b", code, re.I)
        level = "Unklassifiziert"
        if severity:
            key = severity[1].lower()
            level = ("Info" if key in ("info", "debug") else
                     "Warnung" if key.startswith("warn") else "Fehler")
        timing = re.search(r"\b(loaded|validated) in ([\d.,]+) secs?\b", message)
        entries.append(dict(code=code, message=message, level=level,
                            phase=timing[1] if timing else None,
                            seconds=float(timing[2].replace(",", ".")) if timing else None))
    return entries


def load(date, package):
    base = ROOT / "specifications" / package
    directory = base / "xbrl.efrag.org"
    schemas = sorted(directory.rglob("*.xsd"))
    documents = sorted(directory.rglob("*.xml"))
    concepts, ids, roles = {}, {}, {}
    metrics = {"XSD": len(schemas), "XML inkl. META-INF": len(documents) + len(list((base / "META-INF").glob("*.xml")))}
    imports = set()
    for path in schemas:
        schema = ET.parse(path)
        imports.update(el.get("schemaLocation") for el in schema.findall("{*}import"))
        for role in schema.findall(".//{*}roleType"):
            roles[role.get("roleURI")] = role.findtext("{*}definition", "")
        for el in schema.findall("{*}element"):
            attrs = {local(k): v for k, v in el.attrib.items()}
            name = attrs["name"]
            if "id" in attrs:
                ids[attrs["id"]] = name
            group = attrs.get("substitutionGroup", "")
            abstract = attrs.get("abstract") in ("true", "1")
            kind = {"xbrldt:dimensionItem": "Dimension", "xbrldt:hypercubeItem": "Hypercube",
                    "xbrli:item": "Abstrakt" if abstract else "Datenpunkt"}.get(group, "Sonstige")
            concepts[name] = dict(name=name, kind=kind, type=attrs.get("type", "–"),
                                  period=attrs.get("periodType", "–"), standards=[], refs=[], labels={},
                                  xml=ET.tostring(el, encoding="unicode").strip(), attrs=attrs,
                                  fields=[], scope=[], filled=[], facts=[], links=[], formulas=[])

    arcs = Counter()
    for path in documents:
        root = ET.parse(path).getroot()
        if path.name.startswith("for_"):
            for name in set(re.findall(r"\besrs:([\w.-]+)", path.read_text("utf-8-sig"))):
                if name in concepts:
                    concepts[name]["formulas"].append(path.name)
        for link in root:
            if link.get(XL + "type") != "extended":
                continue
            role = roles.get(link.get(XL + "role"), "")
            locs, resources = defaultdict(list), defaultdict(list)
            for el in link:
                label = el.get(XL + "label")
                if el.get(XL + "type") == "locator":
                    fragment = el.get(XL + "href").partition("#")[2]
                    if fragment in ids:
                        locs[label].append(ids[fragment])
                elif el.get(XL + "type") == "resource":
                    resources[label].append(el)
            for arc in link:
                if arc.get(XL + "type") != "arc" or arc.get("use") == "prohibited":
                    continue
                relation = arc.get(XL + "arcrole").split("/")[-1]
                arcs[relation] += 1
                target = arc.get(XL + "to")
                for name in locs[arc.get(XL + "from")]:
                    c = concepts[name]
                    for other in locs[target]:
                        c["links"].append([relation, other, link.get(XL + "role"), arc.get("weight"),
                                           arc.get("{http://xbrl.org/2005/xbrldt}targetRole"),
                                           arc.get("{http://xbrl.org/2005/xbrldt}usable") not in ("false", "0")])
                    if relation == "parent-child":
                        for item in [name, *locs[target]]:
                            code = standard(role)
                            if code and code not in concepts[item]["standards"]:
                                concepts[item]["standards"].append(code)
                    for res in resources[target]:
                        if local(res.tag) == "label":
                            key = res.get(XL + "role", "label").split("/")[-1]
                            c["labels"][key] = "".join(res.itertext()).strip()
                        elif local(res.tag) == "reference":
                            ref = {local(e.tag): e.text or "" for e in res}
                            c["refs"].append(ref)
                            if ref.get("Name") == "ESRS":
                                code = standard(ref.get("Section" if date.startswith("2026") else "Number", ""))
                                if code and code not in c["standards"]:
                                    c["standards"].append(code)

    metrics.update({"XSD-Elemente": len(concepts), "Schemaimporte (Ziele)": len(imports),
                    "Rollen": len(roles), "Presentation-Arcs": arcs["parent-child"],
                    "Formula-Dateien": sum(p.name.startswith("for_") for p in documents)})
    for c in concepts.values():
        c["label"] = c["labels"].get("label", c["name"])
        c["standards"].sort()
    report = add_report(date, concepts)
    resolve_dimensions(concepts)
    return dict(date=date, metrics=metrics, report=report, concepts=list(concepts.values()))


def generate():
    data = [load(*args) for args in PACKAGES.items()]
    OUTPUT.mkdir(parents=True, exist_ok=True)
    template = (TEMPLATES / "page.html").read_text("utf8")
    cards = []
    for script in sorted(TEMPLATES.glob("[0-9][0-9]-*.js")):
        header, code = script.read_text("utf8").split("\n", 1)
        title, description, fields = header.removeprefix("// ").split(" | ")
        keys = set("name label type period kind standards".split() + fields.split())
        if fields == "logs":
            payload = [dict(date=date, logs={kind: arelle_log(ROOT / "output" / date / f"arelle-{kind}.log")
                                            for kind in ("xbrl", "ixbrl")}) for date in PACKAGES]
        else:
            payload = [{**d, "concepts": [{k: v for k, v in c.items() if k in keys} for c in d["concepts"]]}
                       for d in data]
        filename = "taxonomy-" + script.stem[3:] + ".html"
        cards.append(f'<a class="card" href="{filename}"><small>{script.stem[:2]}</small>'
                     f'<h2>{escape(title)}</h2>{escape(description)} ↗</a>')
        page = template.replace("{{title}}", escape(title)).replace("{{description}}", escape(description))
        page = page.replace("{{view}}", code).replace("{{data}}", json.dumps(payload, separators=(",", ":")).replace("<", "\\u003c"))
        (OUTPUT / filename).write_text(page, "utf8")
    index = template.split('<div id="controls"')[0].replace("{{title}}", "ESRS · Taxonomy Explorer")
    index = index.replace("{{description}}", "Set 1 und Revised Draft im Vergleich · Jede Ansicht funktioniert auch einzeln offline.")
    (OUTPUT / "index.html").write_text(index + '<div class="grid">' + "".join(cards) + "</div></main>", "utf8")
    print(OUTPUT, len(cards), "views", [d["metrics"] for d in data])


if __name__ == "__main__":
    generate()
