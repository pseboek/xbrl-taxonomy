# Kapitel 4: Arelle CLI, Python-Automatisierung, OIM (xBRL-JSON) & Checkliste

## 1. Übersicht der wichtigsten Parameter für `arelleCmdLine.exe`

* **Eingabe & Pakete:** `--file=FILE` (`-f`), `--packages=FILE` (`|`-getrennt), `--import=FILE` (`-i`), `--diff=DTS` (`-d`), `--report=FILE` (`-r`).
* **Validierung & Regulatorik:** `--validate` (`-v`), `--disclosureSystem=esef`, `--calc=c11r` (Calc 1.1 round-to-nearest), `--validateDuplicateFacts=inconsistent`, `--validateXmlOim`, `--utr`, `--reportPackage`, `--requireInlineXbrl`, `--validationExitCode` (`0` = valide, `3` = Fehler).
* **Exporte & Viewer:** `--facts=FILE`, `--factTable=FILE`, `--concepts=FILE`, `--pre=FILE`, `--cal=FILE`, `--dim=FILE`, `--anch=FILE`, `--formulae=FILE`, `--taxonomyLang=de`, `--save-viewer=FILE` (mit `--plugins="ixbrl-viewer"`), `--saveOIMinstance=FILE` (mit `--plugins="saveOIMinstance"`), `--saveInstance=FILE` (mit `--plugins="inlineXbrlDocumentSet"`).
* **Formula-Engine:** `--formula=run|validate|none`, `--formulaCacheSize=-1`, `--formulaReportTimeout=300`, `--formulaAsserResultCounts`, `--formulaUnsatisfiedAsser`, `--formulaVarSetTiming`.
* **Logging & Betrieb:** `--logFile=FILE` (`.xml` oder `logToPrint`), `--logLevel=LEVEL`, `--workOffline`, `--optionsFile=config.json`, `--webserver=127.0.0.1:8080`, `--plugins=LIST`.

### Praxis-Beispiele für die Kommandozeile
```cmd
:: 1. Gatekeeper-Validierung (ESEF / CSRD) + Viewer-Generierung
arelleCmdLine.exe --file="529900T8BM49AURSDO55-2026-12-31-de.zip" --packages="EFRAG-Revised-ESRS-Draft-2026-09-17.zip" --plugins="validate/ESEF|ixbrl-viewer" --disclosureSystem=esef --reportPackage --workOffline --validate --calc=c11r --utr --validateDuplicateFacts=inconsistent --save-viewer="viewer.html" --logFile="log.xml" --validationExitCode

:: 2. Taxonomie-Vergleich (Set 1 vs. September-Draft 2026)
arelleCmdLine.exe --packages="Set1_2024.zip|Draft_2026.zip" --internetConnectivity=offline --file="https://xbrl.efrag.org/taxonomy/esrs/2023-12-22/esrs_all.xsd" --diff="https://xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd" --report="vergleich.xml"

:: 3. Konzepte & Dimensionen als CSV-Katalog exportieren
arelleCmdLine.exe --packages="Draft_2026.zip" --workOffline --file="https://xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd" --taxonomyLang=de --concepts="konzepte.csv" --dim="dimensionen.csv" --relationshipCols="Name,Namespace,LocalName,Documentation,References"

:: 4. Taxonomie aus Excel bauen (Plugins: loadFromExcel & saveDTS)
arelleCmdLine.exe --plugins="loadFromExcel|saveDTS" --packages="Draft_2026.zip" --workOffline --file="meine_extension.xlsx" --package-DTS="extension_fertig.zip"

:: 5. Konvertierung in xBRL-JSON (OIM)
arelleCmdLine.exe --file="bericht.zip" --packages="Draft_2026.zip" --plugins="saveOIMinstance" --workOffline --validateXmlOim --saveOIMinstance="bericht_oim.json"
```

---

## 2. Open Information Model (`xBRL-JSON`) & Python-Automatisierung

