# Kapitel 3: iXBRL-Markup, Transformation Registry, Extensions & Formulas

## 1. Aufbau eines Hypercubes (Beispiel ESRS E1 Treibhausgasemissionen)

In XBRL wird eine komplexe mehrdimensionale Tabelle als **Hypercube** über die Definition Linkbase (`*_def.xml`) abgebildet:
1. **Primary Items (Messgrößen):** Im Revised Draft z. B. `esrs:AbsoluteSignificantGrossScope3GhgEmissionsGeneratedDuringTheReportingPeriod` (Einheit: Tonnen CO₂e).
2. **Dimensions / Axes (Aufschlüsselungs-Kriterien):**
   * *Explicit Dimensions* (feste Auswahlliste): z. B. `SignificantScope3GhgEmissionsCategoryGhgProtocolAxis` mit `PurchasedGoodsAndServicesMember`.
   * *Typed Dimensions* (freie unternehmensspezifische Werte): z. B. einzelne Standorte.
3. **Hypercube (`Table`):** Der Container (z. B. `GrossScope3GhgEmissionsTable`), der zulässige Kombinationen definiert.

### Minimalistisches iXBRL-Grundgerüst (`test_csrd.xhtml`)

Unter `target/test_csrd.xhtml` speichern, damit der relative Schema-Verweis zum lokalen Paket passt. Nach dem Strict-Lauf mit gefülltem Cache: `arelleCmdLine --file target/test_csrd.xhtml --workOffline --validate --utr --validationExitCode`.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"
      xmlns:ix="http://www.xbrl.org/2013/inlineXBRL"
      xmlns:ixt="http://www.xbrl.org/inlineXBRL/transformation/2022-02-16"
      xmlns:xbrli="http://www.xbrl.org/2003/instance"
      xmlns:xbrldi="http://xbrl.org/2006/xbrldi"
      xmlns:link="http://www.xbrl.org/2003/linkbase"
      xmlns:xlink="http://www.w3.org/1999/xlink"
      xmlns:utr="http://www.xbrl.org/2009/utr"
      xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
      xmlns:esrs="https://xbrl.efrag.org/taxonomy/esrs/2026-08-30"
      xml:lang="de">
<head>
  <meta http-equiv="Content-Type" content="application/xhtml+xml; charset=UTF-8" />
  <title>CSRD Bericht 2026</title>
</head>
<body>
  <div style="display:none;">
    <ix:header>
      <ix:references>
        <link:schemaRef xlink:type="simple" 
                        xlink:href="../specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd" />
      </ix:references>
      <ix:resources>
        <xbrli:context id="ctx_2026_Scope3_Cat1">
          <xbrli:entity>
            <xbrli:identifier scheme="http://standards.iso.org/iso/17442">529900T8BM49AURSDO55</xbrli:identifier>
          </xbrli:entity>
          <xbrli:period>
            <xbrli:startDate>2026-01-01</xbrli:startDate>
            <xbrli:endDate>2026-12-31</xbrli:endDate>
          </xbrli:period>
          <xbrli:scenario>
            <xbrldi:explicitMember dimension="esrs:SignificantScope3GhgEmissionsCategoryGhgProtocolAxis">esrs:PurchasedGoodsAndServicesMember</xbrldi:explicitMember>
            <xbrldi:typedMember dimension="esrs:SourceTypeTypedAxis"><esrs:esrs_TYP>Lieferantendaten</esrs:esrs_TYP></xbrldi:typedMember>
            <xbrldi:typedMember dimension="esrs:SubsidiaryTypedAxis"><esrs:esrs_TYP>Muster GmbH</esrs:esrs_TYP></xbrldi:typedMember>
            <xbrldi:typedMember dimension="esrs:EconomicActivityTypedAxis"><esrs:esrs_TYP>Herstellung</esrs:esrs_TYP></xbrldi:typedMember>
            <xbrldi:typedMember dimension="esrs:OperatingSegmentsTypedAxis"><esrs:esrs_TYP>Industrie</esrs:esrs_TYP></xbrldi:typedMember>
            <xbrldi:typedMember dimension="esrs:GeographyTypedAxis"><esrs:esrs_TYP>Europa</esrs:esrs_TYP></xbrldi:typedMember>
          </xbrli:scenario>
        </xbrli:context>
        <xbrli:unit id="u_tonnes">
          <xbrli:measure>utr:tCO2e</xbrli:measure>
        </xbrli:unit>
      </ix:resources>
    </ix:header>
  </div>

  <p>
    Emissionen Kategorie 1: 
    <ix:nonFraction name="esrs:AbsoluteSignificantGrossScope3GhgEmissionsGeneratedDuringTheReportingPeriod"
                    contextRef="ctx_2026_Scope3_Cat1" 
                    unitRef="u_tonnes" 
                    decimals="0" 
                    scale="3">145</ix:nonFraction> Tsd. Tonnen CO₂e.
  </p>
