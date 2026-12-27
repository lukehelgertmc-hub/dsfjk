package de.farmmenu;

import java.util.*;
import java.util.regex.*;

/** Liest aus Name und Beschreibung, was sich über eine Farm sagen lässt. */
public final class Stats {
    public static boolean isFarm(String text, Map<String, Long> materials) {
        String t = text.toLowerCase(Locale.ROOT);
        return t.contains("farm") || materials.getOrDefault("minecraft:hopper", 0L) > 0;
    }

    /** Nur Angaben mit Zeitbezug, z. B. "1.5m/h" oder "700,000$ per hour". Sonst 0. */
    public static double claimedPerHour(String text) {
        Matcher m = Pattern.compile("(?i)(\\d+(?:[.,]\\d+)*)\\s*(mio|[kmb])?\\s*\\$?\\s*(?:/|per |pro |an |a )\\s*(?:h|hr|hour|stunde)(?![a-z])")
                .matcher(text.replace('_', ' '));
        if (!m.find()) return 0;
        String unit = m.group(2) == null ? "" : m.group(2).toLowerCase(Locale.ROOT);
        String n = m.group(1);
        // Ohne Einheit sind Punkt und Komma Tausendertrenner, mit Einheit Dezimalzeichen
        n = unit.isEmpty() ? n.replace(".", "").replace(",", "") : n.replace(',', '.');
        double factor = switch (unit) { case "k" -> 1e3; case "m", "mio" -> 1e6; case "b" -> 1e9; default -> 1; };
        try { return Double.parseDouble(n) * factor; }
        catch (NumberFormatException e) { return 0; }
    }

    public static String outputItem(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        String[][] types = {{"kelp", "dried_kelp_block"}, {"bamboo", "bamboo"}, {"cobble", "cobblestone"},
                {"charcoal", "charcoal"}, {"basalt", "basalt"}, {"bonemeal", "bone_meal"}, {"bone meal", "bone_meal"},
                {"pickle", "sea_pickle"}, {"cane", "sugar_cane"}, {"iron", "iron_ingot"}, {"gold", "gold_ingot"}};
        for (String[] type : types) if (t.contains(type[0])) return "minecraft:" + type[1];
        return null;
    }
}
