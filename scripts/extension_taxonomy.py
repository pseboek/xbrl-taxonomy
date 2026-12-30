"""Generate a single-role XBRL taxonomy package for the extension template."""

from decimal import Decimal
from graphlib import CycleError, TopologicalSorter
from io import BytesIO
from pathlib import Path
import re
from zipfile import ZipFile, ZIP_DEFLATED

from lxml import etree as xml


NS = {
    "xs": "http://www.w3.org/2001/XMLSchema",
    "xbrli": "http://www.xbrl.org/2003/instance",
    "link": "http://www.xbrl.org/2003/linkbase",
    "xlink": "http://www.w3.org/1999/xlink",
}
TP = "http://xbrl.org/2016/taxonomy-package"
CAT = "urn:oasis:names:tc:entity:xmlns:xml:catalog"
LANG = "{http://www.w3.org/XML/1998/namespace}lang"
ROLE = "http://www.xbrl.org/2003/role/"
ARC = "http://www.xbrl.org/2003/arcrole/"
WIDER = "http://www.esma.europa.eu/xbrl/esef/arcrole/wider-narrower"
NUMERIC = {"xbrli:decimalItemType", "xbrli:integerItemType", "xbrli:monetaryItemType", "xbrli:pureItemType"}
TYPES = NUMERIC | {"xbrli:stringItemType", "xbrli:booleanItemType", "xbrli:dateItemType"}


def require(ok, message):
    if not ok:
        raise ValueError(message)


def add(parent, tag, **attrs):
    prefix, local = tag.split(":")
    return xml.SubElement(parent, f"{{{NS[prefix]}}}{local}", attrs)


def link(parent, tag, kind, **attrs):
    name = tag if tag.startswith("{") else f"{{{NS['link']}}}{tag}"
    return xml.SubElement(parent, name, {f"{{{NS['xlink']}}}{k}": v for k, v in {"type": kind, **attrs}.items()})


def parse_dts(rows, heading, anchored):
    schemas, files = {}, {}
    role = None
    for spec, kind, key, value, uri in rows:
        if kind == "schema" and spec in ("import", "extension"):
            require(spec not in schemas, f"Duplicate {spec} schema")
            schemas[spec] = key, value, uri
        elif spec == "extension" and kind == "linkbase":
            require(key not in files, f"Duplicate linkbase {key}")
            files[key] = value
        elif spec == "extension" and kind == "role" and role is None:
            require(value == heading and isinstance(value, str) and value.strip(), "Role must match Concepts heading")
            role = uri
        else:
            raise ValueError(f"Unsupported DTS row: {spec} {kind}")
    require(len(schemas) == 2, "Expected one imported schema and one extension schema")
    prefix, entry, namespace = schemas["extension"]
    base, href, imported = schemas["import"]
    for name in (prefix, base):
        require(valid_name(name) and name not in NS and not name.lower().startswith("xml"), f"Invalid prefix: {name}")
    require(base != prefix and namespace != imported, "Import and extension must be distinct")
    for uri in (namespace, href, imported, role):
        require(isinstance(uri, str) and re.fullmatch(r"https?://[^?#\s]+", uri), f"Invalid DTS URI: {uri}")
    require(isinstance(entry, str) and re.fullmatch(r"[\w-][\w.-]*\.xsd", entry), f"Invalid entry: {entry}")
    if anchored:
        files.setdefault("definition", f"{Path(entry).stem}_def.xml")
    expected = {"presentation", "calculation", "label"}
    require(set(files) == (expected | {"definition"} if anchored else expected), "Unexpected or missing linkbases")
    for filename in files.values():
        require(isinstance(filename, str) and re.fullmatch(r"[\w-][\w.-]*\.xml", filename),
                f"Invalid DTS filename: {filename}")
    require(len({f.lower() for f in files.values()} | {entry.lower()}) == len(files) + 1, "Duplicate DTS filename")
    return schemas["extension"], schemas["import"], files, role


def valid_name(name):
    return isinstance(name, str) and re.fullmatch(r"[^\W\d][\w.-]*", name)


def validate_concepts(concepts, prefix):
    require(concepts, "No concepts")
    seen, path = {}, []
    arcs = {"presentation": [], "calculation": [], "label": []}
    for row in concepts:
        label, p, name, dtype, group, period, abstract, depth, parent, weight = row
        qname = f"{p}:{name}"
        require(p == prefix and valid_name(name) and qname not in seen, f"Invalid or duplicate concept {qname}")
        require(isinstance(label, str) and label.strip() and group == "xbrli:item" and dtype in TYPES
                and period in ("instant", "duration") and isinstance(abstract, bool), f"Invalid properties: {qname}")
        require(type(depth) is int and 0 <= depth <= len(path), f"Invalid depth: {qname}")
        if depth:
            arcs["presentation"].append((path[depth - 1], qname, {}))
        path[depth:] = [qname]
        arcs["label"].append((qname, label, {}))
        # Earlier parents guarantee an acyclic summation network.
        if parent is not None or weight is not None:
            require(parent in seen and seen[parent] == (dtype, period, False)
                    and not abstract and dtype in NUMERIC, f"Invalid calculation parent for {qname}")
            require(type(weight) in (int, float) and weight != 0, f"Invalid calculation weight for {qname}")
            arcs["calculation"].append((parent, qname, {"weight": format(Decimal(str(weight)), "f")}))
        seen[qname] = dtype, period, abstract
    return arcs


