# KI-Instruktionen: Valide XBRL-Berichte mit Java 25 erstellen

Stand: 2026-12-20

Aktualisiert nach dem aktuellen Mehr-Spezifikations-Stand. Paketpfade sind relativ zum jeweiligen Verzeichnis unter `specifications/<paketname>/` zu behandeln; Arelle 2.48.1 ist Standard und wird per `ARELLE_VERSION` beziehungsweise `ArelleVersion` gewählt.

## Zweck

Diese Datei ist eine Arbeitsanweisung fuer die Wartung und Erweiterung der vorhandenen
Java-25-Pipeline gemaess [IMPLEMENTIERUNGSLEITFADEN_JAVA_XBRL_ESRS.md](IMPLEMENTIERUNGSLEITFADEN_JAVA_XBRL_ESRS.md).
Die Kernpipeline, Profile, Viewer-Gates, Visualisierungen und Assurance-Auswertungen
sind bereits implementiert; neue Arbeiten muessen auf diesen Bestand aufsetzen.

## Steuerung ueber Status-Checkliste

Als zentrales Steuerungsartefakt soll die KI zusaetzlich die Datei `CHECKLISTE_STATUS_XBRL_IXBRL_JAVA.md` verwenden.

Pflicht fuer die KI pro Umsetzungsiteration:

- Status vor Start lesen,
- bearbeitete Punkte auf aktualisierten Stand setzen,
- offene Blocker mit kurzer Ursache dokumentieren,
- naechste priorisierte Schritte explizit markieren.

Dadurch bleibt die Umsetzung nachvollziehbar und fuer Fach- wie Technikseite transparent.

## Verbindliche Ziele

Das System soll weiterhin sicherstellen, dass:

- lokale Profilinputs, und bei einer spaeteren Erweiterung API-Daten, in XBRL-Fakten ueberfuehrt werden,
- valide XBRL-Instanzen erzeugt,
- Enumerationen und Dimensionen taxonomiekonform behandelt,
- Arelle als externes Validierungsgate nutzt,
- aus den XBRL-Daten ein valides XHTML mit Inline XBRL (iXBRL) auf Basis eines Musterberichts erzeugt,
- mit dem Arelle iXBRL-Viewer-Plugin eine interaktive HTML-Berichtssicht erzeugt,
- beide Taxonomieprofile getrennt verarbeitet und deren Analyseartefakte aktualisiert,
- reproduzierbare und testbare Ergebnisse liefert.

## Verbindliche Rahmenbedingungen

- Programmiersprache: Java 25
- Build: Maven
- Taxonomiequelle: lokale Dateien aus diesem Repository
- Validierung: Arelle CLI
- Zielausgabe zusaetzlich: iXBRL-konformes XHTML fuer Datenannahmestellen
- Fokus: Korrektheit vor Performance
- Vorhandene Berichtsvorlagen, Assets und Profilkonfigurationen muessen bei Aenderungen konsistent gepflegt werden

## Nicht-Ziele

- Kein UI zuerst bauen
- Keine direkte Kopplung der API-DTOs an XBRL-Serialisierung
- Keine freien Werte bei kontrollierten Enumerationen
- Keine Umgehung des Arelle-Gates

## Verbindliche Startphase mit fiktiver JSON

Die vorhandenen fiktiven JSON-Testdateien sind verpflichtende Referenzinputs fuer die
Regression. Eine neue oder externe Datenquelle muss zuerst dieselbe Profil-, Mapping-,
Kontext- und Faktstruktur abdecken.

Die fiktive JSON muss mindestens enthalten:

- Datenpunkt-ID bzw. fachliches Feld
- Zielkonzept (QName oder Mapping-Key)
- Auspraegung (z. B. Enumeration, Dimension-Member, Text oder Zahl)
- Zeitraum (instant oder duration)
- Einheit (bei numerischen Fakten)
- Entity-Identifier

Ziel dieser Startphase:

- Mappinglogik frueh verifizieren
- Kontextbildung (entity/period/dimensions) testen
- XBRL-Instanziierung technisch pruefen
- Arelle-Validierung bereits im fruehen Entwicklungsstadium absichern
- iXBRL-Einbettung in ein Musterbericht-XHTML frueh testen
- Viewer-Konvertierung in interaktive HTML frueh testen

