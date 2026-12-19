package de.donutchat.gui;

import de.donutchat.config.ConfigManager;
import de.donutchat.config.ModConfig;
import de.donutchat.config.ModConfig.Entry;
import de.donutchat.core.ChatManager;
import de.donutchat.core.Keybinds;
import de.donutchat.gui.widget.ModButton;
import de.donutchat.gui.widget.ModSlider;
import de.donutchat.gui.widget.ModToggle;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ClickableWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/**
 * Hauptmenü: Seitenleiste mit Tabs + scrollbare Zeilenliste.
 *
 * Aufbau: Jeder Tab erzeugt eine Liste von {@link Row}s. Nur die sichtbaren Zeilen bekommen Widgets
 * (Scroll = Zeilen-Offset), dadurch braucht es kein Clipping und das GUI skaliert mit jeder GUI-Scale.
 * Strukturelle Änderungen werden per Flag auf den nächsten Tick verschoben (kein Umbau während eines Klicks).
 */
public class MainScreen extends Screen {
    private static final int ROW_H = 24;
    private static final int SIDE_W = 100;
    private static final int[] ACCENTS = {0xFF5865F2, 0xFF3BA55D, 0xFFED4245, 0xFFFAA61A, 0xFFEB459E, 0xFF00B0F4};
    private static final String[] ACCENT_NAMES = {"Blurple", "Grün", "Rot", "Orange", "Pink", "Cyan"};

    private enum Tab {
        MESSAGES("Nachrichten"), TIMING("Timing"), GENERAL("Allgemein"),
        SAFETY("Sicherheit"), HUD("HUD"), PROFILES("Profile");
        final String label;
        Tab(String l) { label = l; }
    }

    @FunctionalInterface
    private interface RowBuilder { List<ClickableWidget> build(int x, int y, int w); }

    /** Eine Zeile: Label links, Widgets rechts (ab labelW). builder == null → reine Text-/Titelzeile. */
    private record Row(Supplier<String> label, int color, int labelW, RowBuilder builder, boolean section) {}

    private static Tab tab = Tab.MESSAGES; // Tab bleibt beim erneuten Öffnen erhalten

    private final List<Row> rows = new ArrayList<>();
    private final List<ClickableWidget> rowWidgets = new ArrayList<>();
    private int scroll, visible;
    private boolean needsInit, needsRefresh;

    // Layout
    private int px, py, pw, ph, cx, cw, listX, listY, listW, listH;

    // Zustand des Nachrichten-Editors (überlebt clearAndInit)
    private TextFieldWidget addField, searchField, weightField, intervalField;
    private ModButton saveBtn;
    private String addText = "", searchText = "", weightText = "", intervalText = "";
    private int editIndex = -1;
    private String profileName = "";

    private String status = "";
    private int statusColor = Ui.DIM;

    public MainScreen() { super(Text.literal("DonutAutoChat")); }

    private static ModConfig cfg() { return ConfigManager.get(); }

    /** Kein Pause-Bug: das Spiel läuft weiter, solange das GUI offen ist. */
    @Override public boolean shouldPause() { return false; }

    // ================================================================ Aufbau

    @Override
    protected void init() {
        rowWidgets.clear();
        pw = Math.min(width - 16, 580);
        ph = Math.min(height - 16, 350);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx = px + SIDE_W + 10;
        cw = pw - SIDE_W - 20;
        int y0 = py + 34;
        listX = cx;
        listW = cw;
        listY = tab == Tab.MESSAGES ? y0 + 52 : y0;
        listH = Math.max(ROW_H, py + ph - 26 - listY);
        visible = Math.max(1, listH / ROW_H);

        addDrawableChild(new ModButton(px + pw - 24, py + 8, 16, 16, "×", b -> close()));

        Tab[] tabs = Tab.values();
        for (int i = 0; i < tabs.length; i++) {
            final Tab t = tabs[i];
            addDrawableChild(new ModButton(px + 8, y0 + i * 24, SIDE_W - 16, 20, t.label, b -> {
                if (tab != t) { tab = t; scroll = 0; needsInit = true; }
            }).accent(t == tab));
        }

        if (tab == Tab.MESSAGES) initEditor(y0);

        buildRows();
        rebuildRows();
    }

