# meiCraft 3.5.3 · Spielstände mit alten Flüssigkeitseinträgen laden

Wasser und Lava konnten einen Flüssigkeitsstand hinterlassen, obwohl zum Beispiel ein Möbelstück das Fließen blockiert hatte. Beim nächsten Laden erschien „Ungültiger Flüssigkeitsstand“.

- Bei blockiertem Zufluss speichert die Simulation keinen neuen Flüssigkeitsstand mehr.
- Beim Laden lokaler Welten überspringt das Spiel veraltete Flüssigkeitseinträge auf trockenen Feldern. Die Blöcke bleiben erhalten. Ungültige Positionen, doppelte Einträge und falsche Füllhöhen werden weiter abgewiesen.
- Für gelöschte Welten **Welten verwalten → Notkopien suchen → Als Kopie öffnen** wählen. Die Reparatur erfolgt in der neuen Welt. Die Notkopie bleibt unverändert.

Falls weiterhin eine Meldung erscheint, bitte den Wortlaut festhalten und über **Datei sichern** die Notkopie aufbewahren.
