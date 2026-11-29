<p align="center">
  <img src="brand/readme-card.svg" width="720" alt="Vorsatz: plan on purpose. Dein Wecker pausiert ablenkende Apps, bis du deinen Tag geplant hast.">
</p>

<p align="center">
  <a href="https://github.com/kirkron/vorsatz-app/releases/latest"><b>APK herunterladen</b></a> ·
  <a href="https://kirkron.github.io/vorsatz-app/de/">Website</a> ·
  <a href="README.md">English</a><br>
  Android 10+ · Kostenlos und Open Source · Kein Konto, kein Tracking, kein Internetzugriff
</p>

---

**Vorsatz ist eine kostenlose Open-Source-App für Android, App-Blocker und Tagesplaner in einem:** Wenn morgens dein Wecker klingelt, pausieren die Apps, die du als ablenkend gewählt hast, bis du deinen Tag geplant hast. Der Plan landet direkt in deinem Kalender.

## Ist Vorsatz was für dich?

- Fällt es dir schwer, deinen Tag zu planen, oder passiert es einfach nie?
- Verschwindet der Morgen in Feeds, bevor du entschieden hast, was wichtig ist?
- Warten Aufgaben, bis sie dringend werden, und fangen die großen nie richtig an?
- Weißt du eigentlich, was du tun willst, aber das Anfangen rutscht immer wieder weg?

**Vorsatz** bindet ein kurzes Planungsritual an den Moment, in dem du aufwachst. Wenn dein Wecker zum ersten Mal klingelt, pausieren die Apps, die du gewählt hast. Sie sind wieder da, sobald du dir deinen Tag angesehen und entschieden hast, was hineingehört. Das dauert ein paar Minuten, und der Rest des Tages hat einen Plan, den du gemacht hast.

## So funktioniert’s

<table>
  <tr>
    <td align="center" width="25%"><img src="docs/screenshots/1-paused.png" width="200" alt="Chrome pausiert, bis heute geplant ist"></td>
    <td align="center" width="25%"><img src="docs/screenshots/2-planning.png" width="200" alt="Planung mit Vorschlägen aus der Aufgabenliste"></td>
    <td align="center" width="25%"><img src="docs/screenshots/3-look-ahead.png" width="200" alt="Vorausschauen: morgen, in 1 und 2 Wochen"></td>
    <td align="center" width="25%"><img src="docs/screenshots/4-done.png" width="200" alt="Tag vorsätzlich geplant"></td>
  </tr>
  <tr>
    <td align="center"><b>1. Dein Wecker klingelt</b><br>Die gewählten Apps pausieren. Messenger, Anrufe und KI-Assistenten funktionieren weiter.</td>
    <td align="center"><b>2. Plane deinen Tag</b><br>Vorsatz schlägt Aufgaben für deine freie Zeit vor. Hinzufügen, verschieben oder auslassen.</td>
    <td align="center"><b>3. Schau voraus</b><br>Morgen und die kommenden Wochen, damit dich nichts Großes überrascht.</td>
    <td align="center"><b>4. Fertig</b><br>Die Blöcke stehen in deinem Kalender, deine Apps sind wieder da.</td>
  </tr>
</table>

Die Screenshots zeigen die englische Oberfläche; die App gibt es auf Deutsch und Englisch.

## Funktionen

- **Sperre beim echten Wecker.** Funktioniert mit deiner normalen Uhr-App, kein zweiter Wecker nötig.
- **In Minuten geplant.** Vorschläge aus deiner Aufgabenliste, nach Frist und Alter sortiert, in echte freie Zeit **aller deiner Kalender** gelegt (Google, Exchange, lokal). Du wählst, welche Kalender zählen.
- **Dein Kalender bleibt die Quelle.** Geplante Blöcke landen mit deinen Notizen in dem Kalender, den du wählst, normale Erinnerungen funktionieren.
- **Aufgaben ohne Formulare.** Eine Frage pro Bildschirm, schnelles Erfassen über eine Kachel oder das Teilen-Menü, wiederkehrende Aufgaben, Zerlegen großer Aufgaben.
- **Morgen schon heute Abend planen.** Eine Abend-Erinnerung lässt dich vorausplanen, dann ist der Morgen nur ein kurzer Blick.
- **Check-ins.** Nach einem Block: erledigt, teilweise oder noch nicht. Deine Schätzungen passen sich an.
- **Deine Daten, mitnehmbar.** Alles in eine Datei exportieren und bei einer Neuinstallation oder auf einem neuen Telefon importieren (Einstellungen → App).
- **Immer ein Ausweg.** Halte den Notfallknopf 3 Sekunden für 5, 15 oder 30 Minuten, so oft du willst.

