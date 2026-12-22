package de.shulkerliste;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;

public class ListenScreen extends Screen {
    private static final int AKZENT = 0xFF9B6BDF;
    private int seite, links, breite, anzahl;
    private String eingabe = "";
    private ShulkerListe.Eintrag loeschKandidat;

    public ListenScreen() {
        super(Component.literal("Shulker Tracker"));
    }

    private record Zeile(ItemStack icon, String titel, String info, boolean aktiv, Runnable klick, ShulkerListe.Eintrag eintrag) {}

    private static int flaeche() { return Ui.dunkel ? 0xF0181620 : 0xF0F2F0F7; }
    private static int karte() { return Ui.dunkel ? 0xFF262333 : 0xFFFFFFFF; }
    private static int hover() { return Ui.dunkel ? 0xFF353047 : 0xFFE5DDF5; }
    private static int schrift() { return Ui.dunkel ? 0xFFF4F1FA : 0xFF1F1B2A; }
    private static int grau() { return Ui.dunkel ? 0xFFA49DB8 : 0xFF6B647C; }

    @Override
    protected void init() {
        breite = Math.min(320, width - 24);
        links = (width - breite) / 2;
        String welt = ShulkerListe.welt(minecraft);

        knopf(Ui.deutsch ? "DE" : "EN", links + breite - 92, 14, 30, () -> {
            Ui.deutsch = !Ui.deutsch;
            Ui.speichern();
        });
        knopf(Ui.dunkel ? Ui.t("Dark", "Dunkel") : Ui.t("Light", "Hell"), links + breite - 58, 14, 50, () -> {
            Ui.dunkel = !Ui.dunkel;
            Ui.speichern();
        });

        var feld = new EditBox(font, links + 8, 36, breite - 16, 18, Component.literal("Name"));
        feld.setValue(eingabe);
        feld.setHint(Component.literal(Ui.t("Name for a new shulker...", "Name für neue Shulker...")));
        feld.setResponder(s -> eingabe = s);
        addRenderableWidget(feld);

        List<Zeile> zeilen = new ArrayList<>();
        var inv = minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!ShulkerListe.istShulker(s) || ShulkerListe.finde(welt, s) != null) continue;
            zeilen.add(new Zeile(s, "+ " + s.getHoverName().getString(), Ui.t("Click to register", "Klicken zum Registrieren"), false, () -> {
                var e = new ShulkerListe.Eintrag();
                e.welt = welt;
                e.farbe = ShulkerListe.farbe(s);
                e.itemName = ShulkerListe.itemName(s);
                e.inhalt = ShulkerListe.inhalt(s);
                e.alias = eingabe.isBlank() ? s.getHoverName().getString() : eingabe.trim();
                ShulkerListe.setze(e, "Im Inventar", minecraft.level.dimension().identifier().toString(), minecraft.player.blockPosition());
                ShulkerListe.LISTE.add(e);
                ShulkerListe.speichern();
                eingabe = "";
            }, null));
        }
        anzahl = 0;
        for (var e : ShulkerListe.LISTE) {
            if (!e.welt.equals(welt)) continue;
            anzahl++;
            var icon = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(e.farbe)));
            String info = Ui.ort(e.ort) + "  " + e.x + " " + e.y + " " + e.z + "  " + e.dimension.replace("minecraft:", "");
            boolean aktiv = ShulkerListe.ziel == e;
            zeilen.add(new Zeile(icon, (aktiv ? "★ " : "") + e.alias, info, aktiv,
                    () -> ShulkerListe.ziel = aktiv ? null : e, e));
        }

        int proSeite = Math.max(1, (height - 96) / 32);
        int seiten = Math.max(1, (zeilen.size() + proSeite - 1) / proSeite);
        seite = Math.min(seite, seiten - 1);
        int y = 60;
        for (var z : zeilen.stream().skip((long) seite * proSeite).limit(proSeite).toList()) {
            var e = z.eintrag();
            addRenderableWidget(new Karte(links + 8, y, breite - (e == null ? 16 : 46), z));
            if (e != null) {
                knopf(loeschKandidat == e ? "?" : "X", links + breite - 34, y + 4, 26, () -> {
                    if (loeschKandidat != e) {
                        loeschKandidat = e;
                        return;
                    }
                    ShulkerListe.LISTE.remove(e);
                    if (ShulkerListe.ziel == e) ShulkerListe.ziel = null;
                    ShulkerListe.speichern();
                });
            }
            y += 32;
        }
        if (seiten > 1) {
            knopf((seite + 1) + "/" + seiten + " >", links + 8, height - 30, 60, () -> seite = (seite + 1) % seiten);
        }
        knopf(Ui.t("Close", "Schließen"), links + breite - 88, height - 30, 80, this::onClose);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g) {
        super.extractBackground(g);
        g.fill(links, 6, links + breite, height - 6, flaeche());
        g.fill(links, 6, links + breite, 9, AKZENT);
        g.text(font, "Shulker Tracker", links + 10, 16, schrift());
        g.text(font, anzahl + Ui.t(" tracked", " gespeichert"), links + 10, 26, grau());
    }

    private void knopf(String text, int x, int y, int w, Runnable aktion) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> {
            aktion.run();
            if (minecraft.gui.screen() == this) rebuildWidgets();
        }).bounds(x, y, w, 18).build());
    }

    private class Karte extends Button.Plain {
        private final Zeile z;

        Karte(int x, int y, int w, Zeile z) {
            super(x, y, w, 28, Component.literal(z.titel()), b -> {
                z.klick().run();
                rebuildWidgets();
            }, DEFAULT_NARRATION);
            this.z = z;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g) {
            g.fill(getX(), getY(), getX() + width, getY() + height, isHovered() ? hover() : karte());
            if (z.aktiv() || z.eintrag() == null) g.fill(getX(), getY(), getX() + 3, getY() + height, AKZENT);
            g.item(z.icon(), getX() + 8, getY() + 6);
            g.text(font, font.plainSubstrByWidth(z.titel(), width - 36), getX() + 30, getY() + 5, schrift());
            g.text(font, font.plainSubstrByWidth(z.info(), width - 36), getX() + 30, getY() + 17, grau());
        }
    }
}
