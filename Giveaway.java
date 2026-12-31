package de.auktion;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.world.item.ItemStack;
import static de.auktion.Draw.*;

public class Giveaway {
    public static final long SPIN = 8000;
    public static final int[] TIMES = {30, 60, 120, 300, 600, 900, 1800, 3600, 7200};
    public static ItemStack item = ItemStack.EMPTY;
    public static BigDecimal price = BigDecimal.ONE;
    public static final List<String> players = new ArrayList<>();
    private static final Map<String, BigDecimal> partly = new LinkedHashMap<>();
    private static long end, spinStart; // spinStart 0 = Zahlungen noch offen
    private static int winner;

    public static boolean running() { return !item.isEmpty() && (spinStart == 0 || !done()); }
    public static boolean accepting() { return !item.isEmpty() && spinStart == 0; }
    public static boolean spun() { return !item.isEmpty() && spinStart > 0; }
    public static boolean done() { return spun() && System.currentTimeMillis() - spinStart >= SPIN; }
    public static String winnerName() { return players.get(winner); }

    public static String timeLeft() {
        long s = Math.max(0, (end - System.currentTimeMillis() + 999) / 1000);
        return format((int) s);
    }

    public static String format(int s) {
        if (s >= 3600) return String.format("%d:%02d:%02d h", s / 3600, s / 60 % 60, s % 60);
        return String.format("%d:%02d min", s / 60, s % 60);
    }

    public static void start(ItemStack stack, BigDecimal cost, int seconds) {
        clear();
        AuktionClient.gambling = false;
        item = stack.copy();
        price = cost;
        end = System.currentTimeMillis() + seconds * 1000L;
    }

    public static void clear() {
        item = ItemStack.EMPTY;
        players.clear();
        partly.clear();
        spinStart = 0;
    }

    public static void cancel() {
        if (!accepting()) return;
        players.forEach(p -> AuktionClient.owe(p, price));
        partly.forEach(AuktionClient::owe);
        clear();
    }

    /** Jeder Spieler ist einmal dabei, alles Zuviel geht zurück */
    public static void pay(String player, BigDecimal amount) {
        if (players.contains(player)) {
            AuktionClient.owe(player, amount);
            return;
        }
        BigDecimal total = partly.getOrDefault(player, BigDecimal.ZERO).add(amount);
        if (total.compareTo(price) < 0) {
            partly.put(player, total);
            return;
        }
        partly.remove(player);
        players.add(player);
        if (total.compareTo(price) > 0) AuktionClient.owe(player, total.subtract(price));
    }

    public static void draw() {
        if (!accepting()) return;
        partly.forEach(AuktionClient::owe);
        partly.clear();
        if (players.isEmpty()) {
            clear();
            return;
        }
        winner = new SecureRandom().nextInt(players.size());
        spinStart = System.currentTimeMillis();
    }

    public static void tick() {
        if (accepting() && System.currentTimeMillis() >= end) draw();
    }

    public static void wheel(GuiGraphicsExtractor g, int cx, int cy, int r) {
        if (players.isEmpty()) return;
        int n = players.size(), slots = 12, size = Math.max(8, r / 4);
        double t = Math.min(1, (System.currentTimeMillis() - spinStart) / (double) SPIN);
        int last = n * (int) Math.ceil(40.0 / n) + winner;
        double pos = last * (1 - Math.pow(1 - t, 3));
        round(g, cx - r - 3, cy - r - 3, r * 2 + 6, r * 2 + 6, r + 3, GREEN);
        round(g, cx - r, cy - r, r * 2, r * 2, r, DARK);
        var connection = Minecraft.getInstance().getConnection();
        int first = (int) Math.floor(pos) - slots / 2 + 1;
        for (int j = first; j < first + slots; j++) {
            double angle = (j - pos) * 2 * Math.PI / slots;
            int x = cx + (int) Math.round(Math.sin(angle) * (r - size)) - size / 2;
            int y = cy - (int) Math.round(Math.cos(angle) * (r - size)) - size / 2;
            String name = players.get(Math.floorMod(j, n));
            var info = connection == null ? null : connection.getPlayerInfo(name);
            if (info != null) PlayerFaceExtractor.extractRenderState(g, info.getSkin(), x, y, size);
            else center(g, name.substring(0, 1), x + size / 2, y, WHITE);
        }
        round(g, cx - 2, cy - r - 7, 4, 10, 2, WHITE); // Zeiger oben
        center(g, players.get(Math.floorMod((int) Math.round(pos), n)), cx, cy - 4, t >= 1 ? GREEN : WHITE);
    }

    /** Rad oben links, wenn kein Menü offen ist */
    public static void hud(GuiGraphicsExtractor g) {
        if (Minecraft.getInstance().gui.screen() != null || !spun()) return;
        if (System.currentTimeMillis() - spinStart < SPIN + 6000) wheel(g, 56, 62, 46);
    }
}
