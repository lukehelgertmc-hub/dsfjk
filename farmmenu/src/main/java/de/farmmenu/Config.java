package de.farmmenu;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public final class Config {
    public static final class Farm {
        public String item = "";
        public double perHour = 0;
        public double costPerHour = 0;
    }
    public String apiKey = "";
    public double hoursPerDay = 24;
    public Map<String, Farm> farms = new HashMap<>();
    /** Eigene Verkaufspreise pro Stück, haben Vorrang vor dem Auktionshaus. */
    public Map<String, Double> sellPrices = new HashMap<>();

    public static Config load(Path file) {
        try {
            if (Files.exists(file)) {
                Config c = new Gson().fromJson(Files.readString(file), Config.class);
                if (c != null) return c;
            }
        } catch (IOException | JsonParseException e) {
            try { Files.copy(file, file.resolveSibling("farmmenu.defekt.json"), StandardCopyOption.REPLACE_EXISTING); }
            catch (IOException ignored) {}
        }
        return new Config();
    }

    public void save(Path file) {
        try { Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(this)); }
        catch (IOException e) { System.err.println("farmmenu: " + e.getMessage()); }
    }
}
