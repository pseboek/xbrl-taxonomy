**Ja, beides ist möglich.** Das bestehende Projekt bietet für beide Anforderungen bereits eine sehr gute technische Grundlage. Ich würde allerdings zwei gezielte architektonische Erweiterungen empfehlen, damit das Projekt langfristig wartbar und flexibel bleibt.

| Anforderung | Aktueller Stand | Erweiterungsaufwand |
|---|---|---|
| Weitere EFRAG-Taxonomien integrieren | Teilweise vorbereitet | Gering bis mittel |
| Neue Taxonomien analysieren und visualisieren | Weitgehend vorbereitet | Gering bis mittel |
| Automatischer Versionsvergleich | Für zwei Versionen vorhanden | Mittel |
| Word als Berichtsvorlage | Noch nicht implementiert | Mittel |
| Befüllung aus Java-Objekten | Bereits grundsätzlich vorhanden | Gering |
| Generierung von iXBRL aus Word | Bestehende Pipeline wiederverwendbar | Mittel |
| Interaktiver Bericht aus Word | Über iXBRL und Arelle möglich | Gering nach Word-Integration |

---

# 1. Integration zukünftiger EFRAG-Spezifikationen und Drafts

## 1.1 Was bereits vorhanden ist

Das Projekt unterstützt bereits zwei unterschiedliche Taxonomieversionen:

| Eigenschaft | ESRS Set 1 | Revised ESRS Draft |
|---|---|---|
| Profil | `set1` | `draft` |
| Taxonomiedatum | 2023-12-22 | 2026-08-30 |
| Einstiegspunkt | `esrs_all.xsd` | `esrs.xsd` |
| Eigenes Mapping | ✅ | ✅ |
| Eigene Beispieldaten | ✅ | ✅ |
| Eigene Visualisierungen | ✅ | ✅ |
| Arelle-Validierung | ✅ | ✅ |
| Versionsvergleich | ✅ | ✅ |

Die Trennung zwischen Taxonomie, Mapping, Eingangsdaten, Berichtslayout und Validierung ist bereits eine wichtige Voraussetzung für zukünftige Versionen.

## 1.2 Wo aktuell noch Einschränkungen bestehen

Nach Prüfung des Quellcodes gibt es noch einige fest programmierte Abhängigkeiten:

