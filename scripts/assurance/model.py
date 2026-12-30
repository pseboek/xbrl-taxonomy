"""Extract normalized facts and DTS metadata while the Arelle session is open."""

from decimal import Decimal
from collections import Counter, defaultdict

from arelle.ModelValue import QName
from arelle.ModelInstanceObject import ModelInlineFact
from arelle import XbrlConst
from arelle.ValidateXbrlCalcs import rangeValue
from arelle.ValidateDuplicateFacts import getDuplicateFactSets
from arelle.ValidateXbrlDimensions import isFactDimensionallyValid
from arelle.XmlValidateConst import VALID


def value_text(value):
    if isinstance(value, QName):
        return value.clarkNotation
    if isinstance(value, (list, set, tuple)):
        return " ".join(sorted(value_text(v) for v in value))
    if isinstance(value, Decimal):
        return format(value, "f")
    return str(value)


def period(ctx):
    if ctx.isForeverPeriod:
        return "forever"
    if ctx.isInstantPeriod:
        return ctx.instantDatetime.isoformat()
    return f"{ctx.startDatetime.isoformat()}/{ctx.endDatetime.isoformat()}"


def dimensions(ctx):
    return {q.clarkNotation: dim.memberQname.clarkNotation if dim.isExplicit else dim.typedMember.stringValue
            for q, dim in sorted(ctx.qnameDims.items(), key=lambda item: item[0].clarkNotation)}


def typed_members(ctx, source, count):
    for axis, dim in ctx.qnameDims.items():
        if dim.isExplicit:
            continue
        member = dim.typedMember
        yield dict(source=source, axis=axis.clarkNotation, domain=member.tag,
                   value=member.stringValue, context=ctx.id, entity=ctx.entityIdentifier,
                   period=period(ctx), line=member.sourceline, count=count)


def surroundings(fact):
    parent = fact.getparent()
    previous = fact.getprevious()
    before = previous.tail if previous is not None else parent.text
    element = parent.tag.rsplit("}", 1)[-1]
    if not (before or "").strip() and element == "td" and parent.getprevious() is not None:
        before = "".join(parent.getprevious().itertext())
    return dict(document=fact.modelDocument.basename, element=element,
                before=(before or "").strip()[-140:], after=(fact.tail or "").strip()[:140])


def unit_text(unit):
    if unit is None:
        return ""
    return " / ".join(" × ".join(sorted(q.clarkNotation for q in side)) for side in unit.measures if side)


def reconcile(rows):
    groups = defaultdict(lambda: defaultdict(list))
    for r in rows:
        if r["source"] not in ("XBRL", "iXBRL"):
            continue
        aspects = (r["concept"], tuple(r["entity"]), r["period"], tuple(sorted(r["dimensions"].items())),
                   r["unit"], r["language"].lower())
        groups[aspects][r["source"]].append(r)
    results = []
    for aspects, sources in groups.items():
        def values(source):
            return Counter((r["nil"], Decimal(r["value"]) if r["numeric"] and r["valid"] and not r["nil"]
                            else r["value"], r["decimals"]) for r in sources[source])
        left, right = values("XBRL"), values("iXBRL")
        if not all(r["valid"] for group in sources.values() for r in group):
            status = "Prüfen · ungültiger Wert"
        elif not left or not right:
            status = "Fehlt in " + ("XBRL" if not left else "iXBRL")
        elif set(left) != set(right):
            status = "Abweichung Wert/Genauigkeit"
        else:
            status = "Identisch" if left == right else "Abweichung Anzahl"
        results.append(dict(status=status, concept=aspects[0], aspects=aspects[1:],
                            **{k: [dict(value=r["value"], line=r["line"], decimals=r["decimals"], nil=r["nil"])
                                   for r in sources[k]] for k in ("XBRL", "iXBRL")}))
    return results