Erst wenn die neuen Eingaben die vorhandenen Tests, beide Profile und den strikten
Arelle-/Viewer-Lauf bestehen, darf ein externer Datenadapter als eigenstaendiger Ausbau
eingefuehrt werden.

## Pflicht-Referenzen im Repository

Die KI muss diese Ressourcen kennen und verwenden:

- [META-INF/taxonomyPackage.xml](../specifications/ESRS%20Set%201%20XBRL%20Taxonomy/META-INF/taxonomyPackage.xml)
- [META-INF/catalog.xml](../specifications/ESRS%20Set%201%20XBRL%20Taxonomy/META-INF/catalog.xml)
- [xbrl.efrag.org/taxonomy/esrs/2023-12-22/esrs_all.xsd](../specifications/ESRS%20Set%201%20XBRL%20Taxonomy/xbrl.efrag.org/taxonomy/esrs/2023-12-22/esrs_all.xsd)
- [xbrl.efrag.org/taxonomy/esrs/2023-12-22/common/esrs_cor.xsd](../specifications/ESRS%20Set%201%20XBRL%20Taxonomy/xbrl.efrag.org/taxonomy/esrs/2023-12-22/common/esrs_cor.xsd)
- [xbrl.efrag.org/taxonomy/esrs/2023-12-22/common/references/ref_esrs.xml](../specifications/ESRS%20Set%201%20XBRL%20Taxonomy/xbrl.efrag.org/taxonomy/esrs/2023-12-22/common/references/ref_esrs.xml)
- [Draft taxonomyPackage.xml](../specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/META-INF/taxonomyPackage.xml)
- [Draft esrs.xsd](../specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd)

## Zielarchitektur (Pflicht)

```mermaid
flowchart LR
    API[Profil-JSON oder optionaler Adapter] --> DTO[Java DTOs]
    DTO --> NORM[Normalisierung]
    NORM --> MAP[Taxonomie Mapping]
    MAP --> CTX[Kontext Builder]
    CTX --> FACT[Fact Builder]
    FACT --> XML[XBRL Instance Writer]
    XML --> ARELLE[Arelle Validate]
    FACT --> IXBRL[iXBRL XHTML Builder aus Musterbericht]
    IXBRL --> ARELLE
    IXBRL --> VIEWER[Arelle iXBRL Viewer Plugin]
    VIEWER --> HTML[Interaktive HTML Berichtssicht]
    ARELLE --> REP[Validation Report]
```

### Schichten

- ingestion: konfigurierte JSON-Eingabe lesen und DTOs erstellen; API-Adapter nur als bewusste Erweiterung
- normalization: Werte standardisieren (Datum, Numerik, Codes)
- mapping: Java-Feld auf XBRL-Konzept mappen
- xbrl-model: Kontext, Einheit, Fakt-Strukturen
- writer: XBRL XML serialisieren
- ixbrl: Fakten in Musterbericht als Inline XBRL in XHTML einbetten
- validation: Arelle aufrufen und Ergebnis parsen
- viewer: Arelle iXBRL-Viewer-Export orchestrieren
- orchestration: End-to-End Ablauf steuern

## Verbindlicher iXBRL-Track fuer Datenannahmestellen

Der bestehende zweite Ausgabepfad neben der klassischen XBRL-Instanz umfasst:

1. Musterbericht (XHTML-Template) laden.
2. Gemappte Fakten als Inline-XBRL-Tags einbetten.
3. Valides XHTML plus iXBRL-Struktur erzeugen.
4. Arelle-Validierung fuer das iXBRL-Dokument ausfuehren.
5. Arelle iXBRL-Viewer-Plugin nutzen und interaktive HTML-Ausgabe erzeugen.

Dieser iXBRL-Track ist vorhanden und Bestandteil der Implementierung. Aenderungen
muessen die erzeugte Datei weiterhin mit Arelle validieren und im Strict-Modus den
Viewer-Test bestehen lassen.

## Aktuelle Paketempfehlungen fuer Java 25

Hinweis: Die KI soll immer stabile aktuelle Versionen einsetzen (nicht veraltete APIs). Wenn Versionskonflikte auftreten, sollen BOMs priorisiert werden.

### XML/XSD Kern (bevorzugt JDK + gezielte Libraries)

- JDK 25 Standard-APIs:
  - javax.xml.stream (StAX)
  - javax.xml.parsers (DOM/SAX Factory)
  - javax.xml.validation (XSD-Validierung)
  - javax.xml.transform