## Mit Absicht gebaut

Vorsatz ist eine **selbst gewählte Selbstbindung**, keine Kindersicherung und keine weitere Aufmerksamkeitsfalle:

- **Du bestimmst jede Regel.** Welche Apps pausieren, wann und wie lange. Jede Einschränkung sagt, warum es sie gibt.
- **Es gibt immer einen Ausweg.** Der Notfallzugang geht jederzeit. Wenn du während einer Sperre eine App freigibst, gilt das ab dem nächsten Tag, nicht im schwachen Moment.
- **Keine Dark Patterns.** Keine Streaks, kein schlechtes Gewissen, keine Benachrichtigungen, die dich zurückziehen sollen.
- **Privat by Design.** Alles bleibt auf deinem Telefon. Kein Konto, kein Server, keine Analyse, keine Werbung und gar keine Internet-Berechtigung.

Anders als App-Blocker wie one sec, Opal oder ScreenZen entsperrt Vorsatz nicht nach einem Timer oder einer Wartezeit, sondern sobald du entschieden hast, wofür dein Tag da ist. Die Hintergründe (Counteractive Persuasive Technology, Foggs Verhaltensmodell, Persuasive Systems Design, Selbstbestimmungstheorie, Implementierungsintentionen) stehen in [CONCEPT.md](CONCEPT.md) und in der App (Einstellungen → App → Über Vorsatz).

> Vorsatz ist ein Werkzeug zur Planung und Selbstorganisation. Es ist kein Medizinprodukt und diagnostiziert oder behandelt nichts.

## Installieren

1. Lade `vorsatz-<version>.apk` aus dem [neuesten Release](https://github.com/kirkron/vorsatz-app/releases/latest) auf deinem Android-Telefon herunter (Android 10 oder neuer).
2. Öffne die Datei und erlaube die Installation, wenn Android fragt.
3. **Google Play Protect** bietet eventuell an, Vorsatz zu scannen, oder warnt davor, weil die App nicht aus dem Play Store kommt und die Bedienungshilfen nutzen will. Scannen ist kein Problem: Vorsatz hat keinen Internetzugriff und keine Tracker. Meldet es, die App sei blockiert oder unsicher, tippe auf „Weitere Details“ → „Trotzdem installieren“.
4. Folge der Einrichtung in der App: Kalenderzugriff, die Apps zum Pausieren und die Bedienungshilfe, die das Pausieren übernimmt (sie sieht nur, welche App im Vordergrund ist, nie Bildschirminhalte). Ab Android 13 führt dich die Einrichtung zuerst durch „Eingeschränkte Einstellungen zulassen“; das verlangt Android bei Apps, die nicht aus einem App-Store kommen.

Vorsatz ist in keinem App-Store. Neue Versionen erscheinen als [Releases](https://github.com/kirkron/vorsatz-app/releases) und werden über die alte Version installiert; deine Daten bleiben erhalten.

## Mehr

Entwicklungsstand, Bauen aus dem Quellcode, Aufbau des Repositorys, Marke und Lizenzen: siehe die [englische README](README.md). Änderungen je Version: [CHANGELOG.md](CHANGELOG.md).

**Kontakt:** Kirill Kronhardt, c/o TU Dortmund, Emil-Figge-Str. 50, 44227 Dortmund · kirill.kronhardt@tu-dortmund.de. Impressum und Datenschutzerklärung stehen in der App (Einstellungen → App) und auf der [Website](https://kirkron.github.io/vorsatz-app/de/#impressum).
