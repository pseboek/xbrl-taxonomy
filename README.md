# ESRS Set 1 und Revised Draft – XBRL/iXBRL, Visualisierungen und Arelle

[![CI](https://github.com/pseboek/xbrl-taxonomy/actions/workflows/ci-xbrl-ixbrl-java.yml/badge.svg?branch=main)](https://github.com/pseboek/xbrl-taxonomy/actions/workflows/ci-xbrl-ixbrl-java.yml)

Diese Referenzpipeline erzeugt aus Beispieldaten XBRL und Inline XBRL. Die HTML-Ansichten helfen beim Vergleich der Taxonomien, beim Mapping und bei der Prüfung von Berichten. **Eine technische Validierung belegt weder CSRD-Vollständigkeit noch ESEF-Konformität.** Der Revised Draft ist ein Entwurf.

| Profil | Taxonomie | Lokaler Ausgabeordner |
| --- | --- | --- |
| `set1` (Standard) | ESRS Set 1 | `output/2023-12-22/` |
| `draft` | [Revised ESRS Draft, September 2026](md-files/REVISED_ESRS_TAXONOMY_PROJEKTUEBERBLICK.md) | `output/2026-08-30/` |

**Entwicklung und Betrieb:** [Architektur und Datenfluss](md-files/PROJEKTSTRUKTUR.md#architektur-der-berichtserzeugung) · [Betrieb und Fehlerdiagnose](md-files/ANLEITUNG_START_MAVEN_TESTS_TEMPLATE.md#betriebsdiagnose) · [ESRS-Abdeckung je Standard](md-files/CHECKLISTE_STATUS_XBRL_IXBRL_JAVA.md#j-abdeckung-der-beispielprofile)

## Gemeinsames Startportal

**Qualitätsdashboard:** `pwsh -File .\scripts\quality-dashboard.ps1` liest vorhandene Messungen unter `target` (JaCoCo, PIT und `coverage.xml`). Mit `-CheckReports` führt es zusätzlich die Browserprüfungen und den Arelle-Roundtrip aus; dafür sind die vollständigen lokalen Berichte und die aktivierte Testumgebung erforderlich. Danach `python -B scripts\start_portal.py` ausführen, um `output/quality.html` im Startportal zu verlinken. Lokale Messungen können aus unterschiedlichen Läufen stammen. Das CI-Artefakt `quality-dashboard` verwendet dagegen die Jobstatus und verfügbaren Berichte eines einzelnen Workflow-Laufs.

`output/index.html` bündelt Set 1, Revised Draft und den Vergleich. Die Suche kombiniert Begriffe wie `Draft OIM`. Fehlende Ausgaben und Viewer-Ersatzdateien sind nicht anklickbar. Das Portal funktioniert offline und zeigt den Stand der letzten Erzeugung.

```powershell
# Nur die Navigation aktualisieren und öffnen (Python 3.12, PowerShell ab 7.3)
pwsh -File .\scripts\start-portal.ps1 -PortalOnly

# Beide Beispielberichte und alle Ansichten neu erzeugen und öffnen
pwsh -File .\scripts\start-portal.ps1
```

Der [Vollständige Lauf](scripts/start-portal.ps1) benötigt die [Umgebung für beide Profile](#beide-profile-mit-allen-ansichten-erzeugen) mit Java, Maven, Arelle und Viewer-Plugin. **Er überschreibt die generierten Ausgaben** und ergänzt die Assurance-Historie. Wichtige Daten vorher sichern. Externe ESEF-Referenzberichte werden nicht heruntergeladen. `-NoOpen` unterdrückt den Browserstart. Ohne PowerShell erstellt `python -B scripts\start_portal.py` nur die Startseite.

## Schnellstart: einen Bericht und die Java-Ansichten öffnen

Im Projektstamm in einer frischen PowerShell starten. Benötigt werden JDK 25 und Maven 3.9+. Der erste Build lädt Abhängigkeiten. Die [Ausgaben](output/README.md) sind nicht im Checkout enthalten. Bestehende Berichte und Logs desselben Profils werden überschrieben – vorher sichern.

```powershell
$env:PIPELINE_PROFILE = "draft"
$env:SKIP_ARELLE = "true"
$env:SKIP_TAXONOMY_VISUALIZATION = "false"
mvn -B compile exec:java
if ($LASTEXITCODE -ne 0) { throw "Pipeline fehlgeschlagen" }
Start-Process .\output\2026-08-30\taxonomy-visualization.html
Start-Process .\output\2026-08-30\taxonomy-visualization-dashboard.html
```

Für Set 1 `draft` durch `set1` und das Ausgabedatum durch `2023-12-22` ersetzen. Die 30 Java-Ansichten für Set 1 belegen im Beispiel zusammen rund 81 MB. Der Tree baut Rollen beim Öffnen auf; Suche und Filter durchsuchen auch geschlossene Zweige. Nur Berichte nötig? Vor dem Lauf `$env:SKIP_TAXONOMY_VISUALIZATION = "true"` setzen.

**Ohne Arelle** entstehen `report-instance.xml` und `report-ixbrl.xhtml`, aber die Logs enthalten nur „Arelle skipped.“ und `report-interaktiv.html` ist kein Plugin-Export. Für geprüfte Beispielberichte den [Strict-Lauf](#strict-production-gate) verwenden.

## Beide Profile mit allen Ansichten erzeugen

Für die vollständige Auswertung Python 3.12 verwenden. `arelleCmdLine` muss für das folgende Beispiel im PATH liegen. Das Windows-Bundle allein installiert kein Python-Modul. `tinycss2` wird für das ESEF-Plugin benötigt, `bottle` für den Viewer.

```powershell
python -m venv .venv
.\.venv\Scripts\Activate.ps1
python -m pip install -r requirements.txt
arelleCmdLine --version

# 1. Beide Berichte mit echten Arelle-Logs erzeugen, große HTML-Exporte noch auslassen.
$env:SKIP_TAXONOMY_VISUALIZATION = "true"
foreach ($profile in "set1", "draft") {
    $env:PIPELINE_PROFILE = $profile
    .\scripts\run-strict-production-gate.ps1 -ArelleCmd "arelleCmdLine" -ArelleVersion "2.48.1"
    if ($LASTEXITCODE -ne 0) { throw "Strict-Lauf fehlgeschlagen: $profile" }
}
$env:SKIP_TAXONOMY_VISUALIZATION = "false"

# 2. Offline-Seiten erstellen. Assurance benötigt lokale Taxonomien oder einen gefüllten Arelle-Cache.
foreach ($script in "reference_network.py", "esrs_views.py", "assurance\run.py") {
    python -B ".\scripts\$script"
    if ($LASTEXITCODE -ne 0) { throw "Auswertung fehlgeschlagen: $script" }
}
```

### 3. Java-Ansichten und Verknüpfungen aktualisieren

Diese Befehle funktionieren auch separat, ohne Berichte, Logs oder Assurance-Historien neu zu schreiben. Ohne Argumente startet der Berichtslauf; der einzige Unterbefehl ist `visualizations`. Unbekannte Befehle brechen vor dem Schreiben ab. Nach Änderungen an Java oder Klassenpfadvorlagen zuerst kompilieren. Bei Set 1 sind die inneren einfachen Anführungszeichen wegen der Leerzeichen wichtig.

```powershell
mvn -B compile
if ($LASTEXITCODE -ne 0) { throw "Build fehlgeschlagen" }
mvn -q exec:java "-Dexec.args=visualizations mapping\map-esrs-2023-12-22.json mapping\report-layout-map.json 'specifications\ESRS Set 1 XBRL Taxonomy' output\2023-12-22\taxonomy-visualization.html"
if ($LASTEXITCODE -ne 0) { throw "Export Set 1 fehlgeschlagen" }
mvn -q exec:java '-Dexec.args=visualizations mapping\map-esrs-2026-08-30.json mapping\report-layout-map.json specifications\Revised-ESRS-Draft-XBRL-Taxonomy-September-2026 output\2026-08-30\taxonomy-visualization.html'
if ($LASTEXITCODE -ne 0) { throw "Export Draft fehlgeschlagen" }
Start-Process .\output\2023-12-22\taxonomy-visualization.html
Start-Process .\output\2026-08-30\taxonomy-visualization-dashboard.html
Start-Process .\output\comparison\index.html
Start-Process .\output\2026-08-30\assurance\index.html
```

Java erzeugt pro Profil **30 HTML-Seiten**: 28 Fachansichten, Übersicht und Dashboard. Beide Einstiege verlinken bis zu **43 Ziele**: 28 Fachansichten plus Referenznetz, Vergleichsportal, zwölf Vergleichsansichten und Assurance Center. Fehlende optionale Dateien werden beim Export ausgelassen. Nach späterer Ergänzung oder Entfernung Schritt 3 wiederholen.

| Thema | Leitfrage | Beispiele |
| --- | --- | --- |
| Struktur · Blau | Wie hängen Konzepte und Dateien zusammen? | Tree, Hypercube, Referenznetz |
| Quality · Violett | Was muss ich prüfen? | Validation, Breaking Changes, Assurance Center |
| Coverage · Türkis | Welche Angaben deckt mein Mapping ab? | Matrix, Report Coverage, Migration Sankey |

Die Übersicht springt über die Themenlinks zu den Gruppen. Im Dashboard kombiniert die Suche den Text mit allen ausgewählten Themen. Ohne Auswahl sind alle Themen aktiv. „Filter speichern“ und „Filter laden“ nutzen den lokalen Browserspeicher. Suche nach `offline` für die optionalen Ziele.

Weiterlesen: [Fachansichten](md-files/README_VISUALISIERUNGEN.md) · [Referenznetze](#offline-referenznetze) · [Vergleich](#esrs-vergleichsportal) · [Assurance](#assurance-mit-arelle) · [Tests](#build--und-testbefehle) · [Architekturdiagramm](files/diagram.png)

## Offline-Referenznetze

`python scripts/reference_network.py` (Python 3.10+, nur Standardbibliothek) erzeugt unabhängig vom Maven-Lauf zwei eigenständige HTML-Seiten:

- `output/2023-12-22/taxonomy-reference-network.html` – ESRS Set 1
- `output/2026-08-30/taxonomy-reference-network.html` – Revised ESRS Draft

Die Seiten lassen sich direkt im Browser öffnen. Grundlage sind alle XML- und XSD-Dateien unter `META-INF/` und `xbrl.efrag.org/` der offiziellen Pakete, ohne Download-Caches. Interne Verweise werden über relative Pfade und den XML-Katalog auf Dateien aufgelöst, externe HTTP(S)-URLs inklusive Fragmenten bleiben einzeln sichtbar. URI-Kennungen (z. B. Rollen und Namensräume) sind separat filterbar. Eine Verbindung bündelt alle Vorkommen je Quelle und Ziel.

Die Suche und der Domainfilter zeigen Treffer mit ihren direkten Nachbarn innerhalb der aktiven Knotentypen. Ein Klick auf einen Knoten oder Listeneintrag zeigt alle eingehenden und ausgehenden Verweise unabhängig von den Filtern, inklusive Häufigkeiten. Mit „Übersicht“ geht es zur gefilterten Ansicht zurück. Erst das Öffnen einer externen URL benötigt eine Netzwerkverbindung.

## ESRS-Vergleichsportal

`python scripts/esrs_views.py` (Python 3.10+, Standardbibliothek) erzeugt `output/comparison/index.html` und eigenständige Offline-Seiten für beide Taxonomien. Der Einstieg verlinkt alle verfügbaren Ansichten. Die nummerierten Skripte unter `templates/esrs/` teilen eine HTML-Vorlage; ihre erste Zeile enthält Titel, Beschreibung und zusätzlich benötigte Datenfelder.

Das Evolution Dashboard vergleicht Paketkennzahlen und gruppiert XSD-Elemente nach Art, Typ, Periode oder Standard. Standardzuordnungen aus Rollen und Referenzen können mehrfach vorkommen; ein Rückgang technischer Elemente ist kein Maß für entfallene Berichtspflichten.

Concept 360° verbindet XSD-Deklarationen, Labels, direkte Beziehungen, Referenzen, Formula-Fundstellen und Projektfelder. Vorhandene `output/<datum>/report-instance.xml` werden beim Generieren eingebettet; die Seiten können also Berichtsdaten enthalten. Fehlende Instanzen werden gekennzeichnet.

Migration Sankey: gemeinsame Projektfelder haben Vorrang vor Kandidaten mit gleichem lokalem Namen oder eindeutigem Draft-Label derselben Elementart. Die Bänder zählen Zuordnungen, keine bestätigten Änderungen der Berichtspflicht. Ohne Treffer bleibt die Migration offen.

Sunburst: synchroner Drill-down nach Themenbereich, erstem Standard, Angabe, Typ und Element. Die Gewichtung kann auf Datenpunkte, Dimensionen, Mapping, Facts oder Referenzen umgestellt werden. Mehrfachzuordnungen werden für die Flächen nur einmal gezählt.

Die Treemap zeigt dieselbe Hierarchie als proportional geteilte Flächen je Taxonomie. Die absoluten Zahlen stehen an den Kacheln und in der Ergebnisliste.

Disclosure Navigator: nach Quelle und Angabe gruppierte Paragraphen mit Original-URLs, Projektfeldern und Instanzwerten. Set 1 und Draft verwenden `Number` und `Section` für ESRS-Referenzen in unterschiedlicher Reihenfolge.

Breaking Changes vergleicht technische Eigenschaften und lokal auflösbare Dimensions- und Enumeration-Members für Migrationspaare. Das ist eine Prüfliste, keine vollständige DTS-Validierung; externe Members und kombinierte Dimensionsbedingungen erfordern Arelle.

Fact Builder erstellt eine XML-Vorschau für einen einzelnen Datenpunkt. Lokale Achsen, typisierte Werte und Enumeration-Members dienen der Eingabehilfe. Die angebotenen Einheiten sind Beispiele, externe Domains werden nicht nachgeladen. Die Vorschau ersetzt keine Arelle-Prüfung.

Datatype & Unit Explorer: Vergleich der nicht abstrakten Items nach Typ, Kategorie oder Periodentyp. Die Einheitenansicht zählt dagegen einzelne Instanz-Facts.

Dimension Chord zählt für jedes Paar lokaler Achsen die gemeinsamen Hypercube-Rollen-Kombinationen. Klicks auf Knoten und Linien filtern die zugehörigen Netze.

Report Coverage: Der Trichter verknüpft Mapping, `requiredFields` der Projekt-Scopes, `fictive-esrs-input.json` bzw. `fictive-esrs-input-draft.json` und die lokale Instanz. Die Instanz wird zusätzlich unabhängig vom Beispiel-Scope gezählt. Die Werte belegen keine regulatorische Vollständigkeit.

Arelle Results liest beim Generieren `arelle-xbrl.log` und `arelle-ixbrl.log` aus beiden Ausgabeordnern. Laufzeiten und Meldungen stammen aus diesen lokalen Dateien, nicht aus einem neuen Validierungslauf. Unbekannte Codes bleiben unklassifiziert. Vor Weitergabe auf vertrauliche Log- und Berichtsdaten prüfen.

## Erweiterte Berichtserzeugung und Exporte

- [Java-API, Adapter und Corporate Design](md-files/esrs_taxo_assessment/Einschaetzung_Integration_XBRL_iXBRL.md): Das Maven-JAR kann ein Berichtsobjekt ohne JSON-Zwischendatei verarbeiten. Externe Ressourcen und Arelle bleiben separat bereitzustellen.
- [Dimensionen und Perioden](md-files/CHECKLISTE_STATUS_XBRL_IXBRL_JAVA.md): optionale Faktperioden und explizite oder typisierte ESRS-Dimensionen.
- [iXBRL-Layout](md-files/xbrl/Kapitel_03_iXBRL_Markup_und_Extensions.md): lokalisierte Zahlen und Datumswerte, Prozentwerte, NIL und Textblöcke. Transformationen über das Layout auswählen, keine vormaskierten Werte übergeben.
- [Excel-Import und Extension-Paket](md-files/xbrl/Kapitel_05_Code_und_Konfigurations_Kompendium.md): benötigt die Testabhängigkeiten einschließlich `openpyxl`.
- [Zusatzprüfungen für Artikel 8 und VSME](md-files/xbrl/Kapitel_02_CSRD_und_EFRAG_Taxonomie.md) mit lokal bereitgestellten Paketen und Berichten, keine weiteren Java-Erzeugungsprofile.

Nach beiden Strict-Läufen im Projektstamm:

```powershell
python -B scripts\assurance\export_oim.py output\2023-12-22\report-instance.xml output\2026-08-30\report-instance.xml
python -B scripts\report_package.py --date 2023-12-22
python -B scripts\report_package.py --date 2026-08-30
python -B scripts\browser_smoke.py --exports-only
```

Je Profil: [OIM-Explorer](md-files/xbrl/Kapitel_01_Grundlagen_und_Spezifikationen.md) unter `oim/report-oim.html` sowie [Paketprüfung und Explorer](md-files/xbrl/Kapitel_04_Arelle_OIM_und_Checkliste.md) unter `report-package/index.html`. Die vier Seiten werden zusätzlich zu den 82 bisherigen Browserseiten geprüft. Die Dashboards enthalten Berichtsdaten und gehören nicht in das Archiv.

## Technische Paketsignatur

Optional mit PowerShell 7: `.\scripts\package-signature.ps1 -Package $pfad -Certificate $zertifikat -Sign`
erzeugt neben der unveränderten Datei eine abgetrennte CMS-Signatur (`.p7s`).
`$zertifikat` ist ein vom Betreiber gewähltes X509Certificate2 mit privatem Schlüssel.
Ohne `-Sign` wird gegen das unabhängig bereitgestellte erwartete Zertifikat geprüft
(öffentlicher Teil genügt). Vorhandene Signaturen werden nicht überschrieben.
Keine Ketten-, Sperr- oder Zeitstempelprüfung, keine D6- oder eIDAS-Freigabe.
CI verwendet ausschließlich einen kurzlebigen Testschlüssel.

## Assurance mit Arelle

„Nicht geprüft“ bezeichnet fehlende Voraussetzungen, nicht eine fehlerfreie Prüfung. Die jeweilige Ansicht nennt die benötigten Optionen. Finanzaufstellungen benötigen ein separates ESEF-Filing (`--date`, `--esef`, `--profile`), Anchoring zusätzlich `--extension`. Die ESRS-Beispiele enthalten keine IFRS-Finanzaufstellungen.

Sind Ergebnisse des öffentlichen Referenzlaufs unter `output/esef-2025/` vorhanden, erzeugt der nächste Assurance-Lauf daraus separate HTML-Ansichten. Die Bereiche Finanzaufstellungen, ESEF-Paket und ESEF Conformance verlinken bei fehlenden eigenen Daten auf diese Referenzen. Die Daten werden nicht in den aktuellen Prüfbericht übernommen. Für Demo-Links zu Artikel 8, Wesentlichkeit und Disclosure-Matrix den synthetischen Draft-Lauf vor dem normalen Lauf erzeugen. Anschließend die Java-Visualisierungen neu erzeugen, damit `taxonomy-visualization.html` oben Direktlinks zu den vorhandenen Assurance-Seiten und zum Referenznetz enthält.

```powershell
python -B scripts\assurance\run.py --help
python -B scripts\assurance\run.py --date 2026-08-30 --inputs scripts\assurance\synthetic.json
Start-Process .\output\2026-08-30\assurance\synthetic\index.html
```

Nach Erzeugung beider Beispielberichte: `python -B scripts/assurance/run.py` mit Python 3.12 und `arelle-release==2.48.1`. Optional `--date 2026-08-30`, `--output <Ausgabewurzel>` und wiederholt `--package <lokales Taxonomiepaket>`. Arelle arbeitet offline; die erforderlichen Taxonomien müssen im Cache oder als Pakete vorliegen. Strukturierte Meldungen samt Original-Logs stehen unter `output/<datum>/assurance/results.json`. Nur vertrauenswürdige lokale Eingaben verwenden. Ergebnisse können vertrauliche Berichts- und Pfaddaten enthalten.

Die Offline-Ansicht `output/<datum>/assurance/index.html` enthält Filter, Suche, JSON-Export, Modell-, Fact- und DTS-Explorer. Der nächste Java-Visualisierungsexport nimmt das Center in Übersicht und Dashboard auf. Die Prüfung ist eine zusätzliche Analyse, kein Ersatz für den Produktions-Gate oder eine regulatorische Freigabe.

ESEF: zusätzlich `tinycss2` installieren. Mit `--date <ESRS-Datum> --esef <lokales Paket> --profile esef-2024` wird ein separates Filing durch `validate/ESEF` geprüft. Das Datum wählt den ESRS-Vergleichsbericht, **nicht** das regulatorische Jahr. Zulässige Profile über `arelleCmdLine --plugins validate/ESEF --disclosureSystem help --disablePersistentConfig` bestimmen. Keine Übertragung der IFRS-Regeln auf ESRS. Leere Berechnungslisten bedeuten keine auswertbaren Beziehungen im geladenen DTS, nicht bestandene Prüfungen.

`--extension <Namespace-URI>` je Emittentenschema ergänzen, um direkte wider-narrower-Beziehungen in beiden Richtungen und die Verwendung der Erweiterungen zu prüfen. Ohne Namespace wird keine Extension-Klassifikation geraten.

ESEF-Conformance: `--suite <Testindex.xml> --date <Datum> --profile <Profil>` führt die Suite mit dem ESEF-Plugin aus. Für kleine, eigenständige Tests ohne verschachtelte Pakete alternativ eine ZIP-Datei mit `index.xml` im Stammverzeichnis übergeben. Dieser Weg liest das Archiv im Speicher und vermeidet die `ResourceWarning` des Arelle-Plugins bei losen Dateien. Für die offizielle ESMA-Suite mit eingebetteten Berichten den folgenden Referenzlauf verwenden. Soll/Ist und Status pro Variante sind von der Filing-Prüfung getrennt.

### Öffentliche ESEF-Referenzläufe (optional)

```powershell
# Erstlauf: fehlende Archive herunterladen und lokal validieren
python -B scripts\assurance\esef_reference.py --download
# Wiederholung ohne Netzwerk, mit sechs parallelen Prozessen
python -B scripts\assurance\esef_reference.py --workers 6
Get-Content .\output\esef-2025\summary.json
```

Der [Referenzlauf](scripts/assurance/esef_reference.py) benötigt Python 3.12, Arelle 2.48.1 und `tinycss2`, aber keinen vorherigen ESRS-Bericht. `--workers 1` bis `--workers 8` steuert die Anzahl unabhängiger Arelle-Prozesse für die 68 ESMA-Testgruppen. Standard: höchstens sechs, begrenzt durch die Anzahl logischer CPUs. Bei knappem Arbeitsspeicher den Wert reduzieren. Arelle unterstützt keine gleichzeitigen Sitzungen in mehreren Threads desselben Prozesses. Das Hauptprogramm sammelt die Ergebnisse in Indexreihenfolge und prüft anschließend die zwei großen Berichte nacheinander.

Die Dateien bleiben lokal unter `output/esef-2025/`, getrennt von der ESRS-Historie und von CI. Nicht zwei Läufe gleichzeitig im selben Ausgabeordner starten. Die Nutzungsbedingungen der jeweiligen Anbieter gelten.

Die [Offline-Tests](scripts/assurance/test_esef_reference.py) prüfen mit synthetischen Archiven und simulierten Arelle-Ergebnissen die Prüfsummen, zulässige Prozesszahlen, Reihenfolge und Fehlerauswertung. Sie ersetzen den öffentlichen Referenzlauf nicht.

- [ESMA-Suite 2025](https://www.esma.europa.eu/issuer-disclosure/electronic-reporting): 191 Inline-XBRL-Varianten (`esef-2025`) und 24 XHTML-Varianten (`esef-unconsolidated-2025`). Arelle vergleicht die erwarteten Codes einschließlich Warnungen mit den tatsächlichen Meldungen (`match-any`). Bei negativen Testfällen sind Fehler beabsichtigt. Maßgeblich ist der Status jeder Variante, nicht die Summe der Fehlermeldungen.
- [Öffentliche Berichte](https://filings.xbrl.org/) zum 31.12.2025: British American Tobacco (895 Facts) und Lloyds Banking Group (1.112 Facts). Diese Zahlen sind technische Vergleichswerte für genau diese Paketversionen. Warnungen getrennt prüfen. Der Lauf bestätigt keine rechtliche Konformität.
- Der Download nutzt ESMA, den öffentlichen Arelle-Testdatenbestand, XBRL International und filings.xbrl.org. Die SHA-256-Werte der Suite und der beiden Berichte sind festgelegt. Bei einer Abweichung zuerst die Quelle prüfen.
- `summary.json` enthält die Zusammenfassung, `inline_xbrl.json` und `pure_xhtml.json` das Soll/Ist pro Testfall, `<LEI>.json` die Berichtsdaten. Die Dateien werden bei Wiederholung ersetzt. Fehlgeschlagene, doppelte oder unvollständige Tests, `IOerror` trotz erwartetem Fehlercode, Berichtsfehler und abweichende Fact-Zahlen ergeben einen Exitcode ungleich null.

### Fachliche Prüfungen und Nachweise

Vor dem Start von Arelle und dem Schreiben von Nachweisen prüft die Assurance den [Prüfplan](schemas/assurance-plan.schema.json) und die [Regeln](schemas/assurance-rules.schema.json) gegen ihre JSON-Schemas. Strukturfehler nennen Datei und JSON-Pfad. Bei bestehenden Installationen `python -m pip install -r requirements.txt` wiederholen.

Interne Plausibilität: `--rules <JSON>` ersetzt die versionierten Beispiele in `scripts/assurance/rules.json`. Je ESRS-Datum sind `minimum` mit `limit` und `sum` mit `parts` (Liste lokaler Konzeptnamen) möglich. Summen setzen eindeutige Komponenten, identische Entity, Periode, Dimensionen und Einheit voraus und berücksichtigen Rundungsintervalle.

Optionaler Prüfplan: `--date 2026-08-30 --inputs scripts/assurance/synthetic.json` zeigt ausdrücklich synthetische Beispieldaten. Eigene JSON-Dateien müssen zum Datum passen. `disclosures` enthält Standard, Angabe, Paragraph, lokales Konzept und dokumentierte Anwendbarkeit (`anwendbar`, `nicht anwendbar`, `nicht wesentlich`, `Übergang`, `freiwillig`, `offen`). Keine automatische Ableitung einer Berichtspflicht.

`topics` im Prüfplan liefert IRO, Verantwortliche und beide Wesentlichkeitswerte von 0 bis 5. Die interaktive Matrix verknüpft diese mit Planzeilen desselben Standards.

`article8` prüft pro KPI (Turnover/CapEx/OpEx) die Summe gegenseitig ausschließender Tätigkeitsbeträge in einer Währung und die importierten DNSH-/Mindestschutzangaben für als konform klassifizierte Aktivitäten. Kein Nachweis der technischen Bewertungskriterien.

Für den IFRS-Abgleich zusätzlich zum ESEF-Filing im Prüfplan `pairs` als Liste von Objekten mit `esrs` (lokaler Name), `ifrs` (Clark-Name `{Namespace}Konzept`) und optionaler absoluter `tolerance` angeben. Nur fachlich vergleichbare Beträge auswählen. Abweichende Aspekte führen zur manuellen Prüfung, nicht zu automatischer Umrechnung.

Jeder abgeschlossene Lauf ergänzt `assurance/history/` um eine UTC-Zusammenfassung. Prüfpläne mit `"synthetic": true` landen separat unter `assurance/synthetic/`, einschließlich eigener Historie und gekennzeichneter HTML-Seite.

`assurance/evidence/<Run-ID>.json` archiviert je Lauf Ergebnisse, Regelkonfiguration, Git-Revision, Arelle-Version und Prüfsummen lokaler Eingaben. Es handelt sich nicht um ein revisionssicheres Archiv. Remote-URIs ohne lokalen Dateipfad sind nicht gehasht; Originaldateien und vollständige Suite separat sichern.

Issue Workbench: Status, Zuständigkeit und Kommentare im Browser bearbeiten, Filter aufheben und JSON exportieren. Beim nächsten Öffnen über den Dateiimport wieder einlesen. Die Zuordnung nutzt eine ID aus Datum, Kategorie und vollständigem Befund; geänderte Befunde erhalten neue IDs. Bearbeitung verändert die Prüfnachweise nicht.

Regression vergleicht Befund-IDs und Anzahlen mit dem letzten archivierten Lauf desselben Profils und Modulumfangs. `--fail-on-new` liefert bei fehlender Baseline oder neuen/häufigeren Befunden Exit 2. Auch ein fehlgeschlagener Vergleich wird archiviert; das ist kein Freigabe-Gate für unverändert bestehende Fehler. Tests: `python -B -m unittest discover -s scripts/assurance`.

Der druckbare Managementbericht ist die Startansicht des Centers. Die Kennzahlen zählen Meldungen, Fact-Vorkommen, Konfliktgruppen und Abgleich-Differenzen (auch unterschiedliche Mehrfachauszeichnungen). Über „Details“ gelangt man zur jeweiligen Auswertung. Nicht geprüfte Module werden nicht als bestanden gewertet.

## Strict Production Gate

Für ein einzelnes Profil `set1` oder `draft` wählen. Das Skript prüft die Arelle-Version, startet `mvn -B verify` und anschließend die Berichtspipeline mit Arelle-Validierung und verpflichtendem Viewer-Plugin.

```powershell
$env:PIPELINE_PROFILE = "set1"
.\scripts\run-strict-production-gate.ps1 -ArelleVersion "2.48.1"
```

Das Draft-Profil waehlt Eingabedaten, Mapping, Mapping-Scope, Taxonomie und Output gemeinsam aus. Damit
werden Mischkonfigurationen aus Set-1-Mapping und Draft-Taxonomie verhindert. Einzelne Pfade koennen weiterhin
ueber `PIPELINE_*`-Umgebungsvariablen ueberschrieben werden.

Nur die Draft-Taxonomie validieren: Der folgende Aufruf prüft `esrs.xsd`, den einzigen aktiven Einstiegspunkt im [Paketmanifest](specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/META-INF/taxonomyPackage.xml#L15). Der alternative Eintrag für `esrs-core.xsd` ist in den Zeilen 17–20 vollständig auskommentiert. Die Datei wird daher für diesen Einstieg nicht benötigt. Ihr Fehlen ist kein Paketfehler.

```powershell
./scripts/validate-taxonomy.ps1 `
  -TaxonomyRoot "specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026" `
  -EntryPoint "specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/xbrl.efrag.org/taxonomy/esrs/2026-08-30/esrs.xsd" `
  -ArelleVersion "2.48.1"
```

## Java-Ansichten im Detail

Danach findest du die Set-1-Dateien unter `output/2023-12-22/`. Draft-Visualisierungen liegen unter `output/2026-08-30/`:

- `taxonomy-visualization.html` als Startseite/Index
- `taxonomy-visualization-tree.html` fuer Hierarchie + Drilldown
- `taxonomy-visualization-graph.html` fuer den interaktiven Dependency-Graph
- `taxonomy-visualization-layer.html` fuer Layer-Analyse mit aufklappbaren Unterelementen
- `taxonomy-visualization-matrix.html` fuer Konzept- und Mapping-Analyse
- `taxonomy-visualization-flow.html` fuer die Prozess-/Journey-Sicht
- `taxonomy-visualization-hypercube.html` fuer dimensionale Analyse (Hypercubes, Achsen, Domains, Member)
- `taxonomy-visualization-hypercube-3d.html` fuer interaktive 3D-Navigation durch Hypercubes und Dimensionen
- `taxonomy-visualization-coverage.html` fuer Abdeckungsanalyse (Mapping/Layout/Enumeration/Dimensionen)
- `taxonomy-visualization-enumeration.html` fuer Enumeration-Domaenen und Allowed Values
- `taxonomy-visualization-reference.html` fuer Konzept-zu-ESRS-Referenzen (Traceability)
- `taxonomy-visualization-calculation.html` fuer Calculation- und Formula-Dependency-Analyse
- `taxonomy-visualization-intersection.html` fuer Dimensionspaar-Kombinationen je Hypercube
- `taxonomy-visualization-validation.html` fuer Rule-Dependency-Analyse (Formula-Dateien -> Konzepte)
- `taxonomy-visualization-allocation.html` fuer Section-zu-Placeholder-zu-Konzept-Zuordnung
- `taxonomy-visualization-stats.html` fuer Linkbase-Edge-Statistik und Struktur-Hinweise
- `taxonomy-visualization-complexity.html` fuer gewichtete Komplexitaetsanalyse je Konzept
- `taxonomy-visualization-impact-heatmap.html` fuer Konzept-x-Section-Impactanalyse mit filterbarer Heatmap-Tabelle
- `taxonomy-visualization-hypercube-dimension-inventory.html` fuer filterbare Inventarsicht je Hypercube-Achse (Domains, Members, Defaults)
- `taxonomy-visualization-mapping-flow.html` fuer Feld-zu-Konzept-zu-Hypercube-Flowanalyse mit Filtern
- `taxonomy-visualization-concept-backlog.html` fuer priorisierte Konzept-Backlog-Analyse
- `taxonomy-visualization-scope-period-analysis.html` fuer Sicht auf Section/Periode/Einheit
- `taxonomy-visualization-rule-coverage-matrix.html` fuer Formula-Datei-zu-Konzept-Abdeckung
- `taxonomy-visualization-intersection-risk.html` fuer Risiko-Ranking von Dimensionspaaren
- `taxonomy-visualization-traceability-matrix.html` fuer Referenz/Feld/Placeholder-Traceability
- `taxonomy-visualization-dimension-cooccurrence.html` fuer Analyse haeufiger Dimensionspaarungen
- `taxonomy-visualization-default-member-quality.html` fuer Default-Member-Qualitaetschecks
- `taxonomy-visualization-enum-domain-validity.html` fuer Domain- und Allowed-Value-Uebersicht
- `taxonomy-visualization-external-schemas.html` fuer externe Schema-Namespaces, Typen und Substitution Groups
- `taxonomy-visualization-dashboard.html` als zentraler Einstieg mit globaler Suche/Filterung

## Wichtige Umgebungsvariablen

Die [Standardwerte](src/main/resources/pipeline-defaults.properties) gelten ohne Überschreibungen. PowerShell behält `$env:`-Werte bis zum Sitzungsende. Das Strict-Skript setzt `SKIP_ARELLE=false`, `FAIL_ON_VALIDATION_ISSUES=true` und `REQUIRE_VIEWER_PLUGIN=true`. Für einen unabhängigen Lauf eine neue Sitzung öffnen.

- `PIPELINE_PROFILE`: `set1` oder `draft`. Nur bei fehlender Variable gilt automatisch `set1`. Leere oder unbekannte Profile brechen den Lauf ab. Einzelpfade haben Vorrang vor den Profilpfaden.
- `PIPELINE_INPUT_JSON`, `PIPELINE_MAPPING_FILE`, `PIPELINE_MAPPING_SCOPE_FILE`, `PIPELINE_TAXONOMY_ROOT`: zusammenpassende Daten, Zuordnungen, Scope und Paketwurzel
- `PIPELINE_TEMPLATE_FILE`, `PIPELINE_LAYOUT_MAP`, `PIPELINE_OUTPUT_DIR`: Vorlage, Platzhalter und Ausgabeordner; die Vergleichsseiten erwarten die Standardordner.
- `ENFORCE_MAPPING_SCOPE` (Standard `true`): Mapping gegen den Projektscope prüfen
- `SKIP_TAXONOMY_VISUALIZATION` (Standard `false`): große Java-Ansichten im Berichtslauf auslassen
- `ARELLE_VERSION` (Standard `2.48.1`): Version für die Suche nach dem lokalen Windows-Bundle
- `ARELLE_DISCLOSURE_SYSTEM`: optionales Arelle-Prüfprofil
- `ARELLE_CMD`: Kommando/Pfad zur Arelle CLI
- `SKIP_ARELLE`: `true|false`
- `FAIL_ON_VALIDATION_ISSUES`: `true|false`
- `REQUIRE_VIEWER_PLUGIN`: `true|false`
- `IXBRL_VIEWER_PLUGIN`: Optionaler expliziter Plugin-Pfad
- `ARELLE_LOG_FORMAT`: Standardformat empfohlen. Der Java-Parser erwartet die englische Abschlussmeldung `[info] validated in … secs`. Fehlende, übersprungene oder nicht erkennbare Validierung gilt als Fehler.
- `ARELLE_INTERNET_CONNECTIVITY`: Optionaler Arelle-Modus, z. B. `offline` fuer reine Cache-Aufloesung ohne Netzwerkzugriff. Die Java-Berichtsvalidierung aktiviert auch die Einheitenprüfung (`--utr`); die Units Registry muss offline verfügbar sein.

Für die fünf Java-Schalter `SKIP_ARELLE`, `FAIL_ON_VALIDATION_ISSUES`, `REQUIRE_VIEWER_PLUGIN`, `ENFORCE_MAPPING_SCOPE` und `SKIP_TAXONOMY_VISUALIZATION` gelten `true` und `false` unabhängig von Groß-/Kleinschreibung. Leere oder nur aus Leerraum bestehende Werte bedeuten weiterhin `false`. Andere Werte brechen den Start ab. Für den Standardwert die Variable entfernen.

Das Strict-Gate und die Taxonomieprüfung vergleichen die von der CLI gemeldete Arelle-Version exakt mit der angeforderten Version. `2.48.10` erfüllt daher nicht die Anforderung `2.48.1`.

## Daten, Mapping, Templates

Zentrale Projektdateien:

- `src/main/resources/testdata/fictive-esrs-input.json`
- `mapping/map-esrs-2023-12-22.json`
- `mapping/map-esrs-2026-08-30.json`
- `mapping/scopes/esrs-draft-scope.json`
- `mapping/report-layout-map.json`
- `src/main/resources/testdata/fictive-esrs-input-draft.json`
- `templates/report-base.xhtml`
- `templates/assets/report.css`
- `templates/assets/report.js`

Die Pipeline kopiert die von der Vorlage referenzierten Dateien `assets/report.css` und `assets/report.js` in das jeweilige Ausgabeverzeichnis. Beim Weitergeben von iXBRL und Viewer den Ordner `assets` und für den Viewer auch `ixbrlviewer.js` mitnehmen.

Hinweise:

- Das Mapping steuert Konzept, Typ, Zeitraum, Einheit und Dimensionen.
- Eine Dimensionsachse darf je Fakt nur einmal vorkommen. Bei aktivierter Scope-Prüfung sind leere Scope-Objekte, unbekannte Schlüssel, ungültige Mindestzahlen und doppelte oder leere Feldnamen Fehler. Siehe [Scope-Schema](schemas/scope.schema.json).
- Einheiten in Mapping und `unitOverride` müssen exakt einem Schlüssel im [Einheitenkatalog](src/main/java/org/esrs/pipeline/xbrl/unit/UnitCatalog.java) entsprechen. Unbekannte Einheiten brechen die Faktenerzeugung ab. Für dimensionslose Verhältnisse `ratio` verwenden.
- Das Draft-Mapping deckt die direkt gegen die Revised-Taxonomie pruefbaren Felder des Draft-Beispielberichts ab.
  Nicht belegbare Set-1-Zuordnungen werden nicht automatisch uebernommen.
- Das Template liefert die XHTML/iXBRL-Basisstruktur.
- Das Layout-Mapping verknuepft Template-Placeholder mit Eingabefeldern.
- `PIPELINE_PROFILE=draft` setzt das versionskonsistente Draft-Profil; ohne Profil bleibt Set 1 der Standard.

## Build- und Testbefehle

```powershell
mvn -B verify
pwsh -File .\scripts\test-arelle-version.ps1
pwsh -File .\scripts\test-quality-dashboard.ps1
python -m pip install -r requirements-test.txt
python -B -Werror scripts\check_docs.py
python -B -m unittest discover -s scripts
python -B -m unittest discover -s scripts\assurance
```

`verify` prüft Java einschließlich Tests, JaCoCo (mindestens 95 % Zeilen und 75 % Zweige) und statischer Analyse. Der [CI-Workflow](.github/workflows/ci-xbrl-ixbrl-java.yml) prüft zusätzlich die Taxonomie-Einstiegspunkte für Set 1 (`esrs_all.xsd`) und Draft (`esrs.xsd`) sowie beide Berichtsprofile mit Arelle. Die Paketprüfung validiert Formula-Regeln, ohne sie auf einen leeren Bericht anzuwenden. Der separate Job `assurance-tests` führt die Python-Tests mit Python 3.12, Arelle und `tinycss2` aus. Externe ESEF-Referenzdaten sind nicht Bestandteil dieser Tests.

Der CI-Job `python-coverage` kombiniert die Messungen aus Dokumentationsprüfung, Unit-Tests, Offline-Ansichten, Roundtrip und synthetischer Assurance. Die gemeinsame Anweisungs- und Zweigabdeckung der Python-Skripte muss mindestens 93 % erreichen. Das Artefakt `python-coverage` wird vor der Schwellenprüfung hochgeladen. Es enthält `coverage.xml` und einen HTML-Bericht. Zum Anzeigen das gesamte Archiv entpacken und `coverage-html/index.html` öffnen. Ein Klick auf ein Modul zeigt die nicht ausgeführten Zeilen und Zweige.

Der Job `assurance-tests` erfasst mit `COVERAGE_PATCH=subprocess` auch die isolierten Arelle-Prozesse der Zusatzprofile. Nach `python -m coverage combine` prüft er für [supplementary.py](scripts/supplementary.py) separat mindestens 90 % Abdeckung.

Der Job `local-fast-path` prüft zusätzlich mit `mvn -B -ntp -Ppitest test-compile pitest:mutationCoverage`, ob die Tests gezielte Änderungen an `ContextBuilder` und `FactBuilder` erkennen. Für diese beiden Klassen verlangt PIT mindestens 95 % Mutation Score und 90 % Zeilenabdeckung. Der Bericht `target/pit-reports/index.html` ist im CI-Artefakt `pit-reports` enthalten. Das Profil ist beim normalen `mvn verify` nicht aktiv.

Der CI-Job `offline-views` erzeugt die HTML-Exporte separat ohne Arelle. Lokal zuerst beide Beispielberichte, danach die Vergleichsseiten, beide Referenznetze und alle Java-Ansichten erzeugen, zuletzt `python -B scripts\start_portal.py`. Einmal `python -m playwright install chromium --only-shell` ausführen, dann `python -B scripts\browser_smoke.py`. Chromium öffnet 76 Seiten ohne Netzwerk: das Startportal, das Vergleichsportal mit zwölf Vergleichsansichten, zwei Referenznetze und je Profil 28 Java-Fachansichten, Übersicht und Dashboard. Der Test prüft unter anderem Diagrammnavigation, XML-Vorschau, Faktzahlen, Filter, Konzeptverweise und TSV-Downloads und meldet JavaScript- und Konsolenfehler. Er ersetzt keine fachliche Sichtprüfung.

Die Tests direkt unter `scripts` prüfen das Referenznetz, die Datenaufbereitung für Vergleichsseiten und die [JSON-Schemas](schemas) für Berichtseingaben, Mapping, Layout, Scopes, Prüfpläne und Regeln. Die Java-Pipeline prüft auch eigene Eingaben, importierte Mappings, das Layout und den aktivierten Scope vor der Berichtsausgabe gegen die mitgelieferten Schemas. Nach Schemaänderungen `mvn compile` ausführen. Taxonomiezugehörigkeit und fachliche Regeln bleiben separate Prüfungen.

Nach beiden Strict-Läufen prüft die CI mit `python -B scripts\assurance\check_roundtrip.py` die erzeugten Beispielberichte offline im selben Arelle-Cache. Der Vergleich berücksichtigt Konzept, Entity, Zeitraum, Dimensionen, Einheit, Sprache, NIL, Wert und Genauigkeit. Zusätzlich zur vollständigen Tabelle dürfen Fakten einmal in der Übersicht erscheinen. Erwartete XBRL-/iXBRL-Anzahlen: Set 1 40/78, Draft 13/26. Bei absichtlichen Änderungen der Beispiele diese Erwartungen fachlich prüfen. Für eigene Berichte das Assurance Center verwenden.

Zusätzlich vergleicht `offline-views` 19 Screenshots mit versionierten PNGs. [Anleitung für den visuellen Vergleich](md-files/README_VISUALISIERUNGEN.md#visuelle-regressionstests) mit Testdaten, Toleranzen und Aktualisierung der Referenzen.

Der Strict-Job prüft sieben weitere Seiten in Chromium: beide iXBRL-Berichte, beide interaktiven Viewer und drei Assurance Center. Er prüft die Zahl der markierten Fakten im Viewer, öffnet alle Assurance-Panels und vergleicht den JSON-Download des Fact Explorers mit dem Analyseergebnis. Lokal nach beiden Strict-Läufen und der Chromium-Installation:

```powershell
python -B scripts\assurance\run.py
python -B scripts\assurance\run.py --date 2026-08-30 --inputs scripts\assurance\synthetic.json
python -B scripts\browser_smoke.py --reports-only
```

Einzeltests:

```powershell
mvn -Dtest=FactBuilderTest test
mvn '-Dtest=FactBuilderTest#shouldRejectInvalidNumericValue' test
mvn '-Dtest=TaxonomyVisualizationExporterTest' test
mvn '-Dtest=IxbrlEmbeddingServiceTest#rendersLargeRepeatedFieldWithoutLosingOccurrences' test
```

Der letzte Test rendert 10.000 synthetische Werte eines Felds und prüft alle 20.000 Auszeichnungen in Übersicht und Tabelle auf Reihenfolge, Kontextreferenz und Inhalt. Die 30 Sekunden für Rendering, XML-Parsing und Prüfung sind eine Abbruchgrenze für Regressionen, keine Laufzeitgarantie für vollständige Berichte oder Arelle.

### Laufzeit und Speicher der Java-Pipeline

```powershell
pwsh -File .\scripts\benchmark-pipeline.ps1 -Runs 3 -Facts 10000
```

Der [Benchmark](scripts/benchmark-pipeline.ps1) startet unter Windows mit PowerShell 7 für Set 1 und Draft je Szenario und Wiederholung eine eigene JVM. `sample` verarbeitet die Beispieldaten, `views` erzeugt zusätzlich die Java-Ansichten. `load` schreibt die angegebene Anzahl Energieverbrauchswerte ohne Ansichten und prüft je Wert eine XBRL- und zwei Inline-Auszeichnungen. Die wiederholten Werte sind synthetische Lastdaten, kein einreichbarer Bericht.

`target/benchmarks/<Lauf-ID>/results.csv` enthält pro JVM die Laufzeit inklusive Start in Millisekunden, den beobachteten Spitzenwert des physischen Prozessspeichers in Bytes (alle 50 ms abgefragt, nicht nur Java-Heap), Faktanzahlen und Berichtsgrößen. Maven, Testdatenerzeugung, nachträgliche XML-Prüfung, Arelle und Viewer-Plugin werden nicht mitgemessen. `mvn clean` entfernt die Messdaten.

Die CI verwendet `-CheckLimits` (drei Läufe, 10.000 Lastfakten) und veröffentlicht die Messungen auch bei Grenzwertüberschreitung als `pipeline-benchmark`. Je Profil vergleicht die [Prüfung](scripts/check-benchmark.ps1) die Mediane für Laufzeit und Speicher getrennt: `sample` 6 s / 384 MiB, `views` 45 s / 1.536 MiB, `load` 10 s / 512 MiB. Die großzügigen Obergrenzen sollen starke Regressionen auf Windows-Runnern erkennen, nicht kleine Laufzeitunterschiede bewerten. Ohne `-CheckLimits` bleibt die lokale Messung ohne Grenzwerte.

## Release- und Operations-Checkliste

Vor jedem Release oder produktionsnahen Snapshot gilt:

1. `mvn clean verify`
2. [Beide Profile](#beide-profile-mit-allen-ansichten-erzeugen) im Strict-Modus erzeugen, einschließlich Viewer-Plugin.
3. Beide Taxonomie-Einstiegspunkte separat validieren und `python -B scripts\assurance\check_roundtrip.py` ausführen.
4. [CI-Prüfungen](#build--und-testbefehle) für denselben Commit kontrollieren, einschließlich PIT, Python-Coverage, Browser-, Export- und Bildvergleichstests sowie Benchmark. Offene manuelle Prüfungen dokumentieren.
5. Snapshot/Artefakte archivieren, z. B. exportierte HTML-/XML-Ausgaben und Validierungslogs unter `output/`
6. Build-Status und Coverage erfassen, z. B. Maven-Report, Surefire-/Jacoco-Ergebnisse sowie Fail/Pass-Status dokumentieren

Wichtige Release-Merkmale:

- alle Build-Gates muessen gruen sein
- Arelle-Validierung darf nicht nur loggen, sondern muss den Releasepfad blockieren
- Viewer-Plugin muss fuer produktionsnahe Ausgaben verifiziert sein
- Artefakte werden nach einem erfolgreichen Lauf zeitstempel- oder snapshot-gebunden archiviert
- Coverage und Build-Status werden im Release-Dokument oder im CI-Artifact mitgeliefert

## Projektstruktur (Kurz)

- `src/main/java/org/esrs/pipeline/`: Pipeline-Code
- `src/test/java/org/esrs/pipeline/`: Unit-/Integrationstests
- `mapping/`: Feld-zu-Konzept-Mapping und Layout-Mapping
- `templates/`: XHTML-Template und Assets
- `specifications/ESRS Set 1 XBRL Taxonomy/`: lokale Set-1-Taxonomie
- `specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/`: lokale Revised-Draft-Taxonomie
- weitere Spezifikationen werden jeweils als separates Paket unter `specifications/<paket>/` mit eigener Version, Mapping-Datei, Ausgabe und optionaler Validierungskonfiguration aufgenommen
- `scripts/`: Hilfsskripte
- `md-files/`: fachliche und technische Dokumentation

## Dokumentation

`scripts/check_docs.py` prüft in versionierten Markdown-Dateien lokale Inline-Links, einfache Markdown-Überschriften als Sprungziele sowie die Syntax von Python- und JSON-Codeblöcken. Externe URLs, fachliche Aussagen und die Ausführung von Beispielen sind nicht Teil dieser Prüfung.

Alle Projektleitdokumente liegen in `md-files/`, insbesondere:

- `md-files/README_VISUALISIERUNGEN.md`
- `md-files/IMPLEMENTIERUNGSLEITFADEN_JAVA_XBRL_ESRS.md`
- `md-files/CHECKLISTE_STATUS_XBRL_IXBRL_JAVA.md`
- `md-files/ANLEITUNG_START_MAVEN_TESTS_TEMPLATE.md`
- `md-files/TECHNISCHE_GRUNDLAGEN.md`
- `md-files/PROJEKTSTRUKTUR.md`
- `md-files/GLOSSAR_XBRL_ESRS.md`
- `md-files/KI_INSTRUKTIONEN_XBRL_JAVA25.md`

## Bekannte Betriebsregeln

- In Strict-Mode ist Viewer-Fallback nicht erlaubt.
- Validierung und Viewer-Export haben jeweils fünf Minuten Zeit pro Prozess. Frühere Logs und Viewer-Dateien zählen nicht als Ergebnis des aktuellen Laufs.
- Einzelplatzhalter zeigen alle Vorkommen eines Felds in Eingabereihenfolge, getrennt durch Zeilenumbrüche. Textwerte werden als XML-Text ausgegeben, nicht als HTML-Markup.
- Arelle-Logs werden pro Lauf ueberschrieben (deterministische Fehleranalyse).
- Die ESRS-Namespace-Verwendung ist auf die Taxonomie abgestimmt.
- Bei Mapping-Erweiterungen immer Tests und Strict-Gate erneut ausfuehren.

## Typischer Entwicklungsablauf

1. Mapping/Testdaten/Template anpassen
2. `mvn test`
3. `./scripts/run-strict-production-gate.ps1 -ArelleVersion "2.48.1"`
4. Ergebnisse in `output/` pruefen
5. Aenderungen committen/taggen

## Lizenz- und Quellenhinweis

Die Taxonomieinhalte stammen aus EFRAG ESRS Taxonomy Packages. Details stehen in der jeweiligen `META-INF/taxonomyPackage.xml` und im versionierten `xbrl.efrag.org/`-Baum innerhalb des Pakets unter `specifications/`.