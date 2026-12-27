package de.farmmenu;

import java.util.Locale;

public final class Calc {
    public static String money(double v) {
        String sign = v < 0 ? "-" : "";
        v = Math.abs(v);
        if (v >= 1e9) return sign + String.format(Locale.GERMANY, "%.2f Mrd $", v / 1e9);
        if (v >= 1e6) return sign + String.format(Locale.GERMANY, "%.2f Mio $", v / 1e6);
        if (v >= 1e3) return sign + String.format(Locale.GERMANY, "%.1f Tsd $", v / 1e3);
        return sign + String.format(Locale.GERMANY, "%.0f $", v);
    }

    /** Faustregel: Eine Farm sollte höchstens 25 % vom Vermögen kosten. */
    public static double netWorth(double cost) { return cost * 4; }

    public static String verdict(double cost, double profitPerHour) {
        if (profitPerHour <= 0) return "§cLohnt sich nicht";
        double hours = cost / profitPerHour;
        String payback = String.format(Locale.GERMANY, " (bezahlt nach %.1f Std.)", hours);
        if (hours <= 24) return "§aLohnt sich" + payback;
        if (hours <= 72) return "§eGeht so" + payback;
        return "§cLohnt sich kaum" + payback;
    }
}