def fact_row(fact, source, number):
    ctx = fact.context
    valid = fact.xValid >= VALID
    return dict(source=source, number=number, id=fact.id or "", line=fact.sourceline,
                concept=fact.qname.clarkNotation, label=fact.concept.label(lang="en") if fact.concept is not None else "",
                context=fact.contextID, entity=list(ctx.entityIdentifier) if ctx is not None else [],
                period=period(ctx) if ctx is not None else "", dimensions=dimensions(ctx) if ctx is not None else {},
                unit=unit_text(fact.unit), language=fact.xmlLang or "", decimals=fact.decimals,
                numeric=fact.isNumeric, nil=fact.isNil, valid=valid,
                value=None if fact.isNil else value_text(fact.xValue) if valid else fact.textValue)


def calculations(model, source, facts):
    groups = defaultdict(list)
    for arcrole in XbrlConst.summationItems:
        for arc in model.relationshipSet(arcrole).modelRelationships:
            groups[arcrole, arc.linkrole, arc.fromModelObject.qname].append(arc)
    usable = defaultdict(list)
    for f in facts:
        if f.isNumeric and not f.isNil and f.xValid >= VALID and f.unit is not None and f.context is not None:
            usable[f.qname].append(f)
    for (arcrole, role, total), arcs in groups.items():
        for fact in usable.get(total) or [None]:
            parts, missing = [], []
            low = high = Decimal(0)
            if fact is not None:
                for arc in arcs:
                    child = arc.toModelObject.qname
                    matches = [f for f in usable[child] if f.context.isEqualTo(fact.context) and f.unit.isEqualTo(fact.unit)]
                    bounds = {rangeValue(f)[:2] for f in matches}
                    if len(bounds) != 1:
                        missing.append(child.clarkNotation)
                        continue
                    weight = Decimal(str(arc.weight))
                    minimum, maximum = sorted(x * weight for x in bounds.pop())
                    low += minimum
                    high += maximum
                    parts.append(dict(name=child.clarkNotation, weight=str(weight), value=str(matches[0].xValue)))
            status = "Keine Summe berichtet" if fact is None else "Prüfen · fehlend/mehrdeutig"
            if fact is not None and not missing:
                a, b = rangeValue(fact)[:2]
                status = "Intervalle überlappen" if low <= b and high >= a else "Abweichung"
            yield dict(source=source, status=status, concept=total.clarkNotation,
                       context=fact.contextID if fact is not None else None,
                       value=str(fact.xValue) if fact is not None else None,
                       interval=[str(low), str(high)] if parts and not missing else None,
                       components=parts, missing=missing, role=role, arcrole=arcrole)


def anchors(model, namespaces, facts):
    used = Counter(f.qname for f in facts)
    links = defaultdict(list)
    for rel in model.relationshipSet(XbrlConst.widerNarrower).modelRelationships:
        wider, narrower = rel.fromModelObject.qname, rel.toModelObject.qname
        links[wider].append(("enger", narrower.clarkNotation, rel.linkrole))
        links[narrower].append(("weiter", wider.clarkNotation, rel.linkrole))
    for name, concept in model.qnameConcepts.items():
        if name.namespaceURI in namespaces and concept.isItem:
            yield dict(status="Verknüpft" if links[name] else "Prüfen · ohne direkten Anchor",
                       concept=name.clarkNotation, count=used[name], abstract=concept.isAbstract,
                       anchors=links[name])


def statements(model):
    for role in sorted(model.relationshipSet(XbrlConst.parentChild).linkRoleUris):
        tree = model.relationshipSet(XbrlConst.parentChild, role)
        definitions = model.roleTypes.get(role, [])
        title = definitions[0].definition if definitions else role
        pending = [(node, ()) for node in reversed(tree.rootConcepts)]
        while pending:
            concept, parents = pending.pop()
            if concept.qname in parents:
                continue
            for f in sorted(model.factsByQname.get(concept.qname, []), key=lambda item: item.objectIndex):
                if f.context is not None:
                    yield dict(status=title or role, depth=len(parents), label=concept.label(lang="en"),
                               concept=concept.qname.clarkNotation, period=period(f.context),
                               value=None if f.isNil else f.value, unit=unit_text(f.unit),
                               dimensions=dimensions(f.context), path=[p.clarkNotation for p in parents], role=role)
            for arc in reversed(tree.fromModelObject(concept)):
                pending.append((arc.toModelObject, (*parents, concept.qname)))


