"""Extract normalized facts and DTS metadata while the Arelle session is open."""

from decimal import Decimal
from collections import Counter, defaultdict

from arelle.ModelValue import QName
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


def extract(model, source, result):
    facts = list(model.factsInInstance)
    facts.sort(key=lambda f: f.objectIndex)
    rows = [fact_row(f, source, n) for n, f in enumerate(facts, 1)]
    result["facts"].extend(rows)
    for fact, row in zip(facts, rows, strict=True):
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
