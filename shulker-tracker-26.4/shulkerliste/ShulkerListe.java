package de.shulkerliste;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.*;
import java.util.*;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.inventory.Slot;

public class ShulkerListe implements ClientModInitializer {
    public static class Eintrag {
        String welt, alias, farbe, itemName, inhalt, ort, dimension;
        int x, y, z;
    }
    private record Warten(BlockPos pos, ItemStack stack, int bis) {}

    static final List<Eintrag> LISTE = new ArrayList<>();
    static Eintrag ziel;
    private final List<Warten> warten = new ArrayList<>();
    private static final Path DATEI = FabricLoader.getInstance().getConfigDir().resolve("shulkertracker.json");
    private BlockPos geklickt;
    private int tick, offen, ohneMenue;

    static boolean istShulker(ItemStack s) {
        return s.getItem() instanceof BlockItem b && b.getBlock() instanceof ShulkerBoxBlock;
    }
    static String farbe(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }
    static String itemName(ItemStack s) {
        var n = s.get(DataComponents.CUSTOM_NAME);
        return n == null ? "" : n.getString();
    }
    private static String abdruck(List<ItemStack> stacks) {
        return stacks.stream().filter(i -> !i.isEmpty())
                .map(i -> BuiltInRegistries.ITEM.getKey(i.getItem()) + "x" + i.getCount())
                .sorted().toList().toString();
    }
    static String inhalt(ItemStack s) {
        var liste = NonNullList.withSize(27, ItemStack.EMPTY);
        var c = s.get(DataComponents.CONTAINER);
        if (c != null) c.copyInto(liste);
        return abdruck(liste);
    }

    // Erst exakter Fingerabdruck, sonst nur bei eindeutigem Namen + Farbe
    static Eintrag finde(String welt, ItemStack s) {
        var kandidaten = LISTE.stream().filter(e -> e.welt.equals(welt) && e.farbe.equals(farbe(s)) && e.itemName.equals(itemName(s))).toList();
        String i = inhalt(s);
        var genau = kandidaten.stream().filter(e -> e.inhalt.equals(i)).toList();
        if (genau.size() == 1) return genau.get(0);
        return genau.isEmpty() && kandidaten.size() == 1 ? kandidaten.get(0) : null;
    }

    static boolean setze(Eintrag e, String ort, String dim, BlockPos p) {
        if (ort.equals(e.ort) && dim.equals(e.dimension) && p.getX() == e.x && p.getY() == e.y && p.getZ() == e.z) return false;
        e.ort = ort; e.dimension = dim; e.x = p.getX(); e.y = p.getY(); e.z = p.getZ();
        return true;
    }

