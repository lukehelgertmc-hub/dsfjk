package de.farmmenu;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Niedrigster Stückpreis im Auktionshaus über die offizielle DonutSMP-API (nur lesen). */
public final class Prices {
    private record Entry(Double price, long time) {}
    private final Map<String, Entry> cache = new ConcurrentHashMap<>();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    public volatile String error = "";

    public Double cached(String item) {
        Entry e = cache.get(item);
        return e == null ? null : e.price();
    }

    /** Blockiert, darum nur im Hintergrund-Thread aufrufen. */
    public void fetch(String item, String key) throws Exception {
        Entry e = cache.get(item);
        if (e != null && System.currentTimeMillis() - e.time() < 600_000) return;
        JsonObject body = new JsonObject();
        body.addProperty("search", item.replace("minecraft:", "").replace('_', ' '));
        body.addProperty("sort", "lowest_price");
        HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.donutsmp.net/v1/auction/list/1"))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + key)
                .header("Content-Type", "application/json")
                .method("GET", HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        Thread.sleep(300); // Limit: 250 Anfragen pro Minute
        if (res.statusCode() != 200) throw new IllegalStateException("API-Fehler " + res.statusCode());
        Double best = null;
        JsonArray list = JsonParser.parseString(res.body()).getAsJsonObject().getAsJsonArray("result");
        if (list != null) for (JsonElement el : list) {
            JsonObject o = el.getAsJsonObject(), it = o.getAsJsonObject("item");
            if (it == null || !it.has("id") || !item.equals(it.get("id").getAsString())) continue;
            int count = it.has("count") ? Math.max(1, it.get("count").getAsInt()) : 1;
            double unit = o.get("price").getAsDouble() / count;
            if (best == null || unit < best) best = unit;
        }
        cache.put(item, new Entry(best, System.currentTimeMillis()));
    }
}
