# Testpause ab 3.1.0

Die [Steuerdatei](spielzugang.json) im Branch main gilt für alle Geräte ab Version 3.1.0. Zum Start sind alle gesperrt. Die zufällige 16-stellige Kennung steht auf dem Sperrbildschirm und im Hauptmenü unter **Testzugang**. Das Gerät lädt die Datei von GitHub und vergleicht seine Kennung lokal. Kennungen freigegebener Geräte werden öffentlich in der Git-Historie gespeichert. Keine Namen oder persönlichen Daten eintragen.

Im Chat reicht „Gib nur mein Gerät mit der Kennung … frei“ oder „Öffne meiCraft wieder für alle“. Alternativ die Datei direkt ändern. Bei **jeder** Änderung die ganze Zahl `revision` erhöhen, auch beim Zurücknehmen einer Änderung. Die folgenden Beispiele gehen von Revision 1 aus.

1. Nur ein Testgerät zulassen, Beispielkennung ersetzen. Weitere Kennungen durch Komma trennen.

   `{"revision":2,"locked":true,"testers":["0123456789ABCDEF"]}`

2. Wieder für alle öffnen.

   `{"revision":3,"locked":false,"testers":[]}`

3. Erneut alle sperren.

   `{"revision":4,"locked":true,"testers":[]}`

Die App prüft beim Start, bei Rückkehr und im Vordergrund jede Minute. GitHub kann Änderungen verzögert ausliefern. Bei einer neuen Sperre pausiert das Spiel, speichert die lokale Welt oder verlässt die Onlinewelt. **Erneut prüfen** ruft die Datei nochmals ab.

Ohne erreichbare gültige Datei gilt der letzte empfangene Stand. Wer noch nie eine Regel empfangen hat, darf offline spielen. Für den ersten Test alle Geräte mit Internet starten. Eine empfangene Sperre bleibt auch nach Neustart ohne Netz bestehen. Zum Entsperren wieder verbinden.

Die Pause ist eine Familienfunktion in der App. Frühere Versionen kennen sie nicht. Gelöschte App-Daten setzen auch Kennung und gespeicherten Stand zurück. Firebase-Zugriffsrechte bleiben unverändert.
