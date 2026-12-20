"""Internal plausibility rules, separate from Arelle and regulatory findings."""

from collections import defaultdict
from decimal import Decimal

from arelle.ValidateXbrlCalcs import rangeValue


def esrs(date, name):
    return f"{{https://xbrl.efrag.org/taxonomy/esrs/{date}}}{name}"


def by_concept(facts, source="XBRL"):
    index = defaultdict(list)
    for r in facts:
        if r["source"] == source:
            index[r["concept"]].append(r)
    return index


def aspects(r):
    return r["entity"], r["period"], r["dimensions"], r["unit"]


def cross_report(pairs, facts, date):
    financial = by_concept(facts, "ESEF")
    sustainability = by_concept(facts)
    for pair in pairs:
        left = sustainability[esrs(date, pair["esrs"])]
        right = financial[pair["ifrs"]]
        tolerance = Decimal(str(pair.get("tolerance", 0)))
        if tolerance < 0:
            raise ValueError("Negative Überleitungstoleranz")
        for row in left or [None]:
            matches = [f for f in right if row and aspects(row) == aspects(f)]
            difference = None
            if not left or not right:
                status = "Nicht geprüft · Fact fehlt"
            elif len(matches) != 1:
                status = "Prüfen · Abgrenzung/Mehrdeutigkeit"
            elif not all(f["numeric"] and f["valid"] and not f["nil"] for f in (row, matches[0])):
                status = "Nicht prüfbar"
            else:
                delta = Decimal(row["value"]) - Decimal(matches[0]["value"])
                difference = str(delta)
                status = "Innerhalb Toleranz" if abs(delta) <= tolerance else "Abweichung · Überleitung prüfen"
            yield dict(status=status, pair=pair, difference=difference,
                       esrs=[row["value"], aspects(row)] if row else None,
                       ifrs=[[f["value"], aspects(f)] for f in matches or right])


def article8(entries):
    for entry in entries:
        if entry["kpi"] not in ("Turnover", "CapEx", "OpEx"):
            raise ValueError("Erwartet: Turnover, CapEx oder OpEx")
        total = Decimal(str(entry["total"]))
        amounts = {key: Decimal(0) for key in ("aligned", "eligibleOnly", "other")}
        warnings = []
        for activity in entry["activities"]:
            category = activity["category"]
            amount = Decimal(str(activity["amount"]))
            amounts[category] += amount
            if amount < 0:
                warnings.append("Negativer Betrag")
            if category == "aligned" and not (activity.get("dnsh") is True and activity.get("safeguards") is True):
                warnings.append("DNSH oder Mindestschutz prüfen: " + activity["nace"])
        difference = total - sum(amounts.values())
        if difference or total <= 0:
            warnings.append("Summe oder Nenner prüfen")
        yield dict(status="WARN" if warnings else "Rechnerisch konsistent", kpi=entry["kpi"],
                   currency=entry["currency"], total=str(total), difference=str(difference),
                   shares={k: round(float(100 * v / total), 2) for k, v in amounts.items()} if total > 0 else {},
                   warnings=warnings, activities=entry["activities"])


def materiality(topics, matrix):
    for item in topics:
        if not all(0 <= item[k] <= 5 for k in ("impact", "financial")):
            raise ValueError("Wesentlichkeitswerte müssen zwischen 0 und 5 liegen")
        linked = [r for r in matrix if r["standard"] == item["standard"]]
        yield dict(status=item["standard"], topic=item["topic"], impact=item["impact"], financial=item["financial"],
                   owner=item["owner"], iro=item["iro"], count=len(linked),
                   disclosures=[(r["requirement"], r["concept"], r["status"]) for r in linked])


def disclosures(plan, facts, date):
    index = by_concept(facts)
    for item in plan:
        name = esrs(date, item["concept"])
        rows = index[name]
        decision = item["decision"]
        if decision not in ("anwendbar", "nicht anwendbar", "nicht wesentlich", "Übergang", "freiwillig", "offen"):
            raise ValueError(f"Unbekannte Anwendbarkeit: {decision}")
        if decision != "anwendbar":
            status = decision
        elif not rows:
            status = "Fehlt"
        elif any(not r["valid"] for r in rows):
            status = "Prüfen · Wert ungültig"
        elif all(r["nil"] for r in rows):
            status = "Prüfen · nur nil"
        else:
            status = "Wert vorhanden"
        yield dict(status=status, standard=item["standard"], requirement=item["requirement"],
                   paragraph=item["paragraph"], decision=decision, concept=name, count=len(rows),
                   contexts=[r["context"] for r in rows], reason=item.get("reason"))


def evaluate(rule, fact, index, date):
    if not fact["valid"] or fact["nil"] or not fact["numeric"]:
        return "Nicht prüfbar"
    value = Decimal(fact["value"])
    if not value.is_finite():
        return "Nicht prüfbar"
    if rule["operator"] == "minimum":
        ok = value >= Decimal(str(rule["limit"]))
    elif rule["operator"] == "sum":
        if not rule["parts"] or len(set(rule["parts"])) != len(rule["parts"]):
            raise ValueError(f"Ungültige Komponenten: {rule['id']}")
        low = high = Decimal(0)
        for part in rule["parts"]:
            candidates = [r for r in index[esrs(date, part)] if aspects(r) == aspects(fact)]
            if len(candidates) != 1 or not candidates[0]["valid"] or candidates[0]["nil"] or not candidates[0]["numeric"]:
                return "Nicht prüfbar · Komponenten"
            operand = candidates[0]
            a, b = rangeValue(Decimal(operand["value"]), operand["decimals"])[:2]
            low += a
            high += b
        a, b = rangeValue(value, fact["decimals"])[:2]
        ok = a <= high and b >= low
    else:
        raise ValueError(f"Unbekannter Operator: {rule['operator']}")
    return "OK" if ok else "WARN · Plausibilität"


def business_rules(config, facts, date):
    index = by_concept(facts)
    for rule in config["rules"]:
        if rule["date"] != date:
            continue
        rows = index[esrs(date, rule["concept"])]
        for row in rows or [None]:
            status = evaluate(rule, row, index, date) if row else "Nicht geprüft · Fact fehlt"
            yield dict(status=status, rule=rule["id"], concept=rule["concept"], version=config["version"],
                       context=row["context"] if row else None, value=row["value"] if row else None,
                       configuration=rule)
