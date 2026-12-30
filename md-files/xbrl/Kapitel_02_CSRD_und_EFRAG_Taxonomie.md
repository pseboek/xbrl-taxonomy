# Kapitel 2: CSRD, EFRAG-Taxonomie & Regulatorischer Zeitplan

## 1. Nachhaltigkeitsberichterstattung und XBRL

Die CSRD betrifft die Nachhaltigkeitsberichterstattung im (Konzern-)Lagebericht. Die ESRS beschreiben die Inhalte. Eine **XBRL-Taxonomie** stellt dafür maschinenlesbare Konzepte und Beziehungen bereit. Sie ist nicht mit der **EU-Taxonomie** zur Klassifizierung nachhaltiger Wirtschaftstätigkeiten gleichzusetzen.

* **Texte und Einzelwerte:** Neben Textblöcken gibt es unter anderem Wahrheitswerte, Auswahllisten und physische Größen (z. B. MWh). Die Existenz eines Konzepts begründet keine Pflicht, es im Einzelfall zu verwenden.
* **Dimensionen:** Ein Wert kann etwa nach Emissionskategorie und Standort aufgeschlüsselt werden. Zulässige Kombinationen hängen von der Taxonomie ab.
* **Prüfungen:** Summenbeziehungen allein prüfen keine Intensitätskennzahlen oder qualitativen Angaben. XBRL Formula kann zusätzliche Konsistenzregeln ausdrücken, soweit das geladene Taxonomienetz (DTS) diese enthält. Auch ein fehlerfreier Lauf belegt keine inhaltliche Vollständigkeit.
* **Artikel 8:** Für Unternehmen im jeweiligen Anwendungsbereich kommen gesonderte Angaben nach Artikel 8 der EU-Taxonomie-Verordnung hinzu, bei Nichtfinanzunternehmen etwa zu Umsatz, CapEx und OpEx. Ein gemeinsamer technischer Test mit ESRS ist möglich. Daraus folgt keine bestimmte Paketstruktur für eine Einreichung.
* **VSME:** Der freiwillige Standard für nicht börsennotierte kleine und mittlere Unternehmen ist ein eigenes Profil. Ein VSME-Test ersetzt keine Prüfung, ob ESRS anzuwenden sind.

## 2. Lokale ESRS-Pakete

Die folgenden Angaben stammen aus den **Paketmanifesten** im Repository. Publikationsdaten bezeichnen das technische Artefakt, nicht dessen rechtliche Anwendbarkeit.

| Merkmal | [ESRS Set 1](../../specifications/ESRS%20Set%201%20XBRL%20Taxonomy/META-INF/taxonomyPackage.xml) | [Revised ESRS Draft](../../specifications/Revised-ESRS-Draft-XBRL-Taxonomy-September-2026/META-INF/taxonomyPackage.xml) |
| :--- | :--- | :--- |
| Paketversion | `2023-12-22` | `2026-08-30` |
| `publicationDate` | 30. August 2024 | 18. September 2026 |
| Einstieg relativ zur jeweiligen Taxonomie-URL | `esrs_all.xsd`, `common/esrs_cor.xsd` | `esrs.xsd` |

Der Entwurf ist ein Vergleichsstand, keine Prognose der endgültigen ESEF-Fassung. Vor einem Versionswechsel sind insbesondere QNames, Dimensionen und die über den gewählten Einstieg geladenen Regeln abzugleichen. Ohne geladene Assertions entfällt deren Prüfung; eigene Plausibilitätsregeln sind separat kenntlich zu machen.

## 3. Regulatorischer Zeitplan

**Berichtspflicht, digitale Auszeichnung und technische Veröffentlichung haben unterschiedliche Zeitpunkte.** Für ein konkretes Geschäftsjahr sind zunächst Anwendungsbereich, Übergangsvorschriften und nationale Umsetzung zu klären. Eine Umsetzungsfrist für Mitgliedstaaten ist kein Tagging-Stichtag.

EFRAG veröffentlicht technische Arbeiten. Entwürfe, Konsultationen und Vorschläge der ESMA sind von einem von der Europäischen Kommission erlassenen und im Amtsblatt veröffentlichten Rechtsakt zu unterscheiden. Maßgeblich sind dessen Anwendungsbestimmungen einschließlich etwaiger Staffelungen, nicht allein das Inkrafttreten. Aus den lokalen Paketen lässt sich weder eine verbindliche Konsultationsfrist noch ein allgemeiner Tagging-Start 2027 oder 2028 ableiten.

Quellen zum Abgleich (jeweils Änderungen und für das Berichtsjahr geltende Fassung prüfen):

