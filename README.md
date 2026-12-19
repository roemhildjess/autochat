# DonutAutoChat (Fabric, Minecraft 1.21.11)

Client-Mod, der Nachrichten aus einer eigenen Liste automatisch in den Public Chat sendet
(Zufall / Reihenfolge / Zufall ohne Wiederholung), mit GUI, HUD, Profilen, Limits und Notfall-Stopp.

## Wichtiger Hinweis
Die Nutzung von Automatisierung kann gegen die Regeln des Servers (z. B. DonutSMP) verstoßen und zu
Mute oder Ban führen. Deshalb sind Limits (pro Minute/Stunde, Auto-Pause), Mindestabstände und ein
Notfall-Stopp (bei Warn-/Mute-/Kick-Meldungen) eingebaut. Prüfe die Serverregeln und nutze die Mod auf eigenes Risiko.

## Bauen
1. JDK 21 installieren.
2. Einmalig den Gradle Wrapper erzeugen (falls `gradlew` fehlt): `gradle wrapper --gradle-version 9.2.0`
   (oder `gradlew`, `gradlew.bat` und den Ordner `gradle/` aus dem Fabric-Template https://fabricmc.net/develop/template/ kopieren).
3. `./gradlew build` (Windows: `gradlew.bat build`)
4. Die fertige Mod: `build/libs/donut-autochat-1.0.0.jar` (die `-sources.jar` NICHT verwenden).

## Installieren
Die `.jar` zusammen mit der **Fabric API** (für 1.21.11) in den `mods`-Ordner der Fabric-1.21.11-Instanz legen.
Im NoRisk Client: Profil/Instanz für 1.21.11 mit Fabric → Mods → eigene Mod hinzufügen bzw. Mods-Ordner öffnen.

## Bedienung
- GUI öffnen: Standard **Rechte Shift-Taste** (frei belegbar unter Steuerung → Tastenbelegung → DonutAutoChat).
- Auto-Chat an/aus: Keybinding „Auto-Chat an/aus“ (standardmäßig unbelegt) oder Tab „Allgemein“.
- Auto-Chat startet nach jedem Spielstart ausgeschaltet und stoppt beim Verlassen des Servers.
- Config: `config/donutautochat.json`, Profile: `config/donutautochat/profiles/*.json`.
- Platzhalter: `{player}`, `{time}`, `{random}`, `{counter}`. Nachrichten mit `/` am Anfang werden als Befehl gesendet.

## Falls der Build an einer Stelle meckert
Minecraft 1.21.11 ist noch obfuskiert, Yarn-Namen und die Screen-Input-API (seit 1.21.9) ändern sich öfter.
Zuerst prüfen: `KeyBinding.Category` (Keybinds), `KeyInput`/`matchesKey` (MainScreen.keyPressed),
`HudElementRegistry` + `getMatrices().pushMatrix()` (HudRenderer), Widget-Konstruktoren (gui/widget).
Versionen in `gradle.properties` ggf. mit https://fabricmc.net/develop/ abgleichen.
