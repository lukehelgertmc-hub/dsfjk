package de.farmmenu;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.*;

public class FarmScreen extends Screen {
    private static final int ROWS = 6;
    private int page, selected;
    private List<FarmMenuMod.Schematic> shown = List.of();

    public FarmScreen() { super(Text.literal("Farm-Menü")); }

    @Override
    protected void init() {
        shown = FarmMenuMod.farms;
        for (int i = 0; i < ROWS && page * ROWS + i < shown.size(); i++) {
            int index = page * ROWS + i;
            String label = (index + 1) + ". " + shown.get(index).name();
            if (label.length() > 24) label = label.substring(0, 23) + "…";
            addDrawableChild(ButtonWidget.builder(Text.literal(label), b -> selected = index)
                    .dimensions(10, 30 + i * 22, 140, 20).build());
        }
        addDrawableChild(ButtonWidget.builder(Text.literal("<"), b -> turn(-1)).dimensions(10, 166, 68, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal(">"), b -> turn(1)).dimensions(82, 166, 68, 20).build());
    }

    private void turn(int step) {
        int last = Math.max(0, (shown.size() - 1) / ROWS);
        page = Math.max(0, Math.min(last, page + step));
        clearAndInit();
    }

    @Override
    public void tick() {
        if (shown != FarmMenuMod.farms) clearAndInit();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        line(ctx, "Farm-Menü" + (FarmMenuMod.loading ? " (lädt Preise...)" : ""), 10, 10);
        line(ctx, "§c" + FarmMenuMod.PRICES.error, 10, height - 14);
        if (shown.isEmpty()) {
            line(ctx, "Keine Farm in schematics oder Downloads", 160, 34);
            return;
        }
        FarmMenuMod.Schematic s = shown.get(Math.min(selected, shown.size() - 1));
        double cost = 0;
        List<String> missing = new ArrayList<>();
        for (var m : s.materials().entrySet()) {
            Double p = FarmMenuMod.PRICES.cached(m.getKey());
            if (p == null) missing.add(m.getKey().replace("minecraft:", ""));
            else cost += p * m.getValue();
        }
        boolean complete = missing.isEmpty();
        int y = 34;
        line(ctx, s.name(), 160, y);
        long blocks = s.materials().values().stream().mapToLong(Long::longValue).sum();
        line(ctx, "Größe " + s.info().size() + ", " + blocks + " Items, "
                + s.materials().getOrDefault("minecraft:hopper", 0L) + " Trichter", 160, y += 12);
        if (!s.info().author().isEmpty()) line(ctx, "Von: " + s.info().author(), 160, y += 12);
        if (s.item() != null) line(ctx, "Erkannt: " + s.item().replace("minecraft:", ""), 160, y += 12);
        line(ctx, "Baukosten: " + (complete ? "" : "mind. ") + Calc.money(cost), 160, y += 14);
        line(ctx, "Ab Net Worth: " + (complete ? "" : "mind. ") + Calc.money(Calc.netWorth(cost)), 160, y += 12);

        Config.Farm f = FarmMenuMod.config.farms.get(s.name());
        if (f == null && s.claimed() > 0) {
            double hour = s.claimed();
            line(ctx, "§eLaut Ersteller, nicht geprüft:", 160, y += 14);
            line(ctx, "Profit/Stunde: " + Calc.money(hour), 160, y += 12);
            line(ctx, "Profit/Tag: " + Calc.money(hour * FarmMenuMod.config.hoursPerDay), 160, y += 12);
            line(ctx, complete ? Calc.verdict(cost, hour) : "§7Urteil offen: Preise fehlen", 160, y += 12);
        } else if (f == null) {
            line(ctx, "Profit: erst /farm set " + (shown.indexOf(s) + 1) + " <item> <menge/h>", 160, y += 14);
        } else {
            Double price = FarmMenuMod.config.sellPrices.get(f.item);
            if (price == null) price = FarmMenuMod.PRICES.cached(f.item);
            if (price == null) {
                line(ctx, "Kein Verkaufspreis: /farm preis <item> <preis>", 160, y += 14);
            } else {
                double hour = price * f.perHour - f.costPerHour;
                line(ctx, "Profit/Stunde: " + Calc.money(hour), 160, y += 14);
                line(ctx, "Profit/Tag: " + Calc.money(hour * FarmMenuMod.config.hoursPerDay)
                        + " (" + Math.round(FarmMenuMod.config.hoursPerDay) + " Std.)", 160, y += 12);
                line(ctx, complete ? Calc.verdict(cost, hour) : "§7Urteil offen: Preise fehlen", 160, y += 12);
            }
        }
        if (!complete) line(ctx, "§7Ohne Preis: " + String.join(", ", missing.subList(0, Math.min(3, missing.size())))
                + (missing.size() > 3 ? " +" + (missing.size() - 3) : ""), 160, y += 14);
    }

    private void line(DrawContext ctx, String text, int x, int y) {
        ctx.drawTextWithShadow(textRenderer, text, x, y, 0xFFFFFFFF);
    }
}
