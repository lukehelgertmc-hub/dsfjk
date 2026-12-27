package de.farmmenu;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

/** Liest .litematic-Dateien und zählt die benötigten Items. */
public final class Litematic {
    public record Info(Map<String, Long> materials, String title, String author, String description, String size) {}

    public static Info load(Path file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Files.newInputStream(file))))) {
            if (in.readByte() != 10) throw new IOException("Keine Litematic-Datei");
            in.readUTF();
            Map<?, ?> root = (Map<?, ?>) read(in, 10, 0);
            Map<String, Long> out = new TreeMap<>();
            for (Object r : ((Map<?, ?>) root.get("Regions")).values()) count((Map<?, ?>) r, out);
            Map<?, ?> meta = root.get("Metadata") instanceof Map<?, ?> m ? m : Map.of();
            String size = meta.get("EnclosingSize") instanceof Map<?, ?> e ? e.get("x") + "x" + e.get("y") + "x" + e.get("z") : "?";
            return new Info(out, text(meta, "Name"), text(meta, "Author"), text(meta, "Description"), size);
        } catch (ClassCastException | NullPointerException e) {
            throw new IOException("Datei ist beschädigt", e);
        }
    }

    private static String text(Map<?, ?> m, String key) {
        return m.get(key) instanceof String s ? s : "";
    }

    private static Object read(DataInputStream in, int type, int depth) throws IOException {
        if (depth > 64) throw new IOException("Zu tief verschachtelt");
        switch (type) {
            case 1: return in.readByte();
            case 2: return in.readShort();
            case 3: return in.readInt();
            case 4: return in.readLong();
            case 5: return in.readFloat();
            case 6: return in.readDouble();
            case 7: { byte[] b = new byte[length(in)]; in.readFully(b); return b; }
            case 8: return in.readUTF();
            case 9: {
                int t = in.readByte(), n = in.readInt();
                if (n > 50_000_000) throw new IOException("Liste zu groß");
                List<Object> l = new ArrayList<>();
                for (int i = 0; i < n; i++) l.add(read(in, t, depth + 1));
                return l;
            }
            case 10: {
                Map<String, Object> m = new HashMap<>();
                for (int t = in.readByte(); t != 0; t = in.readByte()) m.put(in.readUTF(), read(in, t, depth + 1));
                return m;
            }
            case 11: { int[] a = new int[length(in)]; for (int i = 0; i < a.length; i++) a[i] = in.readInt(); return a; }
            case 12: { long[] a = new long[length(in)]; for (int i = 0; i < a.length; i++) a[i] = in.readLong(); return a; }
            default: throw new IOException("Unbekannter NBT-Typ " + type);
        }
    }

    private static int length(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 20_000_000) throw new IOException("Array zu groß");
        return n;
    }

    private static void count(Map<?, ?> region, Map<String, Long> out) throws IOException {
        Map<?, ?> size = (Map<?, ?>) region.get("Size");
        long volume = 1;
        for (String k : new String[]{"x", "y", "z"}) volume *= Math.abs((long) (Integer) size.get(k));
        List<?> palette = (List<?>) region.get("BlockStatePalette");
        long[] data = (long[]) region.get("BlockStates");
        int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
        if (volume * bits > data.length * 64L) throw new IOException("Blockdaten unvollständig");
        long[] used = new long[palette.size()];
        long mask = (1L << bits) - 1;
        for (long i = 0; i < volume; i++) {
            long bit = i * bits;
            int idx = (int) (bit >>> 6), off = (int) (bit & 63);
            long v = data[idx] >>> off;
            if (off + bits > 64) v |= data[idx + 1] << (64 - off);
            int p = (int) (v & mask);
            if (p < used.length) used[p]++;
        }
        for (int p = 0; p < used.length; p++) if (used[p] > 0) add((Map<?, ?>) palette.get(p), used[p], out);
    }

    private static void add(Map<?, ?> state, long n, Map<String, Long> out) {
        String id = ((String) state.get("Name")).replace("minecraft:", "");
        Map<?, ?> p = state.get("Properties") instanceof Map<?, ?> m ? m : Map.of();
        if (id.endsWith("air") && !id.endsWith("stair")) return;
        if (Set.of("piston_head", "moving_piston", "fire", "soul_fire", "bubble_column", "water", "nether_portal").contains(id)) return;
        if ("upper".equals(p.get("half")) && !id.endsWith("stairs") && !id.endsWith("trapdoor")) return;
        if ("head".equals(p.get("part"))) return;
        if (id.equals("lava")) { if (!"0".equals(p.get("level"))) return; id = "lava_bucket"; }
        if ("double".equals(p.get("type")) && id.endsWith("_slab")) n *= 2;
        for (String key : new String[]{"pickles", "candles", "layers", "eggs"})
            if (p.get(key) instanceof String s) n *= Integer.parseInt(s);
        id = switch (id) {
            case "redstone_wire" -> "redstone";
            case "tripwire" -> "string";
            case "kelp_plant" -> "kelp";
            case "bamboo_sapling" -> "bamboo";
            case "farmland", "dirt_path" -> "dirt";
            case "wheat" -> "wheat_seeds";
            case "carrots" -> "carrot";
            case "potatoes" -> "potato";
            case "sweet_berry_bush" -> "sweet_berries";
            case "water_cauldron", "lava_cauldron", "powder_snow_cauldron" -> "cauldron";
            default -> id.replace("wall_torch", "torch").replace("_wall_hanging_sign", "_hanging_sign")
                         .replace("_wall_sign", "_sign").replace("_wall_banner", "_banner");
        };
        out.merge("minecraft:" + id, n, Long::sum);
    }
}