def add_anchors(anchors, base, href, imported, locations):
    # Resolve actual element IDs, never guess imported fragments from a QName.
    candidates = Path(__file__).resolve().parents[1].glob("specifications/*/*/taxonomy/esrs/*/esrs.xsd")
    schema = next((p for p in candidates if href == "https://" + "/".join(p.parts[-5:])), None)
    require(schema, "Anchors require a locally available ESRS entry schema")
    root = xml.parse(str(schema)).getroot()
    require(root.get("targetNamespace") == imported, "Mismatched imported namespace")
    targets = {f"{base}:{e.get('name')}": href + "#" + e.get("id")
               for e in root.findall("xs:element", NS) if e.get("id")}
    arcs = []
    seen = set()
    hierarchy = TopologicalSorter()
    for row in anchors:
        wider, narrower = row["wider"], row["narrower"]
        pair = frozenset((wider, narrower))
        require(pair not in seen and ((wider in locations and narrower in targets)
                or (narrower in locations and wider in targets)), f"Invalid anchor {wider} → {narrower}")
        seen.add(pair)
        hierarchy.add(narrower, wider)
        arcs.append((wider, narrower, {}))
    try:
        hierarchy.prepare()
    except CycleError as exc:
        raise ValueError("Cyclic wider-narrower anchors") from exc
    locations.update(targets)
    return arcs


def linkbase(kind, arcs, locations, entry, role):
    root = xml.Element(f"{{{NS['link']}}}linkbase", nsmap=NS)
    if kind == "label":
        role = ROLE + "link"
    else:
        link(root, "roleRef", "simple", href=entry + "#role").set("roleURI", role)
    if kind == "definition":
        link(root, "arcroleRef", "simple", href=entry + "#wider-narrower").set("arcroleURI", WIDER)
    network = link(root, kind + "Link", "extended", role=role)
    arcrole = {"presentation": ARC + "parent-child", "label": ARC + "concept-label",
               "calculation": ARC + "summation-item", "definition": WIDER}[kind]
    labels = {}

    def locator(qname):
        if qname not in labels:
            labels[qname] = f"loc{len(labels)}"
            link(network, "loc", "locator", href=locations[qname], label=labels[qname])
        return labels[qname]

    for i, (source, target, attrs) in enumerate(arcs, 1):
        start = locator(source)
        if kind == "label":
            end = f"label{i}"
            resource = link(network, "label", "resource", role=ROLE + "label", label=end)
            resource.set(LANG, "de")
            resource.text = target
        else:
            end = locator(target)
        arc = link(network, kind + "Arc", "arc", arcrole=arcrole, to=end, **{"from": start})
        arc.set("order", str(i))
        arc.attrib.update(attrs)
    return root


def bounds_linkbase(bounds, prefix, namespace, concepts):
    schemas = {
        "gen": ("generic", "generic-link"), "variable": ("variable", "variable"),
        "va": ("assertion/value", "value-assertion"), "cf": ("filter/concept", "concept-filter"),
    }
    ns = {key: "http://xbrl.org/2008/" + path for key, (path, _) in schemas.items()}
    require(prefix not in ns and prefix != "xsi", "Reserved formula prefix")
    root = xml.Element(f"{{{NS['link']}}}linkbase", nsmap={**NS, **ns, prefix: namespace})
    root.set("{http://www.w3.org/2001/XMLSchema-instance}schemaLocation", " ".join(
        f"{ns[key]} http://www.xbrl.org/2008/{file}.xsd" for key, (_, file) in schemas.items()))
    role = "http://www.xbrl.org/2008/role/link"
    link(root, "roleRef", "simple", href="http://www.xbrl.org/2008/generic-link.xsd#standard-link-role").set("roleURI", role)
    for kind in ("variable-set", "variable-filter"):
        ref = link(root, "arcroleRef", "simple", href=f"http://www.xbrl.org/2008/variable.xsd#{kind}")
        ref.set("arcroleURI", "http://xbrl.org/arcrole/2008/" + kind)
    available = {f"{prefix}:{row[2]}" for row in concepts if row[3] in NUMERIC and not row[6]}
    for row in bounds:
        concept, low, high = row["concept"], row["minimum"], row["maximum"]
        require(concept in available, f"Expected unique numeric concept: {concept}")
        available.remove(concept)
        require(type(low) in (int, float) and type(high) in (int, float) and low <= high,
                f"Invalid bounds: {concept}")
        network = link(root, f"{{{ns['gen']}}}link", "extended", role=role)
        assertion = link(network, f"{{{ns['va']}}}valueAssertion", "resource", label="check")
        assertion.attrib.update(dict(id="bounds_" + concept.split(":")[1],
                                     aspectModel="dimensional", implicitFiltering="true",
                                     test=f"$value ge {Decimal(str(low)):f} and $value le {Decimal(str(high)):f}"))
        variable = link(network, f"{{{ns['variable']}}}factVariable", "resource", label="fact")
        variable.attrib.update(dict(bindAsSequence="false", nils="false"))
        cf = f"{{{ns['cf']}}}"
        selector = link(network, cf + "conceptName", "resource", label="selector")
        xml.SubElement(xml.SubElement(selector, cf + "concept"), cf + "qname").text = concept
        for tag, kind, start, end, attrs in (
            ("variableArc", "variable-set", "check", "fact", {"name": "value"}),
            ("variableFilterArc", "variable-filter", "fact", "selector", {"cover": "true", "complement": "false"}),
        ):
            arc = link(network, f"{{{ns['variable']}}}{tag}", "arc", to=end, **{"from": start},
                       arcrole="http://xbrl.org/arcrole/2008/" + kind)
            arc.attrib.update(attrs)
    return root


