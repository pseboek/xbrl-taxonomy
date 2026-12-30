# Kapitel 5: Code- & Konfigurations-Kompendium (Python, XML, Excel & JSON)

Dieses Kompendium bündelt sämtliche ausführlichen Code-Beispiele, XML-Templates, Konfigurationsdateien und CLI-Befehle aus dem gesamten Verlauf.

---

## 1. Excel-zu-iXBRL-Generator in Python (`pandas` & `lxml`)

Dieses Lehrbeispiel liest eine Excel-Tabelle (`csrd_daten_2026.xlsx` mit den Spalten `konzept`, `typ`, `wert`, `einheit`, `start`, `ende`, `dimension`, `member`) ein. Es unterstützt nur Zeiträume mit Start und Ende sowie höchstens eine explizite Dimension. Konzeptnamen ohne Präfix, Einheiten als deklarierte QNames und Zahlen mit Dezimalpunkt angeben. Das Ergebnis muss separat validiert werden. Für Excel werden zusätzlich `pandas` und `openpyxl` benötigt.

```python
import pandas as pd
from lxml import etree

# 1. Namespaces nach iXBRL 1.1 & EFRAG-Vorgaben definieren
NSMAP = {
    None: "http://www.w3.org/1999/xhtml",
    "ix": "http://www.xbrl.org/2013/inlineXBRL",
    "ixt": "http://www.xbrl.org/inlineXBRL/transformation/2022-02-16",
    "xbrli": "http://www.xbrl.org/2003/instance",
    "xbrldi": "http://xbrl.org/2006/xbrldi",
    "link": "http://www.xbrl.org/2003/linkbase",
    "xlink": "http://www.w3.org/1999/xlink",
    "utr": "http://www.xbrl.org/2009/utr",
    "iso4217": "http://www.xbrl.org/2003/iso4217",
    "esrs": "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30"
}

def qname(prefix, local):
    return f"{{{NSMAP[prefix]}}}{local}"

# 2. Excel-Daten laden
df = pd.read_excel("csrd_daten_2026.xlsx").fillna("")

# 3. XHTML-Grundgerüst aufbauen
html = etree.Element("html", nsmap=NSMAP)
html.set("{http://www.w3.org/XML/1998/namespace}lang", "de")

head = etree.SubElement(html, "head")
etree.SubElement(head, "title").text = "Automatisierter CSRD-Bericht 2026"

body = etree.SubElement(html, "body")
hidden_div = etree.SubElement(body, "div", style="display:none;")
ix_header = etree.SubElement(hidden_div, qname("ix", "header"))

# Schema-Referenz setzen
ix_refs = etree.SubElement(ix_header, qname("ix", "references"))
schema_ref = etree.SubElement(ix_refs, qname("link", "schemaRef"))
schema_ref.set(qname("xlink", "type"), "simple")
schema_ref.set(qname("xlink", "href"), "https://xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd")

ix_resources = etree.SubElement(ix_header, qname("ix", "resources"))

# 4. Hilfsfunktionen für Contexts & Units (vermeidet Duplikate)
contexts_cache = {}
units_cache = {}
LEI = "529900T8BM49AURSDO55"

def get_or_create_context(start, end, dim, member):
    key = (start, end, dim, member)
    if key in contexts_cache:
        return contexts_cache[key]
    
    ctx_id = f"ctx_{len(contexts_cache) + 1}"
    ctx = etree.SubElement(ix_resources, qname("xbrli", "context"), id=ctx_id)
    
    entity = etree.SubElement(ctx, qname("xbrli", "entity"))
    ident = etree.SubElement(entity, qname("xbrli", "identifier"), scheme="http://standards.iso.org/iso/17442")
    ident.text = LEI
    
    period = etree.SubElement(ctx, qname("xbrli", "period"))
    etree.SubElement(period, qname("xbrli", "startDate")).text = str(start)[:10]
    etree.SubElement(period, qname("xbrli", "endDate")).text = str(end)[:10]
    if bool(dim) != bool(member):
        raise ValueError("Achse und Member gemeinsam angeben")
    if dim:
        scenario = etree.SubElement(ctx, qname("xbrli", "scenario"))
        etree.SubElement(scenario, qname("xbrldi", "explicitMember"), dimension=dim).text = member
    
    contexts_cache[key] = ctx_id
    return ctx_id

def get_or_create_unit(measure):
    if measure in units_cache:
        return units_cache[measure]
    
    unit_id = f"u_{len(units_cache) + 1}"
    unit = etree.SubElement(ix_resources, qname("xbrli", "unit"), id=unit_id)
    etree.SubElement(unit, qname("xbrli", "measure")).text = measure
    
    units_cache[measure] = unit_id
    return unit_id

# 5. Sichtbare Berichtstabelle aus Excel-Zeilen generieren
etree.SubElement(body, "h1").text = "Nachhaltigkeitskennzahlen 2026"
table = etree.SubElement(body, "table", border="1", style="border-collapse: collapse; width: 100%;")

for _, row in df.iterrows():
    tr = etree.SubElement(table, "tr")
    etree.SubElement(tr, "td").text = row["konzept"]
    td_val = etree.SubElement(tr, "td")
    
    ctx_id = get_or_create_context(row["start"], row["ende"], row["dimension"], row["member"])
    konzept_qname = f"esrs:{row['konzept']}"
    
    if row["typ"] == "numeric":
        unit_id = get_or_create_unit(row["einheit"])
        tag = etree.SubElement(
            td_val, qname("ix", "nonFraction"),
            name=konzept_qname,
            contextRef=ctx_id,
            unitRef=unit_id,
            decimals="0",
            format="ixt:num-dot-decimal"
        )
        tag.text = str(row["wert"])
    else:
        tag = etree.SubElement(
            td_val, qname("ix", "nonNumeric"),
            name=konzept_qname,
            contextRef=ctx_id,
            escape="true"
        )
        tag.text = str(row["wert"])

# 6. XHTML für die anschließende Prüfung speichern
tree = etree.ElementTree(html)
tree.write("output_csrd.xhtml", encoding="UTF-8", xml_declaration=True, pretty_print=True)
```

