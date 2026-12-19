package de.donutchat.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import de.donutchat.DonutChatMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/** Laden/Speichern der Config (config/donutautochat.json) und Profile (config/donutautochat/profiles). */
public final class ConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("donutautochat.json");
    private static final Path PROFILES = FabricLoader.getInstance().getConfigDir()
            .resolve("donutautochat").resolve("profiles");

    private static ModConfig cfg = new ModConfig();

    private ConfigManager() {}

    public static ModConfig get() { return cfg; }

    public static synchronized void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    ModConfig c = GSON.fromJson(r, ModConfig.class);
                    if (c != null) cfg = c;
                }
            }
            sanitize();
            save();
        } catch (Exception e) {
            DonutChatMod.LOGGER.error("Config konnte nicht geladen werden, verwende Standardwerte", e);
            cfg = new ModConfig();
        }
    }

    public static synchronized void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(cfg));
        } catch (IOException e) {
            DonutChatMod.LOGGER.error("Config konnte nicht gespeichert werden", e);
        }
    }

    /** Korrigiert fehlende/ungültige Werte (z. B. nach manuell editierter JSON). */
    private static void sanitize() {
        if (cfg.messages == null) cfg.messages = new ArrayList<>();
        cfg.messages.removeIf(Objects::isNull);
        for (ModConfig.Entry e : cfg.messages) {
            if (e.text == null) e.text = "";
            if (e.weight <= 0) e.weight = 1;
            if (e.interval < 0) e.interval = 0;
        }
        if (cfg.emergencyKeywords == null) cfg.emergencyKeywords = new ArrayList<>();
        if (cfg.mode == null) cfg.mode = ModConfig.Mode.RANDOM;
        if (cfg.serverAddress == null) cfg.serverAddress = "donutsmp.net";
        cfg.hudScale = Math.max(0.5, Math.min(3.0, cfg.hudScale));
        cfg.hudX = Math.max(0, Math.min(1, cfg.hudX));
        cfg.hudY = Math.max(0, Math.min(1, cfg.hudY));
        cfg.suffixLength = Math.max(1, Math.min(8, cfg.suffixLength));
        cfg.accent |= 0xFF000000;
    }

    // ---------------------------------------------------------------- Profile

    public static String cleanName(String name) {
        if (name == null) return null;
        String n = name.replaceAll("[^\\p{L}\\p{N}_\\- ]", "").strip();
        return n.isEmpty() ? null : n;
    }

    public static List<String> listProfiles() {
        try (Stream<Path> s = Files.list(PROFILES)) {
            return s.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** @return Fehlertext oder null bei Erfolg */
    public static synchronized String saveProfile(String name) {
        String n = cleanName(name);
        if (n == null) return "Ungültiger Profilname.";
        try {
            Files.createDirectories(PROFILES);
            Files.writeString(PROFILES.resolve(n + ".json"), GSON.toJson(cfg));
            return null;
        } catch (IOException e) {
            return "Speichern fehlgeschlagen: " + e.getMessage();
        }
    }

    public static synchronized String loadProfile(String name) {
        try (Reader r = Files.newBufferedReader(PROFILES.resolve(name + ".json"))) {
            return apply(GSON.fromJson(r, ModConfig.class));
        } catch (Exception e) {
            return "Profil konnte nicht geladen werden: " + e.getMessage();
        }
    }

    public static synchronized String deleteProfile(String name) {
        try {
            Files.deleteIfExists(PROFILES.resolve(name + ".json"));
            return null;
        } catch (IOException e) {
            return "Löschen fehlgeschlagen: " + e.getMessage();
        }
    }

    public static synchronized String renameProfile(String oldName, String newName) {
        String n = cleanName(newName);
        if (n == null) return "Ungültiger neuer Name.";
        Path target = PROFILES.resolve(n + ".json");
        if (Files.exists(target)) return "Ein Profil mit diesem Namen existiert bereits.";
        try {
            Files.move(PROFILES.resolve(oldName + ".json"), target);
            return null;
        } catch (IOException e) {
            return "Umbenennen fehlgeschlagen: " + e.getMessage();
        }
    }

    public static String exportJson() { return GSON.toJson(cfg); }

    public static synchronized String importJson(String json) {
        try {
            return apply(GSON.fromJson(json, ModConfig.class));
        } catch (Exception e) {
            return "Ungültiges JSON: " + e.getMessage();
        }
    }

    private static String apply(ModConfig n) {
        if (n == null) return "Keine gültigen Daten.";
        n.totalSent = cfg.totalSent; // Statistik bleibt erhalten
        cfg = n;
        sanitize();
        save();
        return null;
    }
}