    private void initEditor(int y0) {
        addField = new TextFieldWidget(textRenderer, cx, y0, cw - 86, 20, Text.empty());
        addField.setMaxLength(400);
        addField.setPlaceholder(Text.literal("Neue Nachricht …  ({player} {time} {random} {counter})"));
        addField.setChangedListener(s -> addText = s);
        addField.setText(addText);
        addDrawableChild(addField);

        saveBtn = new ModButton(cx + cw - 80, y0, 80, 20, editIndex >= 0 ? "Speichern" : "Hinzufügen",
                b -> commitEntry()).accent(true);
        addDrawableChild(saveBtn);

        searchField = new TextFieldWidget(textRenderer, cx, y0 + 24, cw - 96, 20, Text.empty());
        searchField.setPlaceholder(Text.literal("Suchen …"));
        searchField.setChangedListener(s -> { searchText = s; scroll = 0; refresh(); });
        searchField.setText(searchText);
        addDrawableChild(searchField);

        weightField = new TextFieldWidget(textRenderer, cx + cw - 92, y0 + 24, 44, 20, Text.empty());
        weightField.setPlaceholder(Text.literal("Gew."));
        weightField.setTooltip(Tooltip.of(Text.literal("Gewicht: höher = wird häufiger gewählt (Standard 1)")));
        weightField.setTextPredicate(s -> s.matches("[0-9]*\\.?[0-9]*"));
        weightField.setChangedListener(s -> weightText = s);
        weightField.setText(weightText);
        addDrawableChild(weightField);

        intervalField = new TextFieldWidget(textRenderer, cx + cw - 44, y0 + 24, 44, 20, Text.empty());
        intervalField.setPlaceholder(Text.literal("Int. s"));
        intervalField.setTooltip(Tooltip.of(Text.literal("Eigenes festes Intervall in Sekunden (leer = global)")));
        intervalField.setTextPredicate(s -> s.matches("[0-9]*\\.?[0-9]*"));
        intervalField.setChangedListener(s -> intervalText = s);
        intervalField.setText(intervalText);
        addDrawableChild(intervalField);
    }

    private void refresh() { buildRows(); rebuildRows(); }

    private int rowW() { return listW - 10; }

    private void rebuildRows() {
        if (getFocused() != null && rowWidgets.contains(getFocused())) setFocused(null);
        for (ClickableWidget w : rowWidgets) remove(w);
        rowWidgets.clear();
        int max = Math.max(0, rows.size() - visible);
        scroll = Math.max(0, Math.min(scroll, max));
        for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
            Row r = rows.get(scroll + i);
            if (r.builder() == null) continue;
            int y = listY + i * ROW_H + 2;
            for (ClickableWidget w : r.builder().build(listX + r.labelW(), y, rowW() - r.labelW())) {
                addDrawableChild(w);
                rowWidgets.add(w);
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (needsInit) { needsInit = false; needsRefresh = false; clearAndInit(); }
        else if (needsRefresh) { needsRefresh = false; refresh(); }
    }

    @Override
    public void removed() {
        ConfigManager.save();
        super.removed();
    }

    // ================================================================ Eingaben

    @Override
    public boolean mouseScrolled(double mx, double my, double hx, double vy) {
        if (mx >= listX && mx <= listX + listW && my >= listY && my <= listY + listH) {
            scroll -= (int) Math.signum(vy);
            rebuildRows();
            return true;
        }
        return super.mouseScrolled(mx, my, hx, vy);
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        boolean typing = getFocused() instanceof TextFieldWidget tf && tf.isFocused();
        if (!typing && Keybinds.openGui != null && Keybinds.openGui.matchesKey(input)) {
            close(); // Hotkey schließt das GUI wieder (ESC übernimmt Screen selbst)
            return true;
        }
        return super.keyPressed(input);
    }

    // ================================================================ Zeichnen

    @Override
    public void renderBackground(DrawContext c, int mx, int my, float delta) {
        c.fill(0, 0, width, height, 0x99000000);
        Ui.roundRect(c, px, py, pw, ph, 6, Ui.BG);
        Ui.roundRect(c, px, py, SIDE_W, ph, 6, Ui.SIDEBAR);
        c.fill(px + SIDE_W - 6, py, px + SIDE_W, py + ph, Ui.SIDEBAR);

        c.drawText(textRenderer, Text.literal("DonutAutoChat").formatted(Formatting.BOLD), px + 10, py + 12, Ui.accent(), false);
        c.drawText(textRenderer, Text.literal(tab.label).formatted(Formatting.BOLD), cx, py + 12, Ui.TEXT, false);

        for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
            Row r = rows.get(scroll + i);
            int y = listY + i * ROW_H;
            if (r.section()) c.fill(listX, y + ROW_H - 3, listX + rowW(), y + ROW_H - 2, Ui.ELEMENT);
            else Ui.roundRect(c, listX, y + 1, rowW(), ROW_H - 2, 3, Ui.ROW);
        }
        if (rows.size() > visible) {
            int th = Math.max(14, listH * visible / rows.size());
            int ty = listY + (listH - th) * scroll / (rows.size() - visible);
            Ui.roundRect(c, listX + listW - 4, listY, 3, listH, 1, Ui.ROW);
            Ui.roundRect(c, listX + listW - 4, ty, 3, th, 1, Ui.accent());
        }
    }

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        super.render(c, mx, my, delta);

