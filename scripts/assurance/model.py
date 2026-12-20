"""Extract normalized facts and DTS metadata while the Arelle session is open."""

from decimal import Decimal

from arelle.ModelValue import QName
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
    result["documents"].extend(dict(source=source, uri=uri, namespace=doc.targetNamespace,
                                    references=len(doc.referencesDocument))
                               for uri, doc in sorted(model.urlDocs.items()))
    result["models"].append(dict(source=source, facts=len(rows), contexts=len(model.contexts),
                                 units=len(model.units), concepts=len(model.qnameConcepts),
                                 documents=len(model.urlDocs), roles=len(model.roleTypes)))
