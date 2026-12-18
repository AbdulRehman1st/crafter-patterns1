package net.crafterpatterns;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.text.Text;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Holds built-in and custom patterns. Mask = 9 chars, row by row; 'X' = slot disabled, '.' = slot enabled. */
public final class PatternManager {

    public static final class Pattern {
        public final String name;
        public final String mask;
        public final boolean builtin;

        public Pattern(String name, String mask, boolean builtin) {
            this.name = name;
            this.mask = mask;
            this.builtin = builtin;
        }

        public boolean isDisabled(int slot) {
            return mask.charAt(slot) == 'X';
        }

        public Text preview() {
            StringBuilder sb = new StringBuilder("\u25A0 = disabled   \u25A1 = enabled\n");
            for (int r = 0; r < 3; r++) {
                for (int c = 0; c < 3; c++) {
                    sb.append(isDisabled(r * 3 + c) ? "\u25A0" : "\u25A1");
                    if (c < 2) sb.append(' ');
                }
                if (r < 2) sb.append('\n');
            }
            return Text.literal(sb.toString());
        }
    }

    /** Plain class for Gson. */
    private static final class Saved {
        String name;
        String mask;
    }

    private static final List<Pattern> BUILTIN = List.of(
            new Pattern("Enable all",      ".........", true),
            new Pattern("Disable all",     "XXXXXXXXX", true),
            new Pattern("Checker",         "X.X.X.X.X", true),
            new Pattern("Ring (border)",   "XXXX.XXXX", true),
            new Pattern("Plus",            ".X.XXX.X.", true),
            new Pattern("Corners",         "X.X...X.X", true),
            new Pattern("Top row",         "XXX......", true),
            new Pattern("Middle row",      "...XXX...", true),
            new Pattern("Bottom row",      "......XXX", true),
            new Pattern("Left column",     "X..X..X..", true),
            new Pattern("Middle column",   ".X..X..X.", true),
            new Pattern("Right column",    "..X..X..X", true),
            new Pattern("Diagonal \\",     "X...X...X", true),
            new Pattern("Diagonal /",      "..X.X.X..", true)
    );

    private static final List<Pattern> CUSTOM = new ArrayList<>();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private PatternManager() {}

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("crafter_patterns.json");
    }

    public static List<Pattern> all() {
        List<Pattern> list = new ArrayList<>(BUILTIN);
        list.addAll(CUSTOM);
        return list;
    }

    public static void load() {
        CUSTOM.clear();
        Path p = file();
        if (!Files.exists(p)) return;
        try (Reader r = Files.newBufferedReader(p)) {
            List<Saved> saved = GSON.fromJson(r, new TypeToken<List<Saved>>() {}.getType());
            if (saved == null) return;
            for (Saved s : saved) {
                if (s != null && s.name != null && s.mask != null && s.mask.length() == 9) {
                    CUSTOM.add(new Pattern(s.name, s.mask, false));
                }
            }
        } catch (Exception e) {
            CrafterPatternsClient.LOGGER.error("Could not read crafter_patterns.json", e);
        }
    }

    public static void save() {
        List<Saved> out = new ArrayList<>();
        for (Pattern p : CUSTOM) {
            Saved s = new Saved();
            s.name = p.name;
            s.mask = p.mask;
            out.add(s);
        }
        try (Writer w = Files.newBufferedWriter(file())) {
            GSON.toJson(out, w);
        } catch (Exception e) {
            CrafterPatternsClient.LOGGER.error("Could not write crafter_patterns.json", e);
        }
    }

    public static void addCustom(boolean[] disabled) {
        StringBuilder mask = new StringBuilder();
        for (int i = 0; i < 9; i++) mask.append(disabled[i] ? 'X' : '.');
        int n = CUSTOM.size() + 1;
        String name;
        do {
            name = "Custom " + n++;
            final String candidate = name;
            if (CUSTOM.stream().noneMatch(p -> p.name.equals(candidate))) break;
        } while (true);
        CUSTOM.add(new Pattern(name, mask.toString(), false));
        save();
    }

    public static void removeCustom(Pattern p) {
        CUSTOM.remove(p);
        save();
    }
}