---

## 2. Arelle als Python-Bibliothek (`arelle-release`)

Nach dem Strict-Lauf im Projektstamm: den Draft-Beispielbericht offline mit der Session-API prüfen und seine Fakten mit den projektspezifischen Assurance-Hilfsfunktionen auslesen. Das ist keine ESEF-Prüfung. Für ein separates ESEF-Filing siehe [Assurance](../../README.md#assurance-mit-arelle).

```python
import sys
from argparse import Namespace
from pathlib import Path

sys.path.insert(0, str(Path("scripts/assurance").resolve()))
from run import empty_result, validate

result = empty_result("2026-08-30")
path = Path("output/2026-08-30/report-ixbrl.xhtml")
validate(path, "iXBRL", Namespace(package=[], extension=[]), result)
for finding in result["findings"]:
    print(finding["level"], finding["code"], finding["message"])
for fact in result["facts"]:
    print(fact["concept"], fact["value"], fact["period"], fact["dimensions"])
```

---

## 3. XML-Versioning-Report (`--diff`) auswerten

Parst einen mit `arelleCmdLine.exe --diff=... --report=vergleich.xml` erzeugten XBRL Versioning Report und exportiert entfallene, neue und geänderte Konzepte in eine Excel-Migrationsliste:

```python
import pandas as pd
from lxml import etree

tree = etree.parse(r"C:\CSRD\Output\vergleich_set1_vs_draft2026.xml")
root = tree.getroot()

ns = {
    "ver": "http://xbrl.org/2010/versioning-base",
    "vercb": "http://xbrl.org/2010/versioning-concept-basic",
    "verce": "http://xbrl.org/2010/versioning-concept-extended"
}

aenderungen = []

for item in root.xpath("//vercb:conceptDelete", namespaces=ns):
    from_concept = item.find("vercb:fromConcept", namespaces=ns)
    if from_concept is not None:
        aenderungen.append({"Status": "Entfallen", "Altes_Konzept": from_concept.get("name"), "Neues_Konzept": "-"})

for item in root.xpath("//vercb:conceptAdd", namespaces=ns):
    to_concept = item.find("vercb:toConcept", namespaces=ns)
    if to_concept is not None:
        aenderungen.append({"Status": "Neu hinzugefügt", "Altes_Konzept": "-", "Neues_Konzept": to_concept.get("name")})

for item in root.xpath("//verce:conceptDetailsChange", namespaces=ns):
    from_c = item.find("verce:fromConcept", namespaces=ns)
    to_c = item.find("verce:toConcept", namespaces=ns)
    aenderungen.append({
        "Status": "Details geändert",
        "Altes_Konzept": from_c.get("name") if from_c is not None else "-",
        "Neues_Konzept": to_c.get("name") if to_c is not None else "-"
    })

pd.DataFrame(aenderungen).to_excel(r"C:\CSRD\Output\ESRS_Migrationsliste_2024_zu_2026.xlsx", index=False)
```

---

## 4. Arelle REST-Webserver per Python (`requests`) ansteuern

Voraussetzung: Server läuft lokal via `arelleCmdLine.exe --packages="Draft_2026.zip" --workOffline --webserver=127.0.0.1:8080`.

```python
import requests

url = "http://127.0.0.1:8080/rest/xbrl/validation"
params = {
    "validate": "true",
    "utr": "true",
    "workOffline": "true",
    "validateDuplicateFacts": "inconsistent",
    "taxonomyLang": "de",
    "media": "json"
}

with open(r"C:\CSRD\Berichte\529900T8BM49AURSDO55-2026-12-31-de.xhtml", "rb") as f:
    files = {"file": ("bericht_2026.xhtml", f, "application/xhtml+xml")}
    response = requests.post(url, params=params, files=files)

ergebnis = response.json()
fehler = [
    msg for msg in ergebnis.get("log", [])
    if msg.get("level") in ("error", "assertion-not-satisfied", "inconsistency")
]

print(f"Gefundene Fehler: {len(fehler)}")
for err in fehler:
    print(f" - [{err.get('code')}] {err.get('message', {}).get('text')}")
```

---

## 5. XML-Bausteine für Extensions, Anchoring, Calculations & Formulas

### A. Extension-Schema (`beispiel-2026-12-31.xsd`)
```xml
<?xml version="1.0" encoding="UTF-8"?>
<xs:schema xmlns:xs="http://www.w3.org/2001/XMLSchema"
           xmlns:xbrli="http://www.xbrl.org/2003/instance"
           xmlns:link="http://www.xbrl.org/2003/linkbase"
           xmlns:xlink="http://www.w3.org/1999/xlink"
           xmlns:mycomp="http://www.beispiel-ag.de/xbrl/2026-12-31"
           targetNamespace="http://www.beispiel-ag.de/xbrl/2026-12-31"
           elementFormDefault="qualified">

  <xs:import namespace="http://www.xbrl.org/2003/instance"
             schemaLocation="http://www.xbrl.org/2003/xbrl-instance-2003-12-31.xsd" />
  <xs:import namespace="https://xbrl.ifrs.org/taxonomy/2026-03-27/full_ifrs"
             schemaLocation="https://xbrl.ifrs.org/taxonomy/2026-03-27/full_ifrs/full_ifrs-cor_2026-03-27.xsd" />

  <xs:element id="mycomp_GoodwillAndOtherIntangibleAssets"
              name="GoodwillAndOtherIntangibleAssets"
              type="xbrli:monetaryItemType"
              substitutionGroup="xbrli:item"
              xbrli:periodType="instant"
              xbrli:balance="debit"
              nillable="true" />
</xs:schema>
```

### B. Anchoring in der Definition Linkbase (`*_def.xml`)
```xml
<link:definitionLink xlink:type="extended" 
                     xlink:role="http://www.esma.europa.eu/xbrl/role/cor/esef_role-999999">
  <link:loc xlink:type="locator" xlink:href="beispiel-2026-12-31.xsd#mycomp_GoodwillAndOtherIntangibleAssets" xlink:label="loc_Ext" />
  <link:loc xlink:type="locator" xlink:href="https://xbrl.ifrs.org/taxonomy/2026-03-27/full_ifrs/full_ifrs-cor_2026-03-27.xsd#ifrs-full_Goodwill" xlink:label="loc_Goodwill" />
  <link:loc xlink:type="locator" xlink:href="https://xbrl.ifrs.org/taxonomy/2026-03-27/full_ifrs/full_ifrs-cor_2026-03-27.xsd#ifrs-full_IntangibleAssetsOtherThanGoodwill" xlink:label="loc_Intangibles" />

  <link:definitionArc xlink:type="arc" xlink:arcrole="http://www.esma.europa.eu/xbrl/esef/arcrole/wider-narrower" xlink:from="loc_Ext" xlink:to="loc_Goodwill" order="1.0" />
  <link:definitionArc xlink:type="arc" xlink:arcrole="http://www.esma.europa.eu/xbrl/esef/arcrole/wider-narrower" xlink:from="loc_Ext" xlink:to="loc_Intangibles" order="2.0" />
</link:definitionLink>
```

### C. Value Assertion für Anlagenspiegel in der Formula Linkbase (`*_for.xml`)
```xml
<generic:link xlink:type="extended" xlink:role="http://www.xbrl.org/2003/role/link">
  <va:valueAssertion xlink:type="resource" xlink:label="assertion_Anlagenspiegel"
                     id="VA_Anlagenspiegel_RollForward" aspectModel="dimensional" implicitFiltering="true"
                     test="$endbestand = $anfangsbestand + $zugaenge - $abgaenge" />

  <variable:factVariable xlink:type="resource" xlink:label="var_Endbestand" bindAsSequence="false" />
  <variable:factVariable xlink:type="resource" xlink:label="var_Anfangsbestand" bindAsSequence="false" />
  <variable:factVariable xlink:type="resource" xlink:label="var_Zugaenge" bindAsSequence="false" fallbackValue="0" />
  <variable:factVariable xlink:type="resource" xlink:label="var_Abgaenge" bindAsSequence="false" fallbackValue="0" />

  <variable:variableArc xlink:type="arc" xlink:arcrole="http://xbrl.org/arcrole/2008/variable-set" xlink:from="assertion_Anlagenspiegel" xlink:to="var_Endbestand" name="endbestand" />
  <variable:variableArc xlink:type="arc" xlink:arcrole="http://xbrl.org/arcrole/2008/variable-set" xlink:from="assertion_Anlagenspiegel" xlink:to="var_Anfangsbestand" name="anfangsbestand" />
  <variable:variableArc xlink:type="arc" xlink:arcrole="http://xbrl.org/arcrole/2008/variable-set" xlink:from="assertion_Anlagenspiegel" xlink:to="var_Zugaenge" name="zugaenge" />
  <variable:variableArc xlink:type="arc" xlink:arcrole="http://xbrl.org/arcrole/2008/variable-set" xlink:from="assertion_Anlagenspiegel" xlink:to="var_Abgaenge" name="abgaenge" />

  <cf:conceptName xlink:type="resource" xlink:label="filter_Bestand"><cf:concept><cf:qname>mycomp:SachanlagenBrutto</cf:qname></cf:concept></cf:conceptName>
  <cf:conceptName xlink:type="resource" xlink:label="filter_Zugaenge"><cf:concept><cf:qname>mycomp:ZugaengeSachanlagen</cf:qname></cf:concept></cf:conceptName>
  <pf:instantDuration xlink:type="resource" xlink:label="filter_Start" variable="zugaenge" boundary="start" />
  <pf:instantDuration xlink:type="resource" xlink:label="filter_End" variable="zugaenge" boundary="end" />

  <variable:variableFilterArc xlink:type="arc" xlink:arcrole="http://xbrl.org/arcrole/2008/variable-filter" xlink:from="var_Anfangsbestand" xlink:to="filter_Bestand" complement="false" cover="true" />
  <variable:variableFilterArc xlink:type="arc" xlink:arcrole="http://xbrl.org/arcrole/2008/variable-filter" xlink:from="var_Anfangsbestand" xlink:to="filter_Start" complement="false" cover="true" />
</generic:link>
```

---

## 6. JSON-Konfigurationen (`csrd_config.json` & `reportPackage.json`)

### A. Arelle `--optionsFile` (`csrd_config.json`)
```json
{
  "packages": "C:\\CSRD\\Taxonomies\\EFRAG-Revised-ESRS-Draft-2026-09-17.zip",
  "workOffline": true,
  "validate": true,
  "requireInlineXbrl": true,
  "utr": true,
  "validateDuplicateFacts": "inconsistent",
  "taxonomyLang": "de",
  "logFile": "C:\\CSRD\\Output\\arelle_log.xml",
  "validationExitCode": true
}
```

### B. Report Package Manifest (`META-INF/reportPackage.json`)
```json
{
  "documentInfo": {
    "documentType": "https://xbrl.org/report-package/2023"
  }
}
```

## 7. Ausführbarer Excel-Import und Extension-Generator

Die [CLI](../../scripts/excel_import.py) trennt Berichtsdaten und Taxonomiedefinitionen. Vom Repository-Stamm in einer Python-Umgebung ausführen:

```powershell
python -m pip install -r requirements-test.txt
python scripts\excel_import.py report bericht.xlsx output\bericht.json
python scripts\excel_import.py extension md-files\xbrl\meine_extension_vorlage.xlsx output\extension.zip
```

### Berichtsdaten

`bericht.xlsx` selbst anlegen. Die erste Zeile jedes Blatts enthält die Spaltennamen. Beispiel für `Report` (genau eine Datenzeile, Kennung als Text, `instant` als Excel-Wahrheitswert):

| scheme | identifier | name | startDate | endDate | instant |
| --- | --- | --- | --- | --- | --- |
| https://www.lei-identifier.com | 529900T8BM49AURSDO55 | Muster AG | 2026-01-01 | 2026-12-31 | FALSCH |

Blatt `Facts` (mindestens eine Datenzeile):

| field | value | decimalsOverride |
| --- | --- | --- |
| company.totalEnergyConsumption | 1250000.50 | 2 |

`field` ist ein Mapping-Schlüssel, kein automatisch ermitteltes Konzept. Neben `field` und `value` sind `unitOverride`, `decimalsOverride`, `dimensions` und `period` optional. Strukturierte Werte als JSON-Text eingeben, z. B. `[{"axisQname":"esrs:Axis","memberQname":"esrs:Member"}]` für explizite Dimensionen. Für typisierte Dimensionen (`typedDomainQname` und `typedValue` statt `memberQname`) und abweichende Faktperioden (`{"startDate":"2025-01-01","endDate":"2025-12-31","instant":false}`) muss das verwendete [Berichtsschema](../../schemas/report-input.schema.json) diese Varianten unterstützen. Der Import prüft das Schema, nicht das fachliche Mapping.

Datumswerte als Excel-Datum oder `JJJJ-MM-TT` eingeben. Für exakte Nachkommastellen oder führende Nullen vor der Eingabe das Textformat wählen. Formeln und Fehlerzellen sind nicht zugelassen; ggf. vorher als Werte einfügen.

### Extension

Die [mitgelieferte Vorlage](meine_extension_vorlage.xlsx) enthält **keine Fakten**. `DTS` definiert eine importierte Basistaxonomie, das Extension-Schema, die Linkbase-Dateien und eine Rolle. `Concepts` liefert die deutschen Labels und `xbrli:item`-Konzepte. `depth` beginnt bei 0 und darf pro Zeile höchstens um 1 steigen. Für Summen müssen `calculation parent` (QName eines zuvor definierten numerischen Konzepts gleichen Typs und Periodentyps) und `calculation weight` (ungleich 0) gemeinsam gesetzt sein.

Optional erzeugt das Blatt `Bounds` eine Formula-Linkbase (`*_for.xml`). Spalten: `concept`, `minimum`, `maximum`, z. B. `mycomp:VerpackungGesamt`, `0`, `100`. Pro numerischem Extension-Konzept höchstens eine Zeile mit zwei Zahlen. Die Value Assertion prüft beide Grenzen einschließlich, für jeden vorhandenen Nicht-NIL-Wert einzeln. Sie prüft nicht, ob ein Wert vorhanden ist. Zur Auswertung eines Berichts `--formula=run --formulaAsserResultCounts` verwenden und unerfüllte Assertions separat prüfen; ein erfolgreicher Prozess allein genügt nicht.

Ohne weitere Angaben entstehen XSD, Label-, Presentation- und Calculation-Linkbase. Nur für ausdrücklich festgelegte Verankerungen ein Blatt `Anchors` mit Spalten `wider` und `narrower` ergänzen. Pro Zeile je ein Extension-QName und ein QName aus dem lokal vorliegenden ESRS-Entwurf vom 30.08.2026, in der fachlich geprüften Richtung. Der Generator löst die IDs aus der XSD auf und schreibt die `wider-narrower`-Beziehungen in eine Definition-Linkbase (`*_def.xml`, optional in `DTS` als `extension` / `linkbase` / `definition` benennen). Keine Ableitung aus Labels, Einrückung oder Berechnungen.

Nach dem Draft-Report-Package-Export prüft `python -B scripts/check_extension.py` die Vorlage mit einem erlaubten Grenzwert und einer absichtlichen Überschreitung. Arelle 2.48.1 legt auch erfolgreiche Assertion-Zähler in `model.errors` ab. Daher kann `--validationExitCode` bei der Formula-Ausführung selbst bei erfüllten Regeln 3 liefern. Der Test prüft die beiden Zähler und übrigen Fehler getrennt.

Das ZIP ist ein **Taxonomy Package**, kein Report Package. Es enthält `META-INF/taxonomyPackage.xml` und `META-INF/catalog.xml` unter dem Paketordner, nicht die Basistaxonomie. Zur technischen Prüfung der unveränderten Vorlage mit Arelle müssen die weiteren Abhängigkeiten offline im Cache verfügbar sein:

```powershell
python -m zipfile -c output\basis.zip specifications\Revised-ESRS-Draft-XBRL-Taxonomy-September-2026
arelleCmdLine --disablePersistentConfig --internetConnectivity=offline --package output\basis.zip --package output\extension.zip -f http://www.beispiel-ag.de/xbrl/2026-12-31/beispiel-2026-12-31.xsd --validate --validationExitCode
```

Weder die Erstellung noch eine erfolgreiche technische Validierung bescheinigen die regulatorische Zulässigkeit einer Extension oder Verankerung. Das anwendbare Regelwerk und die fachliche Beziehung müssen separat geprüft werden.
