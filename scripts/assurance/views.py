"""Derived report rows, independent of the active Arelle session."""

from collections import Counter, defaultdict
from decimal import Decimal


def waterfall(calculations):
    for row in calculations:
        steps = []
        total = Decimal(0)
        for part in row["components"]:
            change = Decimal(part["weight"]) * Decimal(part["value"])
            steps.append(dict(**part, start=str(total), change=str(change), end=str(total + change)))
            total += change
        yield {**row, "components": steps, "subtotal": str(total) if steps else None}


def language_comparison(facts):
    groups = defaultdict(lambda: {"DE": [], "EN": []})
    for row in facts:
        if row["source"] not in ("iXBRL", "EN"):
            continue
        key = (row["concept"], tuple(row["entity"]), row["period"],
               tuple(sorted(row["dimensions"].items())), row["unit"])
        side = "DE" if row["source"] == "iXBRL" else "EN"
        groups[key][side].append({k: row[k] for k in (
            "language", "value", "numeric", "valid", "nil", "decimals", "context", "line")})

    def signature(rows):
        return Counter((r["nil"], r["decimals"], r["numeric"],
                        Decimal(r["value"]) if r["numeric"] and not r["nil"] else r["value"])
                       for r in rows)

    for (concept, entity, period, dims, unit), sides in groups.items():
        de, en = sides["DE"], sides["EN"]
        all_rows = de + en
        differences = []
        delta = None
        if not de or not en:
            differences.append("Fehlt in " + ("DE" if not de else "EN"))
        elif not all(r["valid"] for r in all_rows):
            differences.append("Prüfen · ungültiger Wert")
        else:
            left, right = signature(de), signature(en)
            if len(de) == len(en) == 1 and all(r["numeric"] and not r["nil"] for r in all_rows):
                delta = str(Decimal(en[0]["value"]) - Decimal(de[0]["value"]))
            if set(left) != set(right):
                differences.append("Abweichung Wert/Nil/Genauigkeit" if any(r["numeric"] for r in all_rows)
                                   else "Text/Wert verschieden")
            if len(de) != len(en) or (set(left) == set(right) and left != right):
                differences.append("Abweichung Anzahl")
        for side, rows in sides.items():
            if any(r["language"] and r["language"].split("-")[0].upper() != side for r in rows):
                differences.append("Prüfen · xml:lang " + side)
        yield dict(status=" · ".join(differences) or "Identisch", concept=concept, entity=entity,
                   period=period, dimensions=dict(dims), unit=unit, differences=differences, delta=delta, **sides)
