# Oathsworn · Würfelbegleiter

Ein gemeinsamer Würfeltisch für Oathsworn. Die Spielleitung eröffnet eine Runde und teilt den Einladungslink oder den vierstelligen Spielcode. Mitspieler geben ihren Namen ein und landen direkt am Tisch. Alle sehen Lebenspunkte, Token, animierte Würfe und das fortlaufende Protokoll auf ihren eigenen Geräten.

## Mit Docker starten

```sh
docker rm -f oathsworn-dice 2>/dev/null

docker run -d \
  --name oathsworn-dice \
  --pull=always \
  -p 8089:8080 \
  ghcr.io/jensgiehl/oathsworn-dice:latest
```

**8089 ist der Port am Host**, 8080 der Port im Container. Lokal erreichst du die Spielhalle unter [localhost:8089](http://localhost:8089). Für eine Runde im selben WLAN öffnest du die Anwendung über die LAN-Adresse des Hosts, zum Beispiel `http://192.168.1.20:8089`. Der kopierte Einladungslink verwendet dieselbe Adresse.

GitHub Actions baut bei einem Push auf `main` das Image, führt die Tests aus, startet einen Testcontainer und veröffentlicht das geprüfte Image in der GitHub Container Registry. Es erhält die Tags `latest` und die Commit-ID. Bei einem privaten Paket ist eine Anmeldung an `ghcr.io` mit Leseberechtigung erforderlich.

Um das Image aus dem Checkout zu bauen und direkt zu starten:

```sh
docker build -t oathsworn-dice:lokal .
docker run --rm --name oathsworn-dice-lokal -p 8089:8080 oathsworn-dice:lokal
```

## Am Tisch

1. **Spiel erstellen.** Der Ersteller übernimmt die Spielleitung. Seine Sitzung belegt keinen Spielerplatz. Wer über den Code oder Link beitritt, startet mit sechs Lebenspunkten.
2. **Gruppe verwalten.** Die Spielleitung ändert die Lebenspunkte zwischen null und sechs und verteilt Re-Roll- und Aufwertungs-Token.
3. **Probe eröffnen.** Die Spielleitung wählt den aktiven Spieler und gibt bei Bedarf Zielstärke, freie Re-Rolls, freie Aufwertungsschritte und gelbe, rote oder schwarze Startwürfel an. Pro Tisch läuft eine Probe gleichzeitig.
4. **Pool vorbereiten.** Der Spieler kann weiße Würfel hinzufügen und wieder entfernen. Ein Klick auf **⇈ Aufwerten** verbessert den gewählten Würfel um eine Stufe. Die Reihenfolge ist Weiß → Gelb → Rot → Schwarz. Freie Schritte werden zuerst verbraucht. Ist kein Schritt mehr übrig, löst die nächste Aufwertung einen Token für drei Schritte ein. Restliche Schritte sind innerhalb dieser Probe frei verteilbar.
5. **Würfeln.** Der Server würfelt den gesamten Pool. Liegen im Würfelpool mindestens zwei Nullen, ist die Probe fehlgeschlagen; das gilt auch nach jedem Re-Roll. Nach dem Wurf kann der Spieler einzelne Würfel ohne KRIT erneut werfen, einschließlich Bonuswürfel und auch um die Zielstärke zu erreichen. Jeder Versuch verbraucht zuerst einen freien Re-Roll, danach je einen Token.
6. **KRIT auswerten.** Sobald weniger als zwei Nullen liegen, löst jeder verbliebene KRIT einen Bonuswurf gleicher Farbe aus. Weitere KRIT lösen weitere Bonuswürfe aus. Nullen aus diesen Bonuswürfen tragen null Punkte bei und können keinen Fehlschlag auslösen. Alle Werte werden summiert. Eine vorgegebene Zielstärke ist erreicht, wenn die Summe mindestens so hoch ist.
   Das Ergebnis wird farblich hervorgehoben: Erfolg grün, Fehlschlag rot und eine verfehlte Zielstärke goldfarben.

7. **Probe beenden.** Die Spielleitung schließt die Probe, auch wenn der Spieler einen Fehlschlag stehen lässt. Das Tischprotokoll bleibt für die nächste Probe sichtbar.

| Farbe | Die sechs Würfelseiten |
| --- | --- |
| Weiß | 1, 1, 2, 0, 0, 2 KRIT |
| Gelb | 1, 2, 3, 0, 0, 3 KRIT |
| Rot | 2, 3, 3, 0, 0, 4 KRIT |
| Schwarz | 3, 3, 4, 0, 0, 5 KRIT |

## Laufzeit und lokale Entwicklung

Java 27, Maven, Spring Boot 4.2 und Bootstrap 5.3 als lokal ausgeliefertes WebJar. Zum Testen und Starten im Projektverzeichnis:

```sh
mvn clean verify
java -jar target/oathsworn-dice.jar
```

Die Spielhalle öffnet sich unter [localhost:8080](http://localhost:8080). Für einen lokalen Mehrspielertest eignen sich getrennte Browserprofile für Spielleitung und Spieler. Das Sitzungscookie erhält die Rolle beim Neuladen der Seite.

Alle Tische, Sitzungen und Protokolle liegen ausschließlich im Arbeitsspeicher einer Anwendungsinstanz. Ein Neustart beendet sämtliche Spiele. Datenbank, Volumes und Ein-/Ausgabeordner werden nicht benötigt.
