# 3.0.0 · Unsere Welt (Entwurf)

## Wo fange ich an?

Im Spiel **Menü → Unsere Welt** öffnen. Halte die Bilder zum Vorlesen gedrückt. Das Haus speichert für dein Entdeckerbuch in dieser Welt einen privaten Heimatpunkt auf diesem Gerät. Mit **Nach Hause** zeigt der Pfeil den Weg. Mit der Fahne lässt sich der Punkt nach einer Bestätigung versetzen.

## Große Reise

Beim Anlegen einer Onlinewelt **384 × 384** auswählen. Die 16 Abschnitte werden nach Bedarf geladen. In der gemischten Landschaft gibt es einen durchgehenden Fluss, einen Gebirgszug, eine Küstenlandschaft mit Inseln und einen Wasserfall bei X 267 / Z 211. Die kleineren Weltgrößen und vorhandenen Spielstände bleiben erhalten. Lokale Welten behalten 96 × 96 Blöcke. Es gibt noch keine nachträgliche Vergrößerung bestehender Welten. Die Karte zeigt für ungeladene Bereiche die Grundlandschaft.

Unter **Gemeinsam reisen** kannst du Mitspielern per Richtungspfeil folgen und Treffpunkte für alle teilen. Anzeigehilfen müssen dafür sichtbar sein. Züge, Straßenfahrzeuge und Schiffe nutzt ihr weiter über **Transport**.

**Unsere Schätze** sammelt die sechs Schätze über gemeinsame Sternmarkierungen an den Fundorten. Nur selbst entdeckte Schätze lassen sich über die Sammlung teilen. Wer einen geteilten Stern von der Karte entfernt, entfernt diesen Eintrag aus der Gruppensammlung. Das eigene Entdeckerbuch bleibt erhalten. Die Gruppe schaltet damit keine persönlichen Belohnungen frei.

## Jahreszeiten

Die Darstellung ist zunächst aus. Auf jedem Gerät für jede Welt einzeln einschaltbar. Automatisch wechselt die Jahreszeit alle 30 Minuten nach der gemeinsamen Uhr. In Kreativ kannst du Frühling, Sommer, Herbst oder Winter fest einstellen. Blüten, Laub, Schneefall und Eisglanz verändern die Optik. Wasser bleibt befahrbar und die Blöcke bleiben abbaubar wie bisher.

## Sicherungen

Bei lokalen Speicherungen legt das Spiel bis zu drei Sicherungen des vorherigen lesbaren Standes im Abstand von mindestens fünf Minuten auf demselben Gerät an. Öffne **Welten verwalten → Welt auswählen → Sicherungen**. Ein Datum auswählen, um eine eigenständige Kopie zu öffnen. Löschen der Ursprungswelt entfernt auch ihre Sicherungen. Bereits wiederhergestellte Kopien bleiben. Für Onlinewelten gelten weiter das gemeinsame Journal und die serverseitigen Sicherungen.

## Tierbabys und Garten

Unter **Mein Zoo → Wie bekomme ich Tierbabys?** zeigt jedes Tier sein eigenes Gehege. Setze zwei eigene erwachsene Zootiere derselben Art ein. Gezähmte Haustiere zählen nicht. Wähle im Zoo ein Elternteil und tippe auf **Nachwuchs**. Der zweite Elternteil und die benötigten Blöcke oder Pflanzen dürfen je Richtung bis zu fünf Blöcke entfernt und höchstens eine Stufe höher oder tiefer sein.

| Tier | Freier Platz direkt daneben, auf gleicher Höhe | In der Nähe |
|---|---|---|
| Schaf, Hase, Ente | Passender Boden | Reifes, bewässertes Beet mit Weizen, Karotten, Kürbis oder Erdbeeren |
| Hund | Gras | Bretter |
| Katze | Bretter | Holz |
| Fisch | Wasser | Sand |
| Vogel | Laub mit drei Blöcken Luft | Holz |
| Frosch | Gras | Wasser |
| Schildkröte | Sand | Wasser |
| Glühwürmchen | Gras | Gepflanzte Blumen |
| Regenfrosch | Gras | Seerose im Wasser |
| Kamel | Sand | Gepflanzter Strauch |
| Schneefuchs | Schnee | Holz |
| Chamäleon | Holzstamm mit freier Seite | Laub |

Das Einhorn bleibt einmalig. Jungtiere brauchen 36 Stunden, bis sie groß sind. Solange ein Jungtier derselben Art in der Nähe ist, wartet die Familie mit dem nächsten Baby.

Feldfrüchte brauchen mit Wasser eine Stunde, ohne Wasser zwei. Obstbäume brauchen zwei oder vier Stunden. Wasser darf bis zu zwei Blöcke entfernt auf Höhe des Beets oder eine Ebene darunter sein. Die Zeit läuft auch bei geschlossener App weiter. Im Zoo und am Beet siehst du die verbleibende Zeit. Bereits begonnene Wachstumsphasen aus 2.x laufen zu den bisherigen Zeiten zu Ende.

**Online vor der ersten Nutzung alle Geräte auf 3.0 aktualisieren.** Ältere Apps können die neuen Wachstumsdaten nicht lesen.

## Vor der Freigabe

- Firestore- und Realtime-Database-Regeln gemeinsam prüfen und vor der Nutzung der neuen Weltgröße bereitstellen. Die Regeln in diesem Entwurf sind noch nicht produktiv. Für große Welten alle Geräte aktualisieren.
- Mit zwei Geräten eine neue große Welt testen. Einen Treffpunkt und einen Fund teilen, durch den letzten Abschnitt fahren, bauen, erneut beitreten und auf beiden Geräten vergleichen.
- Auf dem schwächsten Tablet Kartenöffnung, Jahreszeitenwechsel, Schifffahrt und Speicherbedarf testen. Das Blockfeld ist endlich und wird im Arbeitsspeicher reserviert. Portale können das Laden aller Abschnitte auslösen.
- Alte Spielstände vor Tests extern sichern. Eine lokale Sicherung als Kopie öffnen und Original sowie Kopie getrennt prüfen.