</body>
</html>
```

---

## 2. Komplexe Tagging-Fälle (Seitenumbrüche, Verschachtelung, Tabellen, Enumerations)

### A. Mehrseitige Textblöcke & Störelemente (`ix:continuation` & `ix:exclude`)
* **Seitenumbrüche überbrücken:** Das Start-Tag `<ix:nonNumeric ... escape="true" continuedAt="cont_p2">` verweist auf `<ix:continuation id="cont_p2">` auf der Folgeseite. Kopf- und Fußzeilen zwischen den Seiten-Containern liegen außerhalb der Tags und werden ignoriert. Achte auf Leerzeichen an den Übergängen!
* **Störelemente ausblenden:** Fußnoten oder Grafikhinweise mitten im Textblock werden mit `<ix:exclude>...</ix:exclude>` umschlossen.
* **Überlappende Textblöcke:** Da XML keine überkreuzten Tags erlaubt, wird das innere Tag vor dem Ende des äußeren Tags geschlossen und unmittelbar außerhalb per `<ix:continuation>` fortgesetzt.
* **Verschachteltes Tagging (Nested Tagging):** Feingranulare Zahlen (`ix:nonFraction`) oder Einzel-Tags (`ix:nonNumeric`) werden direkt *innerhalb* eines umschließenden Textblocks (`escape="true"`) platziert. Bei Prozentwerten (`percentItemType`, z. B. `45` %) muss `scale="-2"` gesetzt werden (ergibt `0.45`).

### B. Mehrseitige Tabellen
* Das äußere Textblock-Tag (`ix:nonNumeric` + `ix:continuation`) umschließt die getrennten `<table>`-Tags pro Seite.
* Wiederholte Spaltenköpfe auf Seite 2 werden **innerhalb** der `<th>`-Zellen mit `<ix:exclude>` ausgeblendet (niemals `ix:`-Tags direkt zwischen `<table>` und `<tr>` setzen!).

#### Opt-in im Java-Template

Im Layout verweist `note` auf ein Feld mit Mapping-Typ `text` und Textblock-Konzept, `count` auf das Zahlenfeld (hier `12`). Pro Feld ist genau ein nicht-nil Fakt erforderlich. Im XHTML-Template auf Blockebene:

```html
{{textblock:note}}<p><strong>R&amp;D</strong></p>{{/textblock}}
<p>Seite 2</p>
{{textblock:note}}<table><tr><th>Count</th></tr></table>{{/textblock}}
<p>Seite 3</p>
{{textblock:note}}<table><tr><th>{{exclude:Count}}</th></tr><tr><td>{{fact:count}}</td></tr></table>{{/textblock}}
```

Der erste Abschnitt erzeugt `ix:nonNumeric` mit `escape="true"`, weitere Abschnitte desselben Schlüssels bilden in Dokumentreihenfolge eine `continuedAt`-Kette (reserviertes ID-Präfix `ix_text_page_`). Seitenangaben und `{{exclude:…}}` bleiben sichtbar, zählen aber nicht zum Wert. `{{fact:…}}` bettet einen Zahlen- oder Textfakt ein. Der äußere Wert enthält dessen sichtbare Darstellung, nicht das `ix:`-Tag.

Der `value` des Textfelds muss exakt dem zusammengesetzten XHTML entsprechen, einschließlich Leerzeichen, XML-Escaping und leerer Kopfzelle. Bei Abweichungen bricht der Export ab, damit iXBRL und XBRL denselben Wert liefern:

```html
<p><strong>R&amp;D</strong></p><table><tr><th>Count</th></tr></table><table><tr><th></th></tr><tr><td>12</td></tr></table>
```

Zulässig sind attributlose Absätze (`p`) und Tabellen (`table`, `thead`, `tbody`, `tr`, `th`, `td`), darin `strong` und `em` in Absätzen und Zellen. Jeder Abschnitt muss für sich geschlossen sein. Normale `{{fact:…}}`-Platzhalter interpretieren Eingabedaten weiterhin nicht als Markup. `mvn "-Dtest=TextBlockRendererTest" test` erzeugt das Beispiel als `target/textblock.xhtml` und `target/textblock.xbrl` für Arelle.

### C. Nullwerte und Gedankenstriche (`ixt:fixed-zero` vs. `xsi:nil="true"`)
| Bedeutung | Technische Umsetzung | Erlaubte / Pflicht-Attribute | Extrahierter Wert |
| :--- | :--- | :--- | :--- |
| **Mathematisch 0** | `format="ixt:fixed-zero"` | `unitRef`, `decimals` (Pflicht) | `0` (numerisch) |
| **Leer / Unbekannt** | `xsi:nil="true"` | `unitRef` (Pflicht); **kein** `decimals`, `scale`, `format`, `sign` | `nil` (leer) |
| **Nicht anwendbar (`n/a`)** | Gar nicht taggen | — | Kein Fakt |

### D. Extensible Enumerations 2.0 (`enum2`)
* Auswahllisten nutzen vollständige URIs (`Namespace#Member`). Bei Mehrfachauswahl (`enumerationSetItemType`) werden die URIs nach der Expansion dedupliziert, lexikografisch sortiert und durch Leerzeichen getrennt. Die Reihenfolge in `allowedValues` ist unerheblich.
* Standardmäßig bleiben die URIs sichtbar. Die optionale Analyseansicht verknüpft lesbare Bezeichnungen mit `<ix:hidden>` über `style="-esef-ix-hidden: fact_id;"` (siehe Abschnitt 5).