- Empfehlung fuer robuste StAX-Implementierung:
  - com.fasterxml.woodstox:woodstox-core
- Optional fuer JAXB-Binding (falls verwendet):
  - jakarta.xml.bind:jakarta.xml.bind-api (4.x)
  - org.glassfish.jaxb:jaxb-runtime (4.x)

### Daten und Serialisierung

- com.fasterxml.jackson.core:jackson-databind
- com.fasterxml.jackson.datatype:jackson-datatype-jsr310

### Logging

- org.slf4j:slf4j-api
- ch.qos.logback:logback-classic

### Tests

- org.junit.jupiter:junit-jupiter
- org.assertj:assertj-core

### Optional fuer CLI-Orchestrierung

- info.picocli:picocli

### Versionsstrategie (Pflicht)

- Keine Legacy-Javax-Altbibliotheken einmischen, wenn Jakarta-Varianten im Einsatz sind.
- Abhaengigkeiten ueber BOM oder zentrale Version-Properties steuern.
- Build mit Dependency-Updates automatisierbar halten (z. B. Renovate/Dependabot).

## Sicherheitsvorgaben fuer XML-Verarbeitung (Pflicht)

Die KI muss XXE- und Entity-Angriffe unterbinden:

- Externe Entities deaktivieren
- DTD-Verarbeitung deaktivieren (wo nicht benoetigt)
- Sichere Parser-Features aktivieren

Beispielprinzip:

- setFeature(`"http://apache.org/xml/features/disallow-doctype-decl"`, true)
- setFeature(`"http://xml.org/sax/features/external-general-entities"`, false)
- setFeature(`"http://xml.org/sax/features/external-parameter-entities"`, false)

## Modellierungsregeln (Pflicht)

### 1. Interne Zwischenmodelle verwenden

Direkte API-DTO -> XBRL XML Serialisierung ist verboten.

Pflichtmodelle:

- ReportingEnvelope
- ReportingEntity
- ReportingPeriod
- ContextKey
- UnitDef
- FactValue
- XbrlFact

### 2. Kontext-Deduplizierung

Identische Kontexte muessen nur einmal erzeugt werden.

Kontextschluessel mindestens aus:

- entity identifier
- period start/end oder instant
- dimensions map

### 3. Enumeration-Handling

- Nur taxonomiekonforme Werte zulassen
- Keine freien Uebersetzungen als technische Werte
- Label und technischer Member-Wert strikt trennen

### 4. Dimensions-Handling

- Nur zulaessige Axis/Member-Kombinationen
- Typed dimensions strikt validieren
- Ungueltige Kombinationen frueh als Fehler melden

## Bestehende Umsetzungsaufgaben als Wartungsreihenfolge

Neue Arbeiten sind in dieser Reihenfolge zu pruefen:

1. Betroffenes Profil und Taxonomiepaket bestimmen.
2. Vorhandene Input-, Mapping-, Scope- und Layout-Kette untersuchen.
3. Modell, Mapping und Serializer nur im notwendigen Umfang anpassen.
4. Kontext-Deduplizierung, Enumeration und Dimensionen regressionssicher pruefen.
5. XBRL- und iXBRL-Ausgabe erzeugen.
6. Java-Tests, statische Analyse und Coverage ausfuehren.
7. Arelle-XBRL/iXBRL und Viewer-Export strikt pruefen.
8. Taxonomie-, Vergleichs- und Assurance-Artefakte bei betroffenen Aenderungen aktualisieren.
9. Statusdokumentation und Leseanleitungen synchronisieren.

## Pflicht-Dateien, die bei Aenderungen konsistent bleiben muessen

Mindestens:

- Mapping-Konfiguration (z. B. YAML/JSON)
- `mapping/report-layout-map.json`
- Fiktive JSON-Testdatei mit Datenpunkt und Auspraegung fuer einen Bericht
- Beispiel-Inputdaten (Mock API Payload)
- erzeugte Beispiel-XBRL-Instanz
- `templates/report-base.xhtml`
- `templates/assets/report.css`
- `templates/assets/report.js`
- erzeugtes iXBRL-XHTML fuer die Datenannahmestelle
- Arelle-Validierungsreport
- interaktive HTML-Ausgabe aus dem Arelle iXBRL-Viewer-Plugin
- Testfaelle fuer Mapping, Enumeration, Dimensionen

