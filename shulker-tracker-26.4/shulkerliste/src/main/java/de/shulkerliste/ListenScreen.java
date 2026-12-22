package de.shulkerliste;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

public class ListenScreen extends Screen {
    private int seite;
    private String eingabe = "";

    public ListenScreen() {
        super(Component.literal("Shulker-Tracker"));
    }

    private record Zeile(String text, Runnable klick, Runnable loeschen) {}

    @Override
    protected void init() {
        String welt = ShulkerListe.welt(minecraft);
        int x = width / 2 - 155;

        var feld = new EditBox(font, x, 10, 310, 20, Component.literal("Eigener Name"));
        feld.setValue(eingabe);
        feld.setHint(Component.literal("Name eingeben, dann unten + Shulker anklicken"));
        feld.setResponder(t -> eingabe = t);
        addRenderableWidget(feld);

        List<Zeile> zeilen = new ArrayList<>();
        var inv = minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!ShulkerListe.istShulker(s) || ShulkerListe.finde(welt, s) != null) continue;
            zeilen.add(new Zeile("+ Registrieren: " + s.getHoverName().getString(), () -> {
                var e = new ShulkerListe.Eintrag();
                e.welt = welt;
                e.farbe = ShulkerListe.farbe(s);
                e.itemName = ShulkerListe.itemName(s);
                e.inhalt = ShulkerListe.inhalt(s);
                e.alias = eingabe.isBlank() ? s.getHoverName().getString() : eingabe.trim();
                ShulkerListe.setze(e, "Im Inventar", minecraft.level.dimension().identifier().toString(), minecraft.player.blockPosition());
                ShulkerListe.LISTE.add(e);
                eingabe = "";
            }, null));
        }
        for (var e : ShulkerListe.LISTE) {
            if (!e.welt.equals(welt)) continue;
            String text = e.alias + " | " + e.ort + " " + e.x + " " + e.y + " " + e.z + " " + e.dimension.replace("minecraft:", "");
            zeilen.add(new Zeile((ShulkerListe.ziel == e ? "★ " : "") + text,
                    () -> ShulkerListe.ziel = ShulkerListe.ziel == e ? null : e,
                    () -> {
                        ShulkerListe.LISTE.remove(e);
                        if (ShulkerListe.ziel == e) ShulkerListe.ziel = null;
                    }));
        }

        int proSeite = Math.max(1, (height - 70) / 22);
        int seiten = Math.max(1, (zeilen.size() + proSeite - 1) / proSeite);
        seite = Math.min(seite, seiten - 1);
        int y = 36;
        for (var z : zeilen.stream().skip((long) seite * proSeite).limit(proSeite).toList()) {
            knopf(z.text(), x, y, 286, () -> aendern(z.klick()));
            if (z.loeschen() != null) knopf("X", x + 290, y, 20, () -> aendern(z.loeschen()));
            y += 22;
        }
        knopf("Seite " + (seite + 1) + "/" + seiten, x, height - 26, 150, () -> {
            seite = (seite + 1) % seiten;
            rebuildWidgets();
        });
        knopf("Schließen", x + 160, height - 26, 150, this::onClose);
    }

    private void aendern(Runnable aktion) {
        aktion.run();
        ShulkerListe.speichern();
        rebuildWidgets();
    }

    private void knopf(String text, int x, int y, int breite, Runnable aktion) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> aktion.run()).bounds(x, y, breite, 20).build());
    }
}