---

## 3. Transformation Registry 5 (TR5) – Regeln & Ausdrücke

Quelle: [XBRL Transformation Registry 5](https://www.xbrl.org/Specification/inlineXBRL-transformationRegistry/REC-2022-02-16/inlineXBRL-transformationRegistry-REC-2022-02-16.html) (`xmlns:ixt="http://www.xbrl.org/inlineXBRL/transformation/2022-02-16"`).

### Zahlenformate & Feste Werte
* **`ixt:num-comma-decimal`:** Komma als Dezimaltrennzeichen, Punkt/Leerzeichen als Tausender (`1.234,56` → `1234.56`). Auch bei ganzen Zahlen mit Tausenderpunkt (`1.250`) verwenden! Währungen (`€`) und Minuszeichen gehören **vor/hinter** das Tag (bei negativen Zahlen mit `sign="-"`).
* **`ixt:num-dot-decimal`:** Punkt als Dezimaltrennzeichen (`1,234.56` → `1234.56`).
* **`ixt:num-comma-decimal-apos` / `ixt:num-dot-decimal-apos`:** Unterstützt zusätzlich Apostroph (`'`) als Tausendertrennzeichen (Schweiz).
* **`ixt:num-unit-decimal` / `ixt:num-unit-decimal-apos`:** Zahlen mit Einheit dazwischen (`12 EUR 50` → `12.50`).
* **`ixt:fixed-zero` / `ixt:fixed-true` / `ixt:fixed-false` / `ixt:fixed-empty`:** Liefert unabhängig vom Text exakt `0`, `true`, `false` oder `""`.

### Datumsformate & Deutsche Regex-Logik
* **Numerische Daten:** `ixt:date-day-month-year` (`31.12.2026` → `2026-12-31`), `date-month-day-year`, `date-year-month-day`, `date-day-month`, `date-month-day`, `date-month-year`, `date-year-month`.
* **Sprachspezifische Daten (über 25 Sprachen):** `ixt:date-day-monthname-year-de` (`31. Dezember 2026` → `2026-12-31`), `date-day-monthname-de` (`--12-31`), `date-monthname-year-de` (`2026-12`).
* **Regex `num-comma-decimal`:** `^[ \t\n\r]*([0-9]+([. \u00A0][0-9]+)*)?(,[0-9]+)?[ \t\n\r]*$`
* **Regex `date-day-monthname-year-de`:** `^[ \t\n\r]*([0-9]{1,2})\.?\s*(Jan(?:uar)?|Jän(?:ner)?|Feb(?:ruar)?|Mär(?:z)?|Maer(?:z)?|Mrz|Apr(?:il)?|Mai|Jun(?:i)?|Jul(?:i)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Okt(?:ober)?|Nov(?:ember)?|Dez(?:ember)?)\.?\s*([0-9]{1,2}|[0-9]{4})[ \t\n\r]*$`

---

## 4. Extensions, Anchoring, Calculations & XBRL Formulas

* **Extensions & Anchoring:** Eigene Elemente (`mycomp:...`) werden in einer eigenen `.xsd` angelegt. In der Definition Linkbase (`*_def.xml`, Rolle `http://www.esma.europa.eu/xbrl/role/cor/esef_role-999999`) wird jedes Extension-Element über `arcrole="http://www.esma.europa.eu/xbrl/esef/arcrole/wider-narrower"` an das nächstgelegene Basiskonzept verankert (Ausnahme: reine Zwischensummen). In **Altova XMLSpy** erfolgt dies visuell über die Tabs *Elements*, *Labels*, *Definition* und *Calculation* im XBRL Taxonomy Editor.
* **Calculations (`*_cal.xml`):** Summenbeziehungen (`summation-item`) mit `weight="1.0"` oder `weight="-1.0"` (abhängig vom `balance`-Attribut `debit`/`credit`). Gilt nur innerhalb identischer Contexts und Units.
* **XBRL Formulas (`*_for.xml`):** XPath-2.0-basierte Prüfregeln (z. B. Anlagenspiegel über zwei Stichtage hinweg) über `va:valueAssertion`, `variable:factVariable`, Concept-Filter (`cf:conceptName`) und Perioden-Filter (`pf:instantDuration`).

## 5. Optionale Darstellung im Java-Bericht

In einer Kopie von `mapping/report-layout-map.json` die vorhandenen `placeholders` beibehalten und folgende Eigenschaften auf derselben Ebene ergänzen. Die Kopie über `PIPELINE_LAYOUT_MAP` auswählen. `LayoutSnapshot` liest die Einstellungen pro **Feld**, nicht pro Platzhalter. Sie gelten auch für `{{facts:all}}`. Eingabemodell und XML-Instanz benötigen keine Formatanweisungen.

```json
{
  "formats": {
    "company.totalEnergyConsumption": {"format": "num-comma-decimal", "scale": 3},
    "workforce.totalEmployees": {"format": "num-dot-decimal", "zeroAsDash": true},
    "full.block0001.baselineValueAgainstWhichProgressIsConsideredPercentage": {"format": "num-comma-decimal", "percentage": true},
    "full.block0002.dateOfLastProcessModification": {"format": "date-day-monthname-year-de"},
    "governance.corruptionPolicyExists": {"format": "boolean-de"}
  },
  "analysisEnumLabels": {
    "https://xbrl.efrag.org/taxonomy/esrs/2023-12-22#AbsoluteTargetMember": "Absolut"
  }
}
```

* `scale` (−18 bis 18) dividiert den Anzeigewert ohne Rundung durch 10 hoch `scale`; die Extraktion kehrt dies um. `percentage: true` ersetzt `scale` durch −2: Der Anteil `0.125` erscheint als `12,5 %` mit Prozentzeichen außerhalb des Tags. Einheit und `decimals` bleiben unverändert. Auch ohne Format steht ein negatives Vorzeichen sichtbar vor dem Tag und als `sign="-"` am Tag.
* `zeroAsDash` erzeugt nur bei echter Null `ixt:fixed-zero`. Numerisches `__NIL__` braucht auch in der XML-Instanz eine Einheit und erhält keine Genauigkeits- oder Formatattribute.
* ISO-Daten erscheinen als `31. Dezember 2025` oder mit `date-day-month-year` als `31.12.2025`. `boolean-de` stellt `true`/`false` als Ja/Nein mit `ixt:fixed-true`/`ixt:fixed-false` dar.
* `analysisEnumLabels` ist ausschließlich für Analyseberichte gedacht, keine Zusicherung der Einreichbarkeit. Nur wenn jede URI eines Enum-Fakts beschriftet ist, verweisen alle sichtbaren Vorkommen auf denselben verborgenen Fakt. Ansonsten bleiben die kanonischen Werte sichtbar.