def taxonomy_package(dts, title, concepts, anchors, bounds=()):
    (prefix, entry, namespace), base, files, role = parse_dts(dts, title, bool(anchors))
    arcs = validate_concepts(concepts, prefix)
    schema = xml.Element(f"{{{NS['xs']}}}schema", targetNamespace=namespace,
                         nsmap={**NS, prefix: namespace, base[0]: base[2]})
    info = add(add(schema, "xs:annotation"), "xs:appinfo")
    role_type = add(info, "link:roleType", id="role", roleURI=role)
    add(role_type, "link:definition").text = title
    for kind, filename in files.items():
        if kind != "label":
            add(role_type, "link:usedOn").text = f"link:{kind}Link"
        link(info, "linkbaseRef", "simple", href=filename, role=ROLE + kind + "LinkbaseRef",
             arcrole="http://www.w3.org/1999/xlink/properties/linkbase")
    if anchors:
        arc_type = add(info, "link:arcroleType", id="wider-narrower", arcroleURI=WIDER, cyclesAllowed="undirected")
        add(arc_type, "link:usedOn").text = "link:definitionArc"
    add(schema, "xs:import", namespace=NS["xbrli"], schemaLocation="http://www.xbrl.org/2003/xbrl-instance-2003-12-31.xsd")
    add(schema, "xs:import", namespace=base[2], schemaLocation=base[1])
    locations = {}
    for _, _, name, dtype, group, period, abstract, *_ in concepts:
        fragment = f"{prefix}_{name}"
        element = add(schema, "xs:element", id=fragment, name=name, type=dtype, substitutionGroup=group,
                      nillable="true", abstract=str(abstract).lower())
        element.set(f"{{{NS['xbrli']}}}periodType", period)
        locations[f"{prefix}:{name}"] = entry + "#" + fragment
    if anchors:
        arcs["definition"] = add_anchors(anchors, *base, locations)

    url = namespace.rstrip("/") + "/"
    catalog = xml.Element(f"{{{CAT}}}catalog", nsmap={None: CAT})
    xml.SubElement(catalog, f"{{{CAT}}}rewriteURI", uriStartString=url, rewritePrefix="../taxonomy/")
    package = xml.Element(f"{{{TP}}}taxonomyPackage", {LANG: "de"}, nsmap={"tp": TP})
    xml.SubElement(package, f"{{{TP}}}identifier").text = namespace
    xml.SubElement(package, f"{{{TP}}}name").text = title
    point = xml.SubElement(xml.SubElement(package, f"{{{TP}}}entryPoints"), f"{{{TP}}}entryPoint")
    xml.SubElement(point, f"{{{TP}}}name").text = title
    xml.SubElement(point, f"{{{TP}}}entryPointDocument", href=url + entry)
    documents = {"META-INF/catalog.xml": catalog, "META-INF/taxonomyPackage.xml": package, "taxonomy/" + entry: schema}
    if bounds:
        filename = Path(entry).stem + "_for.xml"
        require(filename.lower() not in {f.lower() for f in files.values()}, "Duplicate formula filename")
        link(info, "linkbaseRef", "simple", href=filename, arcrole="http://www.w3.org/1999/xlink/properties/linkbase")
        documents["taxonomy/" + filename] = bounds_linkbase(bounds, prefix, namespace, concepts)
    for kind, filename in files.items():
        documents["taxonomy/" + filename] = linkbase(kind, arcs[kind], locations, entry, role)
    buffer = BytesIO()
    with ZipFile(buffer, "w", ZIP_DEFLATED) as archive:
        for name, root in documents.items():
            archive.writestr("extension/" + name, xml.tostring(root, encoding="utf-8", xml_declaration=True, pretty_print=True))
    return buffer.getvalue()
