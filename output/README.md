# Generierte Ausgaben

Die [Anleitung im Projektstamm](../README.md) beschreibt Erzeugung und Aufruf. Nur diese Hinweise und die Git-Ausschlussregeln sind versioniert. HTML-Dateien nicht direkt bearbeiten, sondern über die Generatoren aktualisieren.

- `2023-12-22/`: ESRS Set 1 (`set1`)
- `2026-08-30/`: Revised ESRS Draft (`draft`)
- `comparison/index.html`: gemeinsames Portal mit zwölf Vergleichsansichten
- `esef-2025/`: optionale externe Referenzarchive und separate Prüfergebnisse, Einstieg über `summary.json`

In jedem Datumsordner:

- `report-instance.xml`, `report-ixbrl.xhtml`, `report-interaktiv.html` und `arelle-*.log`: Berichtslauf; ohne Arelle nur Hinweis statt Viewer-Export und Validierung.
- `taxonomy-visualization.html`: gruppierte Übersicht; `taxonomy-visualization-dashboard.html`: Suche und Themenfilter.
- `taxonomy-reference-network.html`: optionales Referenznetz des Pakets.
- `assurance/index.html` und `assurance/results.json`: letzte Analyse; `assurance/history/` und `assurance/evidence/`: Verlauf und Nachweise.
- `assurance/synthetic/`: getrennte Testläufe mit synthetischem Prüfplan.

Beim Kopieren die relativen Pfade zu `comparison/` und `assurance/` erhalten. Vor einem neuen Lauf wichtige Ergebnisse sichern. Auch HTML, Protokolle und JSON können vertrauliche Daten enthalten.