def extract(model, source, result, extensions):
    facts = list(model.factsInInstance)
    facts.sort(key=lambda f: f.objectIndex)
    if source == "ESEF":
        if result["statements"] is None:
            result["statements"] = []
        result["statements"].extend(statements(model))
    if source == "ESEF" and extensions:
        if result["anchors"] is None:
            result["anchors"] = []
        result["anchors"].extend(anchors(model, extensions, facts))
    rows = [fact_row(f, source, n) for n, f in enumerate(facts, 1)]
    result["facts"].extend(rows)
    result["calculations"].extend(calculations(model, source, facts))
    contexts = Counter(f.contextID for f in facts)
    units = Counter(f.unitID for f in facts)
    for key, ctx in model.contexts.items():
        result["typed"].extend(typed_members(ctx, source, contexts[key]))
        result["contexts"].append(dict(source=source, context=key, count=contexts[key], entity=ctx.entityIdentifier,
                                       period=period(ctx), dimensions=dimensions(ctx), line=ctx.sourceline))
    for key, unit in model.units.items():
        result["units"].append(dict(source=source, unit=key, count=units[key], measures=unit_text(unit),
                                    line=unit.sourceline))
    for fact, row in zip(facts, rows, strict=True):
        if isinstance(fact, ModelInlineFact):
            hidden = any(a.tag in (f"{{{ns}}}hidden" for ns in XbrlConst.ixbrlAll)
                         for a in fact.iterancestors())
            attrs = {k: fact.get(k) for k in ("format", "sign", "scale", "continuedAt", "escape") if fact.get(k)}
            status = ("ERROR · ungültig" if not row["valid"] else "Hidden" if hidden else
                      "Nil" if fact.isNil else "Transformation" if attrs else "Direkt")
            result["tagging"].append(dict(status=status, source=source, concept=row["concept"],
                                          raw=fact.rawValue, value=row["value"], attributes=attrs,
                                          hidden=hidden, language=row["language"], decimals=row["decimals"],
                                          line=row["line"], id=row["id"], number=row["number"],
                                          context=row["context"], unit=row["unit"], **surroundings(fact)))
        state = "Nicht geprüft"
        if model.hasXDT and fact.context is not None and fact.concept is not None and fact.isItem:
            state = "Zulässig" if isFactDimensionallyValid(model, fact) else "ERROR · unzulässig"
        result["dimensions"].append(dict(status=state, source=source, concept=row["concept"],
                                         context=row["context"], dimensions=row["dimensions"],
                                         count=len(row["dimensions"]), line=row["line"]))
    by_id = {f.objectIndex: r for f, r in zip(facts, rows, strict=True)}
    for group in getDuplicateFactSets(facts, includeSingles=False):
        items = [by_id[f.objectIndex] for f in group.facts]
        status = "Identisch" if group.areAllComplete else "Konsistent" if group.areAllConsistent else "Konflikt"
        result["duplicates"].append(dict(status=status, source=source, concept=items[0]["concept"],
                                         count=len(items), values=[r["value"] for r in items],
                                         lines=[r["line"] for r in items], contexts=[r["context"] for r in items],
                                         decimals=[r["decimals"] for r in items]))
    result["documents"].extend(dict(source=source, uri=uri, namespace=doc.targetNamespace,
                                    references=len(doc.referencesDocument))
                               for uri, doc in sorted(model.urlDocs.items()))
    result["models"].append(dict(source=source, facts=len(rows), contexts=len(model.contexts),
                                 units=len(model.units), concepts=len(model.qnameConcepts),
                                 documents=len(model.urlDocs), roles=len(model.roleTypes)))