| Komponente | Aktuelle Einschränkung |
|---|---|
| [PipelineConfig.java](../src/main/java/org/esrs/pipeline/config/PipelineConfig.java#L38) | Akzeptiert ausschließlich `set1` und `draft` |
| [MappingTaxonomyValidator.java](../src/main/java/org/esrs/pipeline/mapping/MappingTaxonomyValidator.java#L81) | Kennt konkrete Taxonomiepfade |
| [TaxonomySource.java](../src/main/java/org/esrs/pipeline/visualization/TaxonomySource.java#L28) | Enthält versionsabhängige Verzeichnisse |
| [ReportingPipelineOrchestrator.java](../src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java#L257) | Enthält konkrete Versionspfade |
| Vergleichsportal | Auf Set 1 und Draft ausgerichtet |
| CI/CD und Skripte | Auf die beiden bestehenden Profile ausgelegt |

Eine dritte Taxonomie lässt sich also integrieren, allerdings aktuell noch nicht vollständig ohne Quellcodeänderungen.

## 1.3 Meine Empfehlung: Generische Taxonomy Registry

Ich würde die Taxonomieversionen vollständig konfigurationsgetrieben verwalten.

Eine mögliche zukünftige Projektstruktur:

```text
specifications/
├── esrs-2023-12-22/
├── esrs-2026-08-30/
├── esrs-2027-03-31/
└── esrs-2028-01-01/

profiles/
├── esrs-set1.json
├── esrs-draft-2026.json
├── esrs-draft-2027.json
└── esrs-final-2028.json

mapping/
├── map-esrs-2023-12-22.json
├── map-esrs-2026-08-30.json
├── map-esrs-2027-03-31.json
└── map-esrs-2028-01-01.json

output/
├── 2023-12-22/
├── 2026-08-30/
├── 2027-03-31/
├── 2028-01-01/
└── comparison/
```

Die zukünftigen Versionen sind hier rein beispielhaft.

### Beispiel einer Profilkonfiguration

```json
{
  "id": "esrs-draft-2027",
  "name": "Revised ESRS Draft 2027",
  "publisher": "EFRAG",
  "version": "2027-03-31",
  "status": "DRAFT",
  "taxonomy": {
    "root": "specifications/esrs-2027-03-31",
    "entryPoint": "esrs.xsd",
    "namespace": "https://example.org/esrs/2027"
  },
  "mapping": "mapping/map-esrs-2027-03-31.json",
  "scope": "mapping/scopes/esrs-2027.json",
  "output": "output/2027-03-31",
  "predecessor": "esrs-draft-2026"
}
```

Idealerweise werden Einstiegspunkte, Namespaces und weitere Metadaten direkt aus dem Taxonomiepaket und dessen `taxonomyPackage.xml` ermittelt.

Damit wäre zukünftig folgender Aufruf denkbar:

```powershell
$env:PIPELINE_PROFILE = "esrs-draft-2027"

mvn exec:java
```

Ohne dass für jede neue, strukturell kompatible Taxonomie Java-Code angepasst werden muss.

## 1.4 Automatische Analyse neuer Taxonomien

Die vorhandenen Analyse- und Visualisierungsmöglichkeiten würde ich zu einem generischen Importprozess erweitern.

Bei Integration einer neuen EFRAG-Taxonomie könnten automatisch folgende Analysen durchgeführt werden:

| Analyse | Automatisierbarkeit |
|---|---|
| Konzepte und Datenpunkte extrahieren | ✅ |
| Datentypen analysieren | ✅ |
| Labels und Übersetzungen analysieren | ✅ |
| ESRS-Paragraphen zuordnen | ✅ |
| Presentation Linkbases analysieren | ✅ |
| Definition Linkbases analysieren | ✅ |
| Calculation Linkbases analysieren | ✅ |
| Dimensionen und Members analysieren | ✅ |
| Formula-Regeln untersuchen | ✅ |
| Neue Datenpunkte erkennen | ✅ |
| Entfernte Datenpunkte erkennen | ✅ |
| Geänderte Datentypen erkennen | ✅ |
| Auswirkungen auf bestehende Mappings prüfen | ✅ |
| Auswirkungen auf Berichtsvorlagen prüfen | ✅ |
| Umbenannte Datenpunkte erkennen | ⚠️ Kandidaten |
| Fachliche Gleichwertigkeit feststellen | ⚠️ Fachliche Prüfung |
| Regulatorische Berichtspflichten bewerten | ⚠️ Fachliche Prüfung |

Besonders interessant wäre ein automatischer **Taxonomy Impact Report**.

Beispiel mit fiktiven Zahlen:

| Änderung | Anzahl |
|---|---:|
| Unveränderte Konzepte | 1.245 |
| Neue Konzepte | 120 |
| Entfernte Konzepte | 85 |
| Vermutlich umbenannte Konzepte | 32 |
| Geänderte Datentypen | 14 |
| Geänderte Dimensionen | 27 |
| Betroffene Java-Datenfelder | 18 |
| Betroffene Word-Steuerelemente | 24 |
| Manuell zu prüfende Mappings | 11 |

Damit könnte unmittelbar festgestellt werden, welche Auswirkungen ein neuer EFRAG-Draft auf bestehende Anwendungen und Berichte hat.

**Wichtig:** Das funktioniert insbesondere für neue XBRL-Taxonomiepakete. Werden ausschließlich fachliche Spezifikationen als PDF, Word oder Excel veröffentlicht, wäre dafür ein zusätzlicher Import- und Analyseprozess notwendig.

---

# 2. Berichtsgenerierung auf Grundlage einer Word-Datei

Das halte ich für eine **sehr sinnvolle Erweiterung des Projekts**, insbesondere für einen späteren produktiven Einsatz in einem Unternehmen.

Die Fachabteilung könnte den Nachhaltigkeitsbericht vollständig in Microsoft Word gestalten, ohne sich mit XHTML, XBRL oder Java beschäftigen zu müssen.

## 2.1 Zielbild

Die Fachabteilung erstellt eine Word-Vorlage mit:

- Unternehmenslogo
- Corporate Design
- Überschriften
- Fließtexten
- Inhaltsverzeichnis
- Tabellen
- Bildern
- Fußnoten
- Kapitelstrukturen
- Erläuterungen
- Dynamischen Datenpunkten
- Dynamischen Textblöcken

Die dynamischen Inhalte werden über **Word-Inhaltssteuerelemente (Content Controls)** definiert.

Java übernimmt anschließend die Datenversorgung und die technische Berichtsgenerierung.

## 2.2 Beispiel einer Word-Vorlage

So könnte ein Ausschnitt des Word-Dokuments aussehen:

---

### E1 – Klimawandel

#### E1-5 – Energieverbrauch und Energiemix

Der Gesamtenergieverbrauch unseres Unternehmens betrug im Geschäftsjahr **[Berichtsjahr]** insgesamt **[Gesamtenergieverbrauch]** MWh.

Im Vergleich zum Vorjahr entspricht dies einer Veränderung von **[Veränderung Energieverbrauch]** %.

| Kennzahl | Einheit | 2026 | 2025 |
|---|---|---:|---:|
| Gesamtenergieverbrauch | MWh | [Energie aktuell] | [Energie Vorjahr] |
| Scope-1-Emissionen | tCO₂e | [Scope 1 aktuell] | [Scope 1 Vorjahr] |
| Scope-2-Emissionen | tCO₂e | [Scope 2 aktuell] | [Scope 2 Vorjahr] |
| Scope-3-Emissionen | tCO₂e | [Scope 3 aktuell] | [Scope 3 Vorjahr] |

#### Erläuterung der Klimastrategie

[Beschreibung der Klimastrategie]

---

Die Angaben in eckigen Klammern wären echte Word-Inhaltssteuerelemente, keine einfachen Textplatzhalter.

## 2.3 Verwendung von Word-Inhaltssteuerelementen

In Microsoft Word können über die Registerkarte **Entwicklertools** entsprechende Steuerelemente eingebunden werden.

Für jedes Steuerelement lassen sich unter anderem ein Titel und ein Tag hinterlegen.

Beispiel:

| Word-Eigenschaft | Wert |
|---|---|
| Titel | Absolute Scope-1-Emissionen |
| Tag | `fact:scope1Emissions` |
| Typ | Nur-Text-Inhaltssteuerelement |
| Platzhalter | Scope-1-Emissionen |
| Löschen verhindern | Optional |

Technisch wird das innerhalb der DOCX-Datei als WordprocessingML gespeichert.

```xml
<w:sdt>
  <w:sdtPr>
    <w:alias w:val="Absolute Scope-1-Emissionen"/>
    <w:tag w:val="fact:scope1Emissions"/>
  </w:sdtPr>
  <w:sdtContent>
    <w:r>
      <w:t>Scope-1-Emissionen</w:t>
    </w:r>
  </w:sdtContent>
</w:sdt>
```

Diese Informationen lassen sich in Java auslesen und anschließend gezielt verarbeiten.

---

# 3. Sollten die EFRAG-IDs direkt in Word stehen?

Das ist aus meiner Sicht eine der wichtigsten Architekturentscheidungen.

Technisch ist es möglich, EFRAG-Datenpunkt-IDs oder Taxonomiekonzepte direkt in den Steuerelementen zu hinterlegen.

**Ich würde davon allerdings als alleinige Bindung abraten.**

## Variante A – Direkte EFRAG-Zuordnung

```text
Word-Steuerelement
    ↓
EFRAG-Konzept
    ↓
Java-Datenfeld
```

Beispielsweise das aktuell im Draft-Mapping enthaltene Konzept:

```text
esrs:AbsoluteGrossScope1GhgEmissionsGeneratedDuringTheReportingPeriod
```

Nachteil: Wenn EFRAG ein Konzept umbenennt oder ersetzt, muss unter Umständen auch die Word-Vorlage angepasst werden.

Außerdem sind lange Konzeptnamen für Word-Tags unpraktisch, und ein Konzept allein identifiziert noch keinen eindeutigen Fakt.

## Variante B – Stabile fachliche Datenpunkt-ID (Empfehlung)

```text
Word-Steuerelement
    ↓
Stabile fachliche ID
    ↓
Java-Datenfeld
    ↓
Versionsabhängiges EFRAG-Mapping
    ↓
XBRL-Konzept
```

Beispiel:

| Ebene | Wert |
|---|---|
| Word-Anzeigename | Scope-1-Emissionen |
| Word-Tag | `fact:scope1Emissions` |
| Internes Datenfeld | `climate.scope1GrossEmissions` |
| Java-Wert | `12500.75` |
| Einheit | `tCO2e` |
| EFRAG-Konzept | Versionsabhängig |
| EFRAG-Datenpunkt-ID | Über Mapping zugeordnet |

Der Vorteil: **Die Word-Vorlage bleibt bei einem Taxonomiewechsel möglichst unverändert.**

Die EFRAG-ID kann trotzdem als zusätzliche Information für die Fachabteilung dargestellt oder in einem zugehörigen Datenpunktkatalog geführt werden.

Genau diese Entkopplung ist im bestehenden Projekt bereits angelegt:

- [report-layout-map.json](../mapping/report-layout-map.json)
- [map-esrs-2023-12-22.json](../mapping/map-esrs-2023-12-22.json)
- [map-esrs-2026-08-30.json](../mapping/map-esrs-2026-08-30.json)

Aktuell existiert beispielsweise bereits folgende Zuordnung:

```json
{
  "placeholders": {
    "scope1Emissions": "climate.scope1GrossEmissions"
  }
}
```

Diese Struktur könnte unmittelbar für die Word-Integration genutzt werden.

---

# 4. Befüllung aus einem Java-Objekt

Auch das ist problemlos möglich.

Beispielsweise könnte eine Anwendung folgende Java-Objekte bereitstellen:

```java
public record SustainabilityReport(
    Company company,
    int reportingYear,
    EnergyData energy,
    ClimateData climate
) {}
```

```java
public record ClimateData(
    BigDecimal scope1GrossEmissions,
    BigDecimal scope2GrossEmissions,
    BigDecimal scope3GrossEmissions,
    String climateStrategy
) {}
```

```java
public record EnergyData(
    BigDecimal totalEnergyConsumption,
    BigDecimal renewableEnergyConsumption
) {}
```

Die Daten könnten aus beliebigen Vorsystemen stammen:

- Datenbank
- REST-API
- SAP
- Data Warehouse
- Nachhaltigkeitsmanagementsystem
- Excel-Import
- Java-Fachanwendung

Ein Adapter überführt diese Daten anschließend in das bestehende Berichtsmodell.

Besonders positiv: Der vorhandene [ReportingPipelineOrchestrator.java](../src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java#L126) besitzt bereits eine Methode:

```java
run(ReportEnvelope envelope)
```

Damit ist eine direkte Versorgung über Java-Objekte bereits grundsätzlich vorgesehen.

**Ein Umweg über eine JSON-Datei ist daher nicht zwingend erforderlich.**

---

# 5. Wie Word in die bestehende Pipeline integriert werden sollte

Ich würde Word nicht direkt nach fertigem iXBRL konvertieren, sondern als alternative Quelle für das bestehende XHTML-Template verwenden.

## 5.1 Bestehende Komponenten wiederverwenden

| Bestehende Komponente | Zukünftige Verwendung |
|---|---|
| [report-base.xhtml](../templates/report-base.xhtml) | Alternative zur Word-Vorlage bzw. XHTML-Grundgerüst |
| [IxbrlTemplateRenderer.java](../src/main/java/org/esrs/pipeline/ixbrl/template/IxbrlTemplateRenderer.java) | Template-Verarbeitung |
| [IxbrlEmbeddingService.java](../src/main/java/org/esrs/pipeline/ixbrl/embedding/IxbrlEmbeddingService.java) | Einbettung der XBRL-Fakten |
| [IxbrlViewerExporter.java](../src/main/java/org/esrs/pipeline/ixbrl/viewer/IxbrlViewerExporter.java) | Interaktiver Bericht |
| [ReportingPipelineOrchestrator.java](../src/main/java/org/esrs/pipeline/orchestration/ReportingPipelineOrchestrator.java) | Gesamtsteuerung |
| [report-layout-map.json](../mapping/report-layout-map.json) | Zuordnung der Steuerelemente |
| Arelle | Validierung und Viewer-Erzeugung |

## 5.2 Neue Komponenten

Ich würde folgende Java-Komponenten ergänzen:

```text
org.esrs.pipeline
│
├── word
│   ├── WordTemplateReader
│   ├── WordContentControlParser
│   ├── WordTemplateValidator
│   ├── WordToXhtmlConverter
│   ├── WordStyleConverter
│   └── WordTableConverter
│
├── binding
│   ├── DataPointBindingService
│   ├── ReportDataAdapter
│   └── FactSelector
│
└── taxonomy
    ├── TaxonomyRegistry
    ├── TaxonomyProfile
    ├── TaxonomyPackageReader
    └── TaxonomyImpactAnalyzer
```

Das ist ein mögliches Zielbild, keine bereits vorhandene Implementierung.

## 5.3 Ablauf der Berichtsgenerierung

| Schritt | Verarbeitung | Ergebnis |
|---|---|---|
| 1 | Word-Vorlage einlesen | Dokumentstruktur |
| 2 | Steuerelemente extrahieren | Datenpunktanforderungen |
| 3 | Steuerelemente gegen Mapping prüfen | Validierte Bindungen |
| 4 | Word-Layout nach XHTML konvertieren | XHTML-Template |
| 5 | Java-Objekt verarbeiten | Berichtsdaten |
| 6 | Taxonomieprofil laden | Versionsabhängige Zuordnung |
| 7 | XBRL-Fakten erzeugen | Fakten, Kontexte und Einheiten |
| 8 | Fakten in XHTML einbetten | iXBRL-Bericht |
| 9 | Arelle-Validierung | Prüfprotokoll |
| 10 | Viewer generieren | Interaktiver HTML-Bericht |

Der entscheidende Punkt dabei ist, dass die bestehende fachliche XBRL-Verarbeitung erhalten bleibt.

---

# 6. Konkretes Konvertierungsbeispiel

## Eingang: Word

| Kennzahl | Wert | Einheit |
|---|---|---|
| Scope-1-Emissionen | [Scope1Emissions] | tCO₂e |

## Zwischenergebnis: XHTML-Template

```html
<table>
  <tr>
    <th>Kennzahl</th>
    <th>Wert</th>
    <th>Einheit</th>
  </tr>
  <tr>
    <td>Scope-1-Emissionen</td>
    <td>{{fact:scope1Emissions}}</td>
    <td>tCO₂e</td>
  </tr>
</table>
```

Genau dieses Platzhalterprinzip verwendet das Projekt bereits in [report-base.xhtml](../templates/report-base.xhtml#L42).

## Ergebnis: iXBRL

Vereinfacht dargestellt:

```xml
<td>
  <ix:nonFraction
    name="esrs:AbsoluteGrossScope1GhgEmissionsGeneratedDuringTheReportingPeriod"
    contextRef="ctx2026"
    unitRef="tCO2e"
    decimals="2">12500.75</ix:nonFraction>
</td>
```

Die vollständigen Namespace-, Kontext- und Einheitendefinitionen werden zusätzlich im Dokument benötigt.

## Ergebnis: Interaktiver Bericht

| Kennzahl | Wert | Einheit |
|---|---:|---|
| Scope-1-Emissionen | **12.500,75** | tCO₂e |

Der Wert wäre im Viewer anklickbar und könnte unter anderem folgende Informationen anzeigen:

- Taxonomiekonzept
- Faktwert
- Berichtszeitraum
- Einheit
- Dimensionen
- Labels
- Taxonomiereferenzen

Die deutsche Zahlenformatierung müsste dabei mit einer passenden iXBRL-Transformation umgesetzt werden.

**Der interaktive Bericht sollte weiterhin aus dem fertigen iXBRL erzeugt werden und nicht separat aus Word.** Dadurch bleiben beide Darstellungen konsistent.

---

# 7. Welche Word-Funktionen lassen sich unterstützen?

| Word-Funktion | Umsetzbarkeit | Aufwand |
|---|---|---|
| Überschriften | ✅ | Gering |
| Absätze | ✅ | Gering |
| Fettdruck, Kursiv, Unterstreichung | ✅ | Gering |
| Schriftgrößen und Farben | ✅ | Gering |
| Tabellen | ✅ | Mittel |
| Verbundene Tabellenzellen | ✅ | Mittel |
| Bilder und Logos | ✅ | Mittel |
| Hyperlinks | ✅ | Gering |
| Nummerierungen | ✅ | Mittel |
| Inhaltsverzeichnis | ✅ | Mittel |
| Inhaltssteuerelemente | ✅ | Mittel |
| Dynamische Textblöcke | ✅ | Mittel |
| Wiederholende Tabellenzeilen | ✅ | Mittel bis hoch |
| Bedingte Kapitel | ✅ | Mittel |
| Diagramme | ⚠️ | Mittel bis hoch |
| Fußnoten | ✅ | Mittel |
| Kopf- und Fußzeilen | ⚠️ | Mittel |
| Seitenumbrüche | ⚠️ | Mittel |
| Frei positionierte Textfelder | ⚠️ | Hoch |
| Pixelgenaue Word-Darstellung | ⚠️ | Hoch |

Word ist ein seitenorientiertes Format, HTML ein fließendes Dokumentformat. Deshalb kann eine hundertprozentig identische Darstellung nicht generell garantiert werden.

Ich würde hier mit definierten Word-Formatvorlagen und verbindlichen Gestaltungsregeln arbeiten.

---

# 8. Welche Java-Bibliotheken würde ich verwenden?

| Bibliothek | Verwendung | Lizenzmodell |
|---|---|---|
| **docx4j** | DOCX, WordprocessingML, Inhaltssteuerelemente, XHTML-Export | Open Source, Kernbibliothek Apache 2.0 |
| Apache POI | Lesen und Bearbeiten von Word-Dokumenten | Apache 2.0 |
| jsoup | HTML-Verarbeitung und Bereinigung | MIT |
| Java DOM / StAX | XML- und XHTML-Verarbeitung | JDK |
| Aspose.Words | Hochwertige Dokumentenkonvertierung | Kommerziell |
| Arelle | XBRL-/iXBRL-Validierung und Viewer | Bereits integriert |

### Meine Empfehlung: docx4j

Für dieses Projekt würde ich zunächst **docx4j** evaluieren.

Gründe:

- Native Java-Integration
- Zugriff auf die vollständige DOCX-Struktur
- Unterstützung von Inhaltssteuerelementen
- Verarbeitung von Tabellen und Formatvorlagen
- XHTML-Exportmöglichkeiten
- Keine installierte Microsoft-Word-Anwendung erforderlich
- Serverseitig einsetzbar

Die Steuerelemente sollten vor der eigentlichen XHTML-Konvertierung in definierte, eindeutig erkennbare Platzhalter überführt werden. Andernfalls können bei einer Standardkonvertierung relevante Metadaten verloren gehen.

Bei besonders hohen Anforderungen an die Layouttreue würde ich zusätzlich Aspose.Words anhand realer Berichtsvorlagen evaluieren.

---

# 9. Erweiterte Anforderungen für einen produktiven Einsatz

Bei Nachhaltigkeitsberichten reicht häufig eine einfache Zuordnung zwischen Steuerelement und Datenfeld nicht aus.

## 9.1 Aktuelles Jahr und Vorjahr

Ein Datenpunkt kann mehrfach vorkommen.

| Word-Tag | Bedeutung |
|---|---|
| `fact:scope1Current` | Aktuelles Geschäftsjahr |
| `fact:scope1Previous` | Vorjahr |
| `fact:scope1BaseYear` | Basisjahr |

Alle drei können auf dasselbe Taxonomiekonzept zeigen, benötigen jedoch unterschiedliche XBRL-Kontexte.

Das Layout-Mapping könnte hierfür erweitert werden:

```json
{
  "bindings": {
    "scope1Current": {
      "field": "climate.scope1GrossEmissions",
      "period": "current"
    },
    "scope1Previous": {
      "field": "climate.scope1GrossEmissions",
      "period": "previous"
    }
  }
}
```

Das ist besonders relevant, weil der aktuelle [IxbrlEmbeddingService.java](../src/main/java/org/esrs/pipeline/ixbrl/embedding/IxbrlEmbeddingService.java#L61) mehrere Fakten desselben Feldes momentan zusammenführt. Für gezielte Tabellenzellen müsste diese Logik erweitert werden.

## 9.2 Dimensionen

Beispielsweise:

| Energieverbrauch | Deutschland | Frankreich | Italien |
|---|---:|---:|---:|
| Erneuerbar | 100 | 200 | 300 |
| Nicht erneuerbar | 400 | 500 | 600 |

Hier müssen je nach Taxonomie neben dem Konzept auch Dimensionen und Members berücksichtigt werden.

## 9.3 Dynamische Tabellen

Word könnte eine einzelne Musterzeile enthalten, die anhand einer Java-Liste beliebig oft wiederholt wird.

```java
List<SiteEnergyConsumption> sites;
```

Aus drei Standorten entstehen drei Tabellenzeilen, aus 100 Standorten entsprechend 100 Zeilen.

## 9.4 Unterschiedliche Steuerelementtypen

Ich würde eine einheitliche Tag-Konvention einführen:

| Word-Tag | Funktion |
|---|---|
| `meta:companyName` | Unternehmensname |
| `meta:reportingYear` | Berichtsjahr |
| `fact:scope1Emissions` | Numerischer XBRL-Fakt |
| `fact:totalEmployees` | Mitarbeiteranzahl |
| `text:climateStrategy` | Narrativer Textblock |
| `repeat:locations` | Wiederholende Tabellenzeilen |
| `if:hasClimatePlan` | Bedingter Abschnitt |
| `image:companyLogo` | Dynamisches Bild |
| `chart:energyMix` | Dynamisches Diagramm |

Dabei muss nicht jeder dynamische Inhalt zwangsläufig ein XBRL-Fakt sein.

---

# 10. Automatische Validierung der Word-Vorlagen

Eine besonders wertvolle Erweiterung wäre ein eigener **Word Template Analyzer**.

Dieser könnte bereits vor der Berichtserzeugung prüfen:

- Sind alle Steuerelemente bekannt?
- Existiert für jeden Datenpunkt ein Mapping?
- Existiert das zugeordnete Konzept in der gewählten Taxonomie?
- Sind die Datentypen kompatibel?
- Sind alle benötigten Java-Daten vorhanden?
- Sind Einheiten korrekt?
- Sind Berichtszeiträume eindeutig?
- Sind Dimensionen zulässig?
- Gibt es nicht aufgelöste Platzhalter?
- Welche Datenpunkte sind nach einem Taxonomiewechsel betroffen?

Beispiel einer zusätzlichen HTML-Auswertung:

| Word-Steuerelement | Java-Datenfeld | Taxonomie | Status |
|---|---|---|---|
| Scope1Emissions | `climate.scope1GrossEmissions` | Vorhanden | 🟢 |
| TotalEmployees | `workforce.totalEmployees` | Vorhanden | 🟢 |
| EnergyConsumption | `company.totalEnergyConsumption` | Vorhanden | 🟢 |
| WaterWithdrawal | `water.withdrawal` | Mapping fehlt | 🔴 |
| ClimateTarget | `climate.target` | Konzept geändert | 🟡 |

Damit hätte die Fachabteilung ein Werkzeug, um die eigene Word-Vorlage zu überprüfen, bevor sie einen Bericht erzeugt.

---

# 11. Langfristiges Zielbild

Im Idealfall müsste der Anwender später nur noch drei Dinge bereitstellen:

| Eingabe | Verantwortlichkeit |
|---|---|
| Word-Berichtsvorlage | Fachabteilung / Kommunikation |
| Java-Datenobjekt | IT / Vorsysteme |
| EFRAG-Taxonomieprofil | Fachadministration |

Daraus könnten automatisiert folgende Dateien entstehen:

| Ausgabedatei | Beschreibung |
|---|---|
| `report-filled.docx` | Befülltes Word-Dokument |
| `report.pdf` | Druckversion |
| `report.html` | Normaler HTML-Bericht |
| `report-instance.xml` | XBRL-Instanz |
| `report-ixbrl.xhtml` | Inline-XBRL-Bericht |
| `report-interaktiv.html` | Interaktiver Arelle-Viewer |
| `report-package.zip` | Berichtspaket |
| `template-validation.html` | Prüfung der Word-Vorlage |
| `mapping-coverage.html` | Mapping-Abdeckung |
| `taxonomy-impact.html` | Auswirkungen von Taxonomieänderungen |
| `validation-report.html` | Technische und fachliche Prüfungen |

Die zusätzlichen Ausgabeformate wären entsprechende Erweiterungen und sind nicht alle bereits implementiert.

---

# 12. Empfohlene Umsetzungsreihenfolge

Ich würde das Projekt in folgenden Ausbaustufen weiterentwickeln:

| Phase | Inhalt | Priorität |
|---|---|---|
| 1 | Generische Taxonomy Registry | Sehr hoch |
| 2 | Versionsunabhängiger Datenpunktkatalog | Sehr hoch |
| 3 | Generischer Taxonomievergleich und Impact-Analyse | Hoch |
| 4 | Word-Inhaltssteuerelemente auslesen und validieren | Sehr hoch |
| 5 | Word nach XHTML konvertieren | Sehr hoch |
| 6 | Java-Datenbindung inklusive Zeitraum und Dimensionen | Sehr hoch |
| 7 | Bestehende iXBRL- und Viewer-Pipeline anbinden | Sehr hoch |
| 8 | Dynamische Tabellen und bedingte Kapitel | Hoch |
| 9 | Word- und PDF-Ausgabe | Mittel |
| 10 | Optionales Word-Add-in zur Datenpunktauswahl | Mittel |

Ein späteres Word-Add-in wäre besonders interessant: Die Fachabteilung könnte innerhalb von Word nach EFRAG-Datenpunkten suchen und diese per Klick als korrekt konfigurierte Inhaltssteuerelemente einfügen.

---

## Mein Fazit

Ich würde das bestehende Projekt nicht neu entwickeln, sondern gezielt zu einer **taxonomieunabhängigen, vorlagenbasierten Nachhaltigkeitsreporting-Plattform** erweitern.

Dabei sollten vier Bereiche konsequent voneinander getrennt bleiben:

- **Word bestimmt, wie berichtet wird.**
- **Java liefert die zu berichtenden Daten.**
- **Das Mapping bestimmt, welche fachliche Bedeutung die Daten haben.**
- **Die EFRAG-Taxonomie bestimmt, wie die Daten technisch ausgezeichnet werden.**

Damit könnten zukünftig neue EFRAG-Versionen integriert werden, ohne automatisch die Word-Vorlagen, Java-Fachobjekte und Berichtsgenerierung anpassen zu müssen. Gleichzeitig könnte die Fachabteilung das Berichtslayout weitgehend unabhängig von der IT gestalten.

Die bestehende Projektarchitektur ist dafür bereits eine sehr gute Ausgangsbasis.
