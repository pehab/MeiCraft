# Realtime-Database-Regeln veröffentlichen

## Einmalig vor dem ersten Merge mit Regeländerungen

Im Google-Konto des Projektadministrators [Cloud Shell](https://shell.cloud.google.com/?project=meicraft-be298) öffnen. Im Checkout des geprüften Commits zunächst `scripts/setup-rtdb-actions.sh` lesen und dann mit Bash ausführen. Für dieses Projekt sind keine GitHub-Secrets erforderlich.

Das Skript aktiviert IAM, IAM Credentials und STS. Es legt den eigenen Pool `meicraft-actions`, den Anbieter `github` und das Dienstkonto `meicraft-rules` an. Bestehende gleichnamige Ressourcen vorab prüfen. Der Anbieter wird bei Wiederholung aktualisiert. Der Pool darf keine weiteren Anbieter bekommen.

Das Dienstkonto erhält **Firebase Realtime Database Admin** im Projekt `meicraft-be298`. Diese Rolle kann auch auf Daten zugreifen. Der Workflow selbst verwendet ausschließlich den Regelendpunkt der Standarddatenbank in europe-west1. Nur ein Push des Android-Workflows auf main im Original-Repository darf über den Anbieter Tokens beziehen. Wer diesen Workflow oder das Deployment-Skript auf main ändern darf, kann die Berechtigung nutzen. Schreibzugriff auf main eng begrenzen und Änderungen prüfen.

## Betrieb

1. Änderungen an `database.rules.json` über einen Pull Request prüfen. Die Tests laufen ohne Produktionszugriff.
2. Nach dem Merge wartet der Job `deploy-rtdb` auf die Android-Tests, die Paketprüfung und die Emulator-Regeltests. Bei geänderten Regeln vergleicht er den Live-Stand mit dem vorherigen main-Stand, prüft die neuen Regeln per Dry Run und veröffentlicht sie. Danach liest er sie zur Kontrolle zurück. Die APK-Veröffentlichung hängt von diesem Job ab.
3. Bei Abweichungen bricht der Job ab. Die Live-Regeln mit Git vergleichen und manuelle Änderungen erhalten. Nach fehlender Einrichtung oder Verbindungsfehlern in GitHub Actions die fehlgeschlagenen Jobs desselben Pushs erneut starten. Ein bereits veröffentlichter Zielstand ist erfolgreich. Für einen Rollback die Regeländerung per neuem PR zurücknehmen.

Firestore, Indizes und Spielstände bleiben unverändert. Zum Abschalten die Rolle des Dienstkontos entfernen und den Anbieter deaktivieren. Die App-Signierung ist davon unabhängig.