Das [Open Information Model 1.0](https://specifications.xbrl.org/spec-group-index-open-information-model.html) und [xBRL-JSON 1.0](https://www.xbrl.org/Specification/xbrl-json/REC-2021-10-13/xbrl-json-REC-2021-10-13.html) überführen XBRL verlustfrei in flache JSON-Objekte ohne XML-Overhead (Zahlen als Strings, Mitternachts-ISO-Zeiträume wie `"2026-01-01T00:00:00/2027-01-01T00:00:00"`):

```python
import json
import pandas as pd

with open("bericht_oim.json", "r", encoding="utf-8") as f:
    report = json.load(f)

rows = []
for fact_id, fact in report["facts"].items():
    dims = fact["dimensions"]
    row = {"fact_id": fact_id, "concept": dims.get("concept"), "value": fact.get("value"), "unit": dims.get("unit"), "period": dims.get("period")}
    for k, v in dims.items():
        if ":" in k:
            row[k] = v
    rows.append(row)

df = pd.DataFrame(rows)
```

---

## 3. Regulatorisches Umfeld: Artikel 8, Prüfung, Unternehmensregister, ESAP & VSME

* **Artikel 8 EU-Taxonomie:** Eigene geschlossene XBRL-Taxonomie ([EFRAG Article 8 Project](https://www.efrag.org/en/projects/article-8-xbrl-taxonomy/concluded)) mit 6 branchenspezifischen Entry Points (z. B. `art8_nonfinancial_undertakings.xsd`, `art8_credit_institutions.xsd`), die parallel zu den ESRS in das XHTML-Dokument eingebunden wird.
* **Wirtschaftsprüfung & Digitale Signaturen:** In Deutschland (IDW PS 400 n.F., PS 410, EPS 352) wird das geprüfte ZIP-Paket über **SHA-256-Hashwerte** mit dem Bestätigungsvermerk verknüpft. International standardisiert [Digital Signatures in XBRL 1.0 (D6)](https://www.xbrl.org/Specification/digital-signatures/CR-2025-01-28/digital-signatures-CR-2025-01-28.html) Signaturen inklusive eIDAS und vLEI über eine `d6.json`.
* **Unternehmensregister & ESAP:** Beim Upload auf der [Publikations-Plattform](https://publikations-plattform.de/order/ESEF_Einreichungkriterien_Standards_de.pdf) gilt eine maximale Pfadlänge von **128 Zeichen** im ZIP sowie ein striktes Verbot von JavaScript, externen Ressourcen und absoluten `https://`-Hyperlinks. Ab **Juli 2027 / Januar 2028** fließen alle Berichte automatisiert in das zentrale EU-Portal [ESAP](https://www.esma.europa.eu/esmas-activities/data/european-single-access-point-esap) ein.
* **VS / VSME (Mittelstand):** Für nicht-CSRD-pflichtige KMU stellt EFRAG auf der Seite [VS Digital Template and XBRL Taxonomy](https://www.efrag.org/en/vs-digital-template-and-xbrl-taxonomy) (Release 2.0.1 vom 1. Dez. 2026) ein Excel-Template, eine eigene Taxonomie sowie einen Open-Source-Python-Konverter bereit.

---

## 4. Architektur-Checkliste (Cheat-Sheet)

* [ ] **Setup:** Richtige Entry Points (ESRS + Artikel 8) und Einheiten (`utr:t`, `iso4217:EUR`) mappen; Built-in-Prozess bevorzugen.
* [ ] **Markup:** Deutsche Formate (`ixt:num-comma-decimal`, `ixt:date-day-monthname-year-de`), korrekte Skalierung (`scale="3"`/`decimals="-3"` bzw. `scale="-2"` bei Prozenten), `escape="true"` bei Textblöcken und `ix:continuation` + `ix:exclude` bei Seitenumbrüchen/Tabellen prüfen.
* [ ] **Hidden & Enumerations:** `enum2`-URIs alphabetisch sortiert in `ix:hidden` ablegen und im Body per `style="-esef-ix-hidden: id;"` verknüpfen.
* [ ] **Paketierung:** Ordnerstruktur `{LEI}-{YYYY-MM-DD}-{lang}/{META-INF,reports}` einhalten; Pfadlänge < 128 Zeichen; keinerlei externe Links oder Skripte.
* [ ] **Qualitätssicherung & Abgabe:** Arelle-Gatekeeper-Check (`--disclosureSystem=esef --validate --calc=c11r --utr`), Sichtprüfung im `ixbrl-viewer`, DE/EN-Konsistenzabgleich, SHA-256-Hash für den Prüfer und Upload beim Unternehmensregister.
