package de.auktion;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;

public class Draw {
    public static final int DARK = 0xF0071A10, GREEN = 0xFF22C55E, MID = 0xFF14532D,
            HOVER = 0xFF1F7A43, WHITE = 0xFFFFFFFF, LIGHT = 0xFF86EFAC, RED = 0xFFEF4444;
    private static final Style SMOOTH = Style.EMPTY.withFont(
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("auktion", "smooth")));

    public static void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(Minecraft.getInstance().font, Component.literal(s).withStyle(SMOOTH), x, y, color, false);
    }

    public static void center(GuiGraphicsExtractor g, String s, int cx, int y, int color) {
        var font = Minecraft.getInstance().font;
        Component c = Component.literal(s).withStyle(SMOOTH);
        g.text(font, c, cx - font.width(c) / 2, y, color, false);
    }

    /** Abgerundetes Rechteck in echten Bildschirmpixeln, mit weichen Kanten */
    public static void round(GuiGraphicsExtractor g, float x, float y, float w, float h, float radius, int color) {
        float s = (float) Minecraft.getInstance().getWindow().getGuiScale();
        int px = Math.round(x * s), py = Math.round(y * s), pw = Math.round(w * s), ph = Math.round(h * s);
        float rx = Math.min(radius * s, pw / 2f), ry = Math.min(radius * s, ph / 2f);
        g.pose().pushMatrix();
        g.pose().scale(1 / s, 1 / s);
        for (int row = 0; row < ph; row++) {
            float d = Math.max(ry - row - 0.5f, row + 0.5f - (ph - ry));
            float inset = 0;
            if (d > 0 && ry > 0) inset = rx * (1 - (float) Math.sqrt(Math.max(0, 1 - (d / ry) * (d / ry))));
            int full = (int) Math.ceil(inset);
            g.fill(px + full, py + row, px + pw - full, py + row + 1, color);
            if (full > inset) {
                int soft = ((int) ((color >>> 24) * (full - inset)) << 24) | (color & 0xFFFFFF);
                g.fill(px + full - 1, py + row, px + full, py + row + 1, soft);
                g.fill(px + pw - full, py + row, px + pw - full + 1, py + row + 1, soft);
            }
        }
        g.pose().popMatrix();
    }

    public static void coin(GuiGraphicsExtractor g, float cx, float cy, float r) {
        var bet = AuktionClient.current;
        long age = System.currentTimeMillis() - AuktionClient.spinStart;
        boolean spinning = bet != null && age < AuktionClient.SPIN;
        double angle = spinning ? Math.pow(1 - age / (double) AuktionClient.SPIN, 2) * 40 : 0;
        boolean green = bet == null || (Math.cos(angle) >= 0 ? bet.win() : !bet.win());
        float half = r * (float) Math.max(0.1, Math.abs(Math.cos(angle)));
        round(g, cx - half, cy - r, half * 2, r * 2, r, green ? 0xFF15803D : 0xFF991B1B);
        round(g, cx - half * 0.82f, cy - r * 0.82f, half * 1.64f, r * 1.64f, r, green ? GREEN : RED);
        center(g, "$", (int) cx, (int) cy - 4, WHITE);
    }

    /** Anzeige oben links, während man herumläuft */
    public static void hud(GuiGraphicsExtractor g) {
        var bet = AuktionClient.current;
        long age = System.currentTimeMillis() - AuktionClient.spinStart;
        if (!AuktionClient.gambling && (bet == null || age > AuktionClient.SPIN + AuktionClient.PAUSE)) return;
        round(g, 6, 6, 170, 44, 10, DARK);
        coin(g, 28, 28, 16);
        if (bet == null) {
            text(g, "Gambling AN", 52, 16, LIGHT);
            text(g, "Warte auf Einsätze", 52, 30, WHITE);
            return;
        }
        text(g, bet.player(), 52, 12, WHITE);
        text(g, "Einsatz $" + AuktionClient.money(bet.amount()), 52, 24, LIGHT);
        if (age >= AuktionClient.SPIN)
            text(g, bet.win() ? "GEWONNEN!" : "Verloren", 52, 36, bet.win() ? GREEN : RED);
    }
}
