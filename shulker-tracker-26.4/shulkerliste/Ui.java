package de.shulkerliste;

import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.List;

final class Ui {
    private static final Path DATEI = FabricLoader.getInstance().getConfigDir().resolve("shulkertracker-ui.txt");
    static boolean deutsch = false, dunkel = true;

    static {
        try {
            if (Files.exists(DATEI)) {
                List<String> z = Files.readAllLines(DATEI);
                deutsch = z.contains("de");
                dunkel = !z.contains("light");
            }
        } catch (Exception e) {
            System.err.println("UI settings: " + e);
        }
    }

    static void speichern() {
        try {
            Files.write(DATEI, List.of(deutsch ? "de" : "en", dunkel ? "dark" : "light"));
        } catch (Exception e) {
            System.err.println("UI settings: " + e);
        }
    }

    static String t(String en, String de) {
        return deutsch ? de : en;
    }

    static String ort(String o) {
        if (deutsch) return o;
        return o.replace("Hingestellt", "Placed").replace("Im Inventar", "In inventory")
                .replace("Abgebaut bei", "Broken at").replace("In: ", "In: ");
    }
}