* [Bilanzrichtlinie, insbesondere Art. 19a, 29a und 29d](https://eur-lex.europa.eu/eli/dir/2013/34/oj), [CSRD](https://eur-lex.europa.eu/eli/dir/2022/2464/oj), [ESRS Set 1](https://eur-lex.europa.eu/eli/reg_del/2023/2772/oj) und [ESEF-Verordnung](https://eur-lex.europa.eu/eli/reg_del/2019/815/oj)
* [EU-Taxonomie-Verordnung, Art. 8](https://eur-lex.europa.eu/eli/reg/2020/852/oj), [Delegierte Verordnung zu den Angaben](https://eur-lex.europa.eu/eli/reg_del/2021/2178/oj) und [VSME-Empfehlung der Kommission](https://eur-lex.europa.eu/eli/reco/2025/1710/oj)
* [EFRAG: Digital Reporting with XBRL](https://www.efrag.org/en/sustainability-reporting/esrs-workstreams/digital-reporting-with-xbrl)

## 4. Optionale lokale Prüfung: Artikel 8 und VSME

[supplementary.py](../../scripts/supplementary.py) nutzt Arelle aus den [Projektabhängigkeiten](../../requirements.txt). Die Beispiele laufen ab Repository-Wurzel in der aktivierten Python-Umgebung. Alle Pfade unter `input` sind Platzhalter für selbst bereitgestellte, vertrauenswürdige Dateien. Benötigt werden Taxonomie-ZIPs mit einem Paketordner und `META-INF/taxonomyPackage.xml`. Die Profilzuordnung erfolgt durch den Aufrufer, nicht durch eine Echtheitsprüfung des Pakets.

```powershell
# Ohne Bericht: nur Metadaten und Entry-Point-Dokumente aus dem Manifest anzeigen
python -B scripts\supplementary.py --article8 input\article8.zip
python -B scripts\supplementary.py --vsme input\vsme.zip

# Einzelbericht bzw. gemeinsamer Bericht mit beiden Taxonomien
python -B scripts\supplementary.py --vsme input\vsme.zip --report input\bericht.xbrl --mapping input\felder.json
python -B scripts\supplementary.py --article8 input\article8.zip --report input\artikel8.xhtml
python -B scripts\supplementary.py --article8 input\article8.zip --esrs input\esrs.zip --report input\kombiniert.xhtml
```

Der Bericht bestimmt über seine Referenzen, welche Schemata geladen werden. Arelle arbeitet offline ohne persistente Paketkonfiguration; fehlende Abhängigkeiten über `--package input\zusatz.zip` ergänzen (wiederholbar). Lokale Cache-Inhalte können die Auflösung beeinflussen. Die reine Manifestanzeige validiert weder die Einstiegspunkte noch den Bericht.

Optionaler Prüfplan `felder.json` mit **fiktivem** QName in Clark-Notation (Namespace und lokalen Namen durch Werte aus `profiles.<profil>.reported` bzw. dem gewünschten Taxonomieschema ersetzen):

```json
{
  "fieldMappings": {
    "unternehmen.beispiel": {
      "profile": "vsme",
      "concept": "{https://example.invalid/vsme}Metric"
    }
  }
}
```

`profile` ist `vsme`, `article8` oder bei kombinierter Prüfung auch `esrs`. Jedes angegebene Feld muss einem nicht abstrakten Item des jeweiligen Pakets im geladenen DTS entsprechen (`not-in-profile-dts`) und mindestens einen typgültigen, nicht leeren Fact im Sinne von `xsi:nil=false` mit Kontext haben (`missing-fact`, sonst `covered`). Der Abgleich prüft keine konkreten Perioden, Dimensionen, Werte oder KPI-Quoten. `unmapped` zeigt weitere berichtete Konzepte des Profils nur als Hinweis.

Die JSON-Ausgabe enthält beim Berichtslauf außerdem Arelle-Meldungen (`findings`) und je Profil die Zahl geladener Items und gezählter Facts. Auch ohne Mapping ist mindestens ein solcher Fact **je gewähltem Profil** erforderlich. Ein bloßer Schema-Verweis oder ein gleichnamiges Konzept aus einem anderen Paket genügt nicht. Exitcode `0` bedeutet erfolgreiche Anzeige bzw. bestandenen technischen Test, `1` fehlgeschlagene Prüfung, `2` Eingabefehler. Das ist weder eine regulatorische Freigabe noch eine Aussage zur Taxonomiekonformität einer Wirtschaftstätigkeit.

Lokale Tests mit synthetischen Paketen und Berichten: `python -B -m unittest discover -s scripts -p test_supplementary.py`.