## Qualitaetsgate (Pflicht)

Ein Bericht gilt nur als erfolgreich, wenn:

- technische Generierung ohne Exception durchlaeuft,
- Arelle-Validierung keine kritischen Fehler liefert,
- alle Pflichtfakten vorhanden sind,
- Enumerationen und Dimensionen regelkonform sind,
- das iXBRL-XHTML aus dem Musterbericht valide erzeugt wurde,
- die Viewer-Konvertierung in interaktive HTML erfolgreich war,
- Ergebnis inklusive Versionen nachvollziehbar protokolliert ist.

## Arelle-Integration

Der vorhandene Prozess zum Aufruf von Arelle darf bei Aenderungen nicht vereinfacht
oder umgangen werden.

Beispielkommando:

```bash
arelleCmdLine \
  --file report-instance.xml \
  --validate \
  --packages ./ \
  --logFile arelle-validation.log \
  --logFormat text
```

Pflichtverhalten:

- Exit-Code auswerten
- Log parsen
- Fehlerklassen bilden (fatal/error/warning)
- Build bei Fehlern stoppen

### Arelle iXBRL-Viewer-Integration (Pflicht)

Der vorhandene Viewer-Schritt fuer iXBRL muss erhalten bleiben.

Beispielkommando (Arelle-Installation abhaengig):

```bash
arelleCmdLine \
  --plugins iXBRLViewerPlugin \
  --file report-ixbrl.xhtml \
  --save-viewer report-interaktiv.html
```

Wichtiger Hinweis fuer die KI:

- CLI-Optionen koennen je Arelle-Version und Plugin-Distribution leicht variieren.
- Die Implementierung muss daher plugin-faehig und konfigurierbar sein.
- Pflicht ist ein automatisierter Schritt, der aus iXBRL-XHTML eine interaktive HTML-Sicht erzeugt.

## Teststrategie (Pflicht)

- Mapping-Tests fuer kritische Felder
- Enumeration-Tests (valid/invalid)
- Dimensions-Tests (valid/invalid)
- End-to-End-Test: API -> XBRL -> Arelle
- End-to-End-Test iXBRL: API -> iXBRL XHTML (Musterbericht) -> Arelle
- Viewer-Test: iXBRL XHTML -> interaktive HTML via Arelle Plugin
- Regressionstest mit Referenzdaten
- Fruehtest mit fiktiver JSON: Datenpunkt/Auspraegung -> XBRL-Instanz -> Arelle

## Definition of Done fuer Aenderungen

Die Umsetzung ist fertig, wenn:

- der betroffene Pipeline-Lauf reproduzierbar funktioniert,
- die betroffenen Beispielberichte technisch erfolgreich validiert wurden,
- iXBRL-XHTML aus dem Musterbericht technisch validiert wurde,
- im Strict-Modus eine interaktive HTML-Berichtssicht erzeugt wurde,
- alle Pflichttests gruen sind,
- technische Dokumentation zur Ausfuehrung vorliegt,
- Konfigurationen fuer Taxonomieversion und Mappingversion getrennt bleiben,
- technische Validierung nicht als fachliche oder regulatorische Freigabe dargestellt wird.

## Output-Format fuer die KI

Die KI soll pro Iteration liefern:

1. Welche Dateien wurden erstellt/geaendert
2. Welche Architekturentscheidung wurde getroffen
3. Welche Tests hinzugefuegt wurden
4. Ergebnis des Arelle-Laufs
5. Offene Risiken oder Folgeaufgaben

## Wichtige Implementierungshinweise

- UTF-8 durchgaengig verwenden
- Deterministische Reihenfolge bei XML-Ausgabe einhalten
- Namespace-Management zentralisieren
- Keine stillen Fallbacks bei Mappingfehlern
- Fehler frueh und explizit machen

## Kurzauftrag fuer eine Coding-KI

Warte und erweitere die bestehende Java-25-Referenzpipeline. Nutze die vorhandenen
Profil-, Mapping-, Kontext-, Serializer-, Arelle-, Viewer- und Assurance-Komponenten.
Ergaenze nur nachvollziehbare und getestete Funktionen; trenne fachliche Abdeckung
immer von technischer Validierung und regulatorischer Freigabe.
