package de.farmmenu;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class FarmMenuMod implements ClientModInitializer {
    public record Schematic(String name, Litematic.Info info, String item, double claimed) {
        Map<String, Long> materials() { return info.materials(); }
    }

    static final Prices PRICES = new Prices();
    static Config config;
    static volatile List<Schematic> farms = List.of();
    static volatile boolean loading;
    private boolean open;

    private static Path configFile() { return FabricLoader.getInstance().getConfigDir().resolve("farmmenu.json"); }

    @Override
    public void onInitializeClient() {
        config = Config.load(configFile());
        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Farm-Menü öffnen", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, KeyBinding.Category.MISC));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) {
                if (client.currentScreen == null) {
                    reload();
                    client.setScreen(new FarmScreen());
                }
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (open) { open = false; client.setScreen(new FarmScreen()); }
        });
        ClientCommandRegistrationCallback.EVENT.register((d, access) -> d.register(literal("farm")
            .executes(c -> { reload(); open = true; return 1; })
            .then(literal("key").then(argument("key", StringArgumentType.greedyString()).executes(c -> {
                config.apiKey = StringArgumentType.getString(c, "key").trim();
                return saved(c.getSource());
            })))
            .then(literal("stunden").then(argument("h", DoubleArgumentType.doubleArg(0, 24)).executes(c -> {
                config.hoursPerDay = DoubleArgumentType.getDouble(c, "h");
                return saved(c.getSource());
            })))
            // /farm set <nr> <item> <menge pro stunde> [laufende kosten pro stunde]
            .then(literal("set").then(argument("nr", IntegerArgumentType.integer(1))
                .then(argument("item", StringArgumentType.word())
                .then(argument("menge", DoubleArgumentType.doubleArg(0))
                    .executes(c -> set(c.getSource(), IntegerArgumentType.getInteger(c, "nr"),
                        StringArgumentType.getString(c, "item"), DoubleArgumentType.getDouble(c, "menge"), 0))
                    .then(argument("kosten", DoubleArgumentType.doubleArg(0))
                        .executes(c -> set(c.getSource(), IntegerArgumentType.getInteger(c, "nr"),
                            StringArgumentType.getString(c, "item"), DoubleArgumentType.getDouble(c, "menge"),
                            DoubleArgumentType.getDouble(c, "kosten")))))))) 
            .then(literal("preis").then(argument("item", StringArgumentType.word())
                .then(argument("preis", DoubleArgumentType.doubleArg(0)).executes(c -> {
                    String item = "minecraft:" + StringArgumentType.getString(c, "item");
                    double price = DoubleArgumentType.getDouble(c, "preis");
                    if (price == 0) config.sellPrices.remove(item); else config.sellPrices.put(item, price);
                    return saved(c.getSource());
                }))))
        ));
    }

    private static int saved(FabricClientCommandSource source) {
        config.save(configFile());
        source.sendFeedback(Text.literal("Gespeichert."));
        return 1;
    }

    private static int set(FabricClientCommandSource source, int nr, String item, double amount, double cost) {
        if (nr > farms.size()) {
            source.sendError(Text.literal("Nummer unbekannt. Erst /farm öffnen."));
            return 0;
        }
        Config.Farm f = new Config.Farm();
        f.item = "minecraft:" + item;
        f.perHour = amount;
        f.costPerHour = cost;
        config.farms.put(farms.get(nr - 1).name(), f);
        return saved(source);
    }

    private static void scan(Path root, int depth, Map<String, Schematic> out, List<String> broken) throws IOException {
        try (Stream<Path> files = Files.walk(root, depth)) {
            for (Path p : files.filter(f -> f.toString().toLowerCase(Locale.ROOT).endsWith(".litematic")).toList()) {
                String file = p.getFileName().toString();
                String name = file.substring(0, file.length() - ".litematic".length());
                try {
                    Litematic.Info info = Litematic.load(p);
                    String text = name + " " + info.title() + " " + info.description();
                    if (!Stats.isFarm(text, info.materials())) continue;
                    out.putIfAbsent(name, new Schematic(name, info, Stats.outputItem(text), Stats.claimedPerHour(text)));
                } catch (IOException e) {
                    broken.add(name);
                }
            }
        }
    }

    /** Sucht Farmen in schematics (mit Unterordnern) und im Download-Ordner, danach die Preise. */
    static void reload() {
        if (loading) return;
        loading = true;
        Path dir = FabricLoader.getInstance().getGameDir().resolve("schematics");
        Path downloads = Path.of(System.getProperty("user.home"), "Downloads");
        Thread t = new Thread(() -> {
            try {
                Files.createDirectories(dir);
                Map<String, Schematic> byName = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                List<String> broken = new ArrayList<>();
                scan(dir, 8, byName, broken);
                if (Files.isDirectory(downloads)) scan(downloads, 1, byName, broken);
                List<Schematic> found = new ArrayList<>(byName.values());
                farms = List.copyOf(found);
                PRICES.error = broken.isEmpty() ? "" : "Nicht lesbar: " + String.join(", ", broken);
                if (config.apiKey.isEmpty()) {
                    PRICES.error = "Kein API-Key: erst /api, dann /farm key <key>";
                    return;
                }
                Set<String> items = new LinkedHashSet<>();
                for (Schematic s : found) items.addAll(s.materials().keySet());
                for (Schematic s : found) if (s.item() != null) items.add(s.item());
                for (Config.Farm f : List.copyOf(config.farms.values())) items.add(f.item);
                for (String item : items) PRICES.fetch(item, config.apiKey);
            } catch (Exception e) {
                PRICES.error = "Fehler: " + e.getMessage();
            } finally {
                loading = false;
            }
        }, "farmmenu-loader");
        t.setDaemon(true);
        t.start();
    }
}