    @Override
    public void onInitializeClient() {
        laden();
        var kategorie = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("shulkerliste", "main"));
        KeyMapping taste = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.shulkerliste.open", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, kategorie));

        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide()) return InteractionResult.PASS;
            geklickt = hit.getBlockPos().immutable();
            var stack = player.getItemInHand(hand);
            if (istShulker(stack)) {
                for (BlockPos p : List.of(hit.getBlockPos(), hit.getBlockPos().relative(hit.getDirection()))) {
                    if (!(level.getBlockState(p).getBlock() instanceof ShulkerBoxBlock)) {
                        warten.add(new Warten(p.immutable(), stack.copy(), tick + 10));
                    }
                }
            }
            return InteractionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (taste.consumeClick()) client.gui.setScreen(new ListenScreen());
            var player = client.player;
            if (client.level == null || player == null) {
                warten.clear(); geklickt = null; ziel = null;
                return;
            }
            tick++;
            String welt = welt(client);
            String dim = client.level.dimension().identifier().toString();
            boolean neu = false;

            for (var it = warten.iterator(); it.hasNext(); ) {
                Warten w = it.next();
                var block = client.level.getBlockState(w.pos()).getBlock();
                if (block instanceof ShulkerBoxBlock) {
                    Eintrag e = finde(welt, w.stack());
                    if (e != null) neu |= setze(e, "Hingestellt", dim, w.pos());
                    it.remove();
                } else if (tick > w.bis()) it.remove();
            }

            // Geöffnete Truhe, Hopper, Shulker usw.
            if (player.containerMenu != player.inventoryMenu && geklickt != null) {
                ohneMenue = 0;
                var block = client.level.getBlockState(geklickt).getBlock();
                List<ItemStack> fremd = new ArrayList<>();
                for (Slot slot : player.containerMenu.slots) {
                    if (slot.container != player.getInventory()) fremd.add(slot.getItem());
                }
                if (block instanceof ShulkerBoxBlock) {
                    if (++offen > 10) {
                        for (Eintrag e : LISTE) {
                            if (e.welt.equals(welt) && "Hingestellt".equals(e.ort) && dim.equals(e.dimension)
                                    && geklickt.equals(new BlockPos(e.x, e.y, e.z))) {
                                String i = abdruck(fremd);
                                neu |= !i.equals(e.inhalt);
                                e.inhalt = i;
                            }
                        }
                    }
                } else {
                    for (ItemStack s : fremd) {
                        if (!istShulker(s)) continue;
                        Eintrag e = finde(welt, s);
                        if (e != null) neu |= setze(e, "In: " + block.getName().getString(), dim, geklickt);
                    }
                }
            } else {
                offen = 0;
                if (++ohneMenue > 40) geklickt = null;
            }

            if (tick % 10 == 0) {
                var inv = player.getInventory();
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    ItemStack s = inv.getItem(i);
                    if (!istShulker(s)) continue;
                    Eintrag e = finde(welt, s);
                    if (e != null) neu |= setze(e, "Im Inventar", dim, player.blockPosition());
                }
                for (Eintrag e : LISTE) {
                    if (!e.welt.equals(welt) || !"Hingestellt".equals(e.ort) || !dim.equals(e.dimension)) continue;
                    if (!client.level.getChunkSource().hasChunk(e.x >> 4, e.z >> 4)) continue;
                    if (!(client.level.getBlockState(new BlockPos(e.x, e.y, e.z)).getBlock() instanceof ShulkerBoxBlock)) {
                        e.ort = "Abgebaut bei";
                        neu = true;
                    }
                }
            }

            // Wegpunkt: Richtung und Entfernung über der Hotbar
            if (ziel != null && tick % 5 == 0 && ziel.welt.equals(welt)) {
                String text;
                if (!ziel.dimension.equals(dim)) {
                    text = ziel.alias + ": " + Ui.t("in ", "in ") + ziel.dimension.replace("minecraft:", "");
                } else {
                    double dx = ziel.x + 0.5 - player.getX(), dz = ziel.z + 0.5 - player.getZ();
                    double winkel = Math.toDegrees(Math.atan2(-dx, dz)) - player.getYRot();
                    String[] pfeile = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
                    int r = Math.floorMod((int) Math.round(winkel / 45), 8);
                    text = pfeile[r] + " " + ziel.alias + " " + Math.round(Math.hypot(dx, dz)) + " m, " + Ui.t("height ", "Höhe ") + ziel.y;
                }
                player.sendOverlayMessage(Component.literal(text));
            }
            if (neu) speichern();
        });
    }

    static String welt(Minecraft client) {
        if (client.hasSingleplayerServer()) {
            return "sp:" + client.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
        }
        var server = client.getCurrentServer();
        return server != null ? server.ip : "unbekannt";
    }

    private static void laden() {
        try {
            if (Files.exists(DATEI)) {
                List<Eintrag> alt = new Gson().fromJson(Files.readString(DATEI), new TypeToken<List<Eintrag>>() {}.getType());
                if (alt != null) LISTE.addAll(alt);
            }
        } catch (Exception e) {
            System.err.println("Shulker-Liste konnte nicht geladen werden: " + e);
        }
    }

    static void speichern() {
        try {
            Files.writeString(DATEI, new Gson().toJson(LISTE));
        } catch (Exception e) {
            System.err.println("Shulker-Liste konnte nicht gespeichert werden: " + e);
        }
    }
}