        for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
            Row r = rows.get(scroll + i);
            int y = listY + i * ROW_H;
            int col = r.color() == -1 ? Ui.accent() : r.color();
            String s = textRenderer.trimToWidth(r.label().get(), Math.max(10, r.labelW() - 12));
            c.drawText(textRenderer, s, listX + 8, y + (ROW_H - 8) / 2, col, false);
        }

        int by = py + ph - 17;
        c.drawText(textRenderer, textRenderer.trimToWidth(status, cw / 2), cx, by, statusColor, false);
        String right;
        int rc = Ui.DIM;
        if (tab == Tab.MESSAGES && addField != null) {
            int len = addField.getText().length();
            right = "Eingabe: " + len + "/256";
            if (len > 256) rc = Ui.WARN;
        } else {
            ChatManager m = ChatManager.get();
            right = "Status: " + m.status();
            rc = m.isEnabled() ? Ui.OK : Ui.DIM;
        }
        c.drawText(textRenderer, right, cx + cw - textRenderer.getWidth(right), by, rc, false);
    }

    // ================================================================ Zeilen-Fabriken

    private Row section(String t) { return new Row(() -> t, -1, rowW(), null, true); }

    private Row info(Supplier<String> s) { return new Row(s, Ui.DIM, rowW(), null, false); }

    private Row toggleRow(String label, BooleanSupplier get, Consumer<Boolean> set) {
        return new Row(() -> label, Ui.TEXT, rowW() - 40,
                (x, y, w) -> List.of(new ModToggle(x + w - 34, y, get, set)), false);
    }

    private Row actionRow(String label, String button, Runnable action) {
        return new Row(() -> label, Ui.TEXT, (int) (rowW() * 0.42), (x, y, w) ->
                List.of(new ModButton(x, y, w - 4, 20, button, b -> action.run())), false);
    }

    private Row cycleRow(String label, Supplier<String> current, Runnable next) {
        return new Row(() -> label, Ui.TEXT, (int) (rowW() * 0.42), (x, y, w) -> {
            ModButton[] ref = new ModButton[1];
            ref[0] = new ModButton(x, y, w - 4, 20, current.get(), b -> { next.run(); ref[0].setLabel(current.get()); });
            return List.of(ref[0]);
        }, false);
    }

    private Row textRow(String label, Supplier<String> get, Consumer<String> set, int maxLen) {
        return new Row(() -> label, Ui.TEXT, (int) (rowW() * 0.42), (x, y, w) -> {
            TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w - 4, 20, Text.empty());
            f.setMaxLength(maxLen);
            f.setText(get.get());
            f.setChangedListener(set);
            return List.of(f);
        }, false);
    }

    /** Slider + Zahlenfeld (manuelle Eingabe, Dezimalwerte erlaubt), beide synchron. */
    private Row numberRow(String label, double min, double max, double step, int decimals,
                          DoubleSupplier get, DoubleConsumer set) {
        return new Row(() -> label, Ui.TEXT, (int) (rowW() * 0.42), (x, y, w) -> {
            boolean[] lock = {false};
            TextFieldWidget f = new TextFieldWidget(textRenderer, x + w - 4 - 48, y, 48, 20, Text.empty());
            f.setMaxLength(8);
            f.setTextPredicate(t -> t.matches("[0-9]*[.,]?[0-9]*"));
            ModSlider s = new ModSlider(x, y, w - 4 - 48 - 4, 20, min, max, step, get, set, v -> {
                lock[0] = true;
                f.setText(fmt(v, decimals));
                lock[0] = false;
            });
            f.setText(fmt(get.getAsDouble(), decimals));
            f.setChangedListener(t -> {
                if (lock[0]) return;
                try {
                    double v = Math.max(min, Math.min(max, Double.parseDouble(t.replace(',', '.'))));
                    set.accept(v);
                    s.setActual(v);
                } catch (NumberFormatException ignored) { }
            });
            return List.of(s, f);
        }, false);
    }

    // ================================================================ Tabs

    private void buildRows() {
        rows.clear();
        switch (tab) {
            case MESSAGES -> buildMessageRows();
            case TIMING -> buildTimingRows();
            case GENERAL -> buildGeneralRows();
            case SAFETY -> buildSafetyRows();
            case HUD -> buildHudRows();
            case PROFILES -> buildProfileRows();
        }
    }

    // ---------------------------------------------------------------- Nachrichten

    private void buildMessageRows() {
        List<Entry> list = cfg().messages;
        String q = searchText.toLowerCase(Locale.ROOT);
        boolean filtered = !q.isEmpty();
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            Entry e = list.get(i);
            if (filtered && !e.text.toLowerCase(Locale.ROOT).contains(q)) continue;

            String extra = (e.weight != 1 ? "  [x" + num(e.weight) + "]" : "")
                    + (e.interval > 0 ? "  [" + num(e.interval) + "s]" : "")
                    + (e.text.length() > 256 ? "  [zu lang!]" : "");
            String label = (i + 1) + ". " + e.text + extra;
            int col = idx == editIndex ? -1 : e.text.length() > 256 ? Ui.WARN : e.enabled ? Ui.TEXT : Ui.DIM;

            rows.add(new Row(() -> label, col, rowW() - 148, (x, y, w) -> {
                ModToggle t = new ModToggle(x, y, () -> e.enabled, v -> { e.enabled = v; ConfigManager.save(); needsRefresh = true; });
                ModButton edit = new ModButton(x + 36, y, 24, 20, "Ed", b -> startEdit(idx));
                edit.setTooltip(Tooltip.of(Text.literal("Bearbeiten")));
                ModButton up = new ModButton(x + 64, y, 18, 20, "↑", b -> move(idx, -1));
                up.active = !filtered && idx > 0;
                ModButton down = new ModButton(x + 84, y, 18, 20, "↓", b -> move(idx, 1));
                down.active = !filtered && idx < list.size() - 1;
                ModButton dup = new ModButton(x + 104, y, 18, 20, "+", b -> duplicate(idx));
                dup.setTooltip(Tooltip.of(Text.literal("Duplizieren")));
                ModButton del = new ModButton(x + 124, y, 18, 20, "×", b -> delete(idx));
                del.setTooltip(Tooltip.of(Text.literal("Löschen")));
                return List.of(t, edit, up, down, dup, del);
            }, false));
        }
        if (rows.isEmpty()) {
            rows.add(info(() -> list.isEmpty() ? "Noch keine Nachrichten – oben eine eingeben und auf „Hinzufügen“ klicken."
                    : "Keine Treffer für die Suche."));
        }
    }

    private void startEdit(int idx) {
        List<Entry> list = cfg().messages;
        if (idx < 0 || idx >= list.size()) return;
        Entry e = list.get(idx);
        editIndex = idx;
        addField.setText(e.text);
        weightField.setText(num(e.weight));
        intervalField.setText(e.interval > 0 ? num(e.interval) : "");
        saveBtn.setLabel("Speichern");
        status("Bearbeite Nachricht " + (idx + 1) + ".", Ui.DIM);
        needsRefresh = true;
    }

    private void cancelEdit() {
        editIndex = -1;
        if (addField != null) {
            addField.setText("");
            weightField.setText("");
            intervalField.setText("");
            saveBtn.setLabel("Hinzufügen");
        }
    }

    private void commitEntry() {
        String t = addField.getText().strip();
        if (t.isEmpty()) { error("Die Nachricht ist leer."); return; }
        if (t.length() > 256) { error("Zu lang: " + t.length() + "/256 Zeichen."); return; }
        double w = parse(weightField.getText(), 1);
        if (w <= 0) w = 1;
        double iv = parse(intervalField.getText(), 0);
        List<Entry> list = cfg().messages;
        if (editIndex >= 0 && editIndex < list.size()) {
            Entry e = list.get(editIndex);
            e.text = t; e.weight = w; e.interval = iv;
            ok("Nachricht aktualisiert.");
        } else {
            Entry e = new Entry(t);
            e.weight = w; e.interval = iv;
            list.add(e);
            ok("Nachricht hinzugefügt.");
        }
        cancelEdit();
        ConfigManager.save();
        needsRefresh = true;
    }

    private void move(int idx, int dir) {
        List<Entry> list = cfg().messages;
        int j = idx + dir;
        if (idx < 0 || j < 0 || idx >= list.size() || j >= list.size()) return;
        java.util.Collections.swap(list, idx, j);
        cancelEdit();
        ConfigManager.save();
        needsRefresh = true;
    }

    private void duplicate(int idx) {
        List<Entry> list = cfg().messages;
        if (idx < 0 || idx >= list.size()) return;
        list.add(idx + 1, list.get(idx).copy());
        cancelEdit();
        ConfigManager.save();
        ok("Nachricht dupliziert.");
        needsRefresh = true;
    }

    private void delete(int idx) {
        List<Entry> list = cfg().messages;
        if (idx < 0 || idx >= list.size()) return;
        list.remove(idx);
        cancelEdit();
        ConfigManager.save();
        ok("Nachricht gelöscht.");
        needsRefresh = true;
    }

    // ---------------------------------------------------------------- Timing

    private void buildTimingRows() {
        rows.add(section("Intervall"));
        rows.add(numberRow("Min. Intervall (s)", 1, 300, 0.5, 1, () -> cfg().minInterval, v -> cfg().minInterval = v));
        rows.add(numberRow("Max. Intervall (s)", 1, 600, 0.5, 1, () -> cfg().maxInterval, v -> cfg().maxInterval = v));
        rows.add(toggleRow("Humanizer (Zusatz-Jitter)", () -> cfg().humanizer, v -> cfg().humanizer = v));
        rows.add(numberRow("Jitter max. (s)", 0, 10, 0.1, 1, () -> cfg().jitterMax, v -> cfg().jitterMax = v));

        rows.add(section("Start & Abstände"));
        rows.add(numberRow("Start-Verzögerung (s)", 0, 120, 1, 0, () -> cfg().startDelay, v -> cfg().startDelay = v));
        rows.add(numberRow("Cooldown nach Senden (s)", 0, 30, 0.5, 1, () -> cfg().cooldown, v -> cfg().cooldown = v));
        rows.add(numberRow("Mindestabstand (s)", 0, 60, 0.5, 1, () -> cfg().minGap, v -> cfg().minGap = v));
        rows.add(toggleRow("Pause bei Chat-Aktivität", () -> cfg().pauseOnOthers, v -> cfg().pauseOnOthers = v));
        rows.add(numberRow("Ruhe nötig (s)", 1, 60, 1, 0, () -> cfg().pauseOthersSeconds, v -> cfg().pauseOthersSeconds = v));

        rows.add(section("Limits (0 = aus)"));
        rows.add(numberRow("Max. pro Minute", 0, 30, 1, 0, () -> cfg().maxPerMinute, v -> cfg().maxPerMinute = (int) Math.round(v)));
        rows.add(numberRow("Max. pro Stunde", 0, 1000, 1, 0, () -> cfg().maxPerHour, v -> cfg().maxPerHour = (int) Math.round(v)));
        rows.add(numberRow("Auto-Pause nach Nachr.", 0, 1000, 1, 0, () -> cfg().autoPauseAfterMessages, v -> cfg().autoPauseAfterMessages = (int) Math.round(v)));
        rows.add(numberRow("Auto-Pause nach Min.", 0, 600, 1, 0, () -> cfg().autoPauseAfterMinutes, v -> cfg().autoPauseAfterMinutes = (int) Math.round(v)));
    }

    // ---------------------------------------------------------------- Allgemein

    private void buildGeneralRows() {
        ChatManager m = ChatManager.get();
        rows.add(section("Auto-Chat"));
        rows.add(toggleRow("Auto-Chat aktiv", m::isEnabled, v -> m.setEnabled(v)));
        rows.add(cycleRow("Sendemodus", () -> cfg().mode.label, () -> cfg().mode = cfg().mode.next()));

        rows.add(section("Server"));
        rows.add(toggleRow("Nur auf Server aktiv", () -> cfg().onlyOnServer, v -> cfg().onlyOnServer = v));
        rows.add(textRow("Server-Adresse(n)", () -> cfg().serverAddress, s -> cfg().serverAddress = s, 200));

        rows.add(section("Nachrichten"));
        rows.add(toggleRow("Zufälliger Suffix", () -> cfg().suffixEnabled, v -> cfg().suffixEnabled = v));
        rows.add(numberRow("Suffix-Länge", 1, 8, 1, 0, () -> cfg().suffixLength, v -> cfg().suffixLength = (int) Math.round(v)));
        rows.add(info(() -> "Platzhalter: {player}  {time}  {random}  {counter}"));

        rows.add(section("Darstellung"));
        rows.add(cycleRow("Akzentfarbe", this::accentName, this::nextAccent));

        rows.add(section("Statistik"));
        rows.add(info(() -> "Gesendet gesamt: " + m.totalSent()));
        rows.add(info(() -> "Gesendet diese Sitzung: " + m.sessionSent()));
        rows.add(info(() -> m.isEnabled()
                ? String.format(Locale.ROOT, "Nächste Nachricht in: %.1f s", m.secondsUntilNext())
                : "Nächste Nachricht in: –"));
        rows.add(info(() -> "Status: " + m.status()));
    }

    private String accentName() {
        int a = cfg().accent | 0xFF000000;
        for (int i = 0; i < ACCENTS.length; i++) if (ACCENTS[i] == a) return ACCENT_NAMES[i];
        return "Eigene";
    }

    private void nextAccent() {
        int a = cfg().accent | 0xFF000000;
        int idx = -1;
        for (int i = 0; i < ACCENTS.length; i++) if (ACCENTS[i] == a) idx = i;
        cfg().accent = ACCENTS[(idx + 1) % ACCENTS.length];
    }

    // ---------------------------------------------------------------- Sicherheit

    private void buildSafetyRows() {
        rows.add(section("Notfall-Stopp"));
        rows.add(toggleRow("Notfall-Stopp aktiv", () -> cfg().emergencyStop, v -> cfg().emergencyStop = v));
        rows.add(textRow("Schlüsselwörter (Komma)", () -> String.join(", ", cfg().emergencyKeywords),
                s -> cfg().emergencyKeywords = new ArrayList<>(Arrays.stream(s.split(","))
                        .map(String::strip).filter(x -> !x.isEmpty()).toList()), 400));
        rows.add(section("Hinweise"));
        rows.add(info(() -> "Erkennt ein Server-Text eines dieser Wörter, wird Auto-Chat sofort ausgeschaltet."));
        rows.add(info(() -> "Das gilt für alle Chat-Texte – zu allgemeine Wörter können also auch Spieler auslösen."));
        rows.add(info(() -> "Nachrichten über 256 Zeichen werden nie gesendet."));
        rows.add(info(() -> "Beim Verlassen/Trennen vom Server stoppt Auto-Chat automatisch."));
        rows.add(info(() -> "Nach jedem Spielstart ist Auto-Chat zunächst AUS."));
        rows.add(info(() -> "Limits (pro Minute/Stunde, Auto-Pause) findest du im Tab „Timing“."));
    }

    // ---------------------------------------------------------------- HUD

    private void buildHudRows() {
        rows.add(section("HUD-Overlay"));
        rows.add(toggleRow("HUD anzeigen", () -> cfg().hudEnabled, v -> cfg().hudEnabled = v));
        rows.add(toggleRow("Countdown anzeigen", () -> cfg().hudShowCountdown, v -> cfg().hudShowCountdown = v));
        rows.add(toggleRow("Letzte Nachricht anzeigen", () -> cfg().hudShowLast, v -> cfg().hudShowLast = v));
        rows.add(numberRow("Position X (%)", 0, 100, 1, 0, () -> cfg().hudX * 100, v -> cfg().hudX = v / 100));
        rows.add(numberRow("Position Y (%)", 0, 100, 1, 0, () -> cfg().hudY * 100, v -> cfg().hudY = v / 100));
        rows.add(numberRow("Größe", 0.5, 3, 0.1, 1, () -> cfg().hudScale, v -> cfg().hudScale = v));
    }

    // ---------------------------------------------------------------- Profile

    private void buildProfileRows() {
        MinecraftClient mc = MinecraftClient.getInstance();
        rows.add(section("Profil speichern"));
        rows.add(new Row(() -> "Profilname", Ui.TEXT, (int) (rowW() * 0.30), (x, y, w) -> {
            TextFieldWidget f = new TextFieldWidget(textRenderer, x, y, w - 4 - 84, 20, Text.empty());
            f.setMaxLength(32);
            f.setText(profileName);
            f.setChangedListener(s -> profileName = s);
            ModButton b = new ModButton(x + w - 4 - 80, y, 80, 20, "Speichern", btn -> {
                String err = ConfigManager.saveProfile(profileName);
                if (err != null) error(err); else { ok("Profil gespeichert."); needsRefresh = true; }
            }).accent(true);
            return List.of(f, b);
        }, false));
        rows.add(actionRow("Export (JSON)", "In Zwischenablage", () -> {
            mc.keyboard.setClipboard(ConfigManager.exportJson());
            ok("Konfiguration in die Zwischenablage kopiert.");
        }));
        rows.add(actionRow("Import (JSON)", "Aus Zwischenablage", () -> {
            String err = ConfigManager.importJson(mc.keyboard.getClipboard());
            if (err != null) error(err);
            else { cancelEdit(); ok("Konfiguration importiert."); needsInit = true; }
        }));

        rows.add(section("Gespeicherte Profile"));
        List<String> names = ConfigManager.listProfiles();
        if (names.isEmpty()) rows.add(info(() -> "Noch keine Profile gespeichert."));
        for (String name : names) {
            rows.add(new Row(() -> name, Ui.TEXT, rowW() - 196, (x, y, w) -> {
                ModButton load = new ModButton(x, y, 56, 20, "Laden", b -> {
                    String err = ConfigManager.loadProfile(name);
                    if (err != null) error(err); else { cancelEdit(); ok("Profil „" + name + "“ geladen."); needsInit = true; }
                });
                ModButton ren = new ModButton(x + 60, y, 70, 20, "Umbenennen", b -> {
                    String err = ConfigManager.renameProfile(name, profileName);
                    if (err != null) error(err); else { ok("Profil umbenannt."); needsRefresh = true; }
                });
                ren.setTooltip(Tooltip.of(Text.literal("Neuer Name = Text im Feld „Profilname“")));
                ModButton del = new ModButton(x + 134, y, 56, 20, "Löschen", b -> {
                    String err = ConfigManager.deleteProfile(name);
                    if (err != null) error(err); else { ok("Profil gelöscht."); needsRefresh = true; }
                });
                return List.of(load, ren, del);
            }, false));
        }
    }

    // ================================================================ Helfer

    private void status(String s, int color) { status = s; statusColor = color; }
    private void ok(String s) { status(s, Ui.OK); }
    private void error(String s) { status(s, Ui.WARN); }

    private static double parse(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static String fmt(double v, int decimals) {
        return decimals <= 0 ? String.valueOf(Math.round(v)) : String.format(Locale.ROOT, "%." + decimals + "f", v);
    }
}
