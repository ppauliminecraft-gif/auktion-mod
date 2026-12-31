package de.auktion;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class AuktionScreen extends Screen {
    private static final int DARK = 0xF0071A10, GREEN = 0xFF22C55E, MID = 0xFF14532D,
            HOVER = 0xFF1F7A43, WHITE = 0xFFFFFFFF, LIGHT = 0xFF86EFAC, RED = 0xFFEF4444;

    private record Hit(int x, int y, int w, int h, Runnable action) {}
    private final List<Hit> hits = new ArrayList<>();
    private static String minText = "", maxText = "";
    private String page = "menu";
    private int selected = -1, seconds = 60, mx, my;
    private EditBox box;

    public AuktionScreen() {
        super(Component.literal("Auktion"));
    }

    private int left() { return width / 2 - 120; }
    private int top() { return height / 2 - 115; }

    private void go(String next) {
        page = next;
        rebuildWidgets();
    }

    private EditBox input(int y, String value, java.util.function.Consumer<String> save) {
        EditBox e = new EditBox(font, width / 2 + 4, y + 4, 100, 12, Component.literal("Betrag"));
        e.setBordered(false);
        e.setMaxLength(20);
        e.setValue(value);
        e.setResponder(save);
        return addRenderableWidget(e);
    }

    @Override
    protected void init() {
        box = null;
        if (page.equals("auction") && AuktionClient.item.isEmpty())
            box = input(top() + 134, minText, s -> minText = s);
        if (page.equals("gambling"))
            box = input(top() + 150, maxText, s -> {
                maxText = s;
                BigDecimal value = AuktionClient.parse(s);
                if (value != null) AuktionClient.maxBet = value;
            });
    }

    private void button(GuiGraphics g, String text, int x, int y, int w, Runnable action) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + 20;
        g.fill(x, y, x + w, y + 20, GREEN);
        g.fill(x + 1, y + 1, x + w - 1, y + 19, over ? HOVER : MID);
        g.drawCenteredString(font, text, x + w / 2, y + 6, WHITE);
        hits.add(new Hit(x, y, w, 20, action));
    }

    private void text(GuiGraphics g, String s, int y, int color) {
        g.drawCenteredString(font, s, width / 2, y, color);
    }

    private void frame(GuiGraphics g, String label, int y) {
        g.drawString(font, label, width / 2 - 104, y + 4, LIGHT);
        g.fill(width / 2, y, width / 2 + 108, y + 16, GREEN);
        g.fill(width / 2 + 1, y + 1, width / 2 + 107, y + 15, DARK);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        int x = left(), y = top(), bx = x + 20;
        g.fill(x - 2, y - 2, x + 242, y + 232, GREEN);
        g.fill(x, y, x + 240, y + 230, DARK);
        g.fill(x, y, x + 240, y + 18, MID);
        String title = switch (page) {
            case "auction" -> "AUKTION";
            case "gambling" -> "GAMBLING";
            case "open" -> "OFFENE ZAHLUNGEN";
            default -> "MENÜ";
        };
        text(g, title, y + 5, LIGHT);

        if (page.equals("menu")) {
            button(g, "Auktion", bx, y + 50, 200, () -> go("auction"));
            button(g, "Gambling", bx, y + 80, 200, () -> go("gambling"));
            button(g, "Offene Zahlungen (" + AuktionClient.open.size() + ")", bx, y + 110, 200, () -> go("open"));
        } else {
            button(g, "Zurück", bx, y + 204, 200, () -> go("menu"));
            if (page.equals("auction")) auction(g, y, bx);
            else if (page.equals("gambling")) gambling(g, y, bx);
            else open(g, y, bx);
        }
        super.render(g, mouseX, mouseY, delta);
    }

    private void auction(GuiGraphics g, int y, int bx) {
        if (AuktionClient.item.isEmpty()) {
            if (box == null) rebuildWidgets();
            text(g, "Wähle dein Item", y + 26, WHITE);
            var inv = minecraft.player.getInventory();
            for (int i = 0; i < 36; i++) {
                int slot = i;
                int sx = width / 2 - 90 + (i % 9) * 20;
                int sy = y + 40 + (i < 9 ? 66 : (i / 9 - 1) * 20);
                g.fill(sx + 1, sy + 1, sx + 19, sy + 19, i == selected ? GREEN : MID);
                ItemStack stack = inv.getItem(i);
                g.renderItem(stack, sx + 2, sy + 2);
                g.renderItemDecorations(font, stack, sx + 2, sy + 2);
                hits.add(new Hit(sx, sy, 20, 20, () -> selected = slot));
            }
            frame(g, "Mindestgebot", y + 134);
            button(g, "-10s", bx, y + 156, 40, () -> seconds = Math.max(30, seconds - 10));
            text(g, seconds + " Sekunden", y + 162, WHITE);
            button(g, "+10s", bx + 160, y + 156, 40, () -> seconds = Math.min(120, seconds + 10));
            BigDecimal min = AuktionClient.parse(minText);
            boolean ready = selected >= 0 && !inv.getItem(selected).isEmpty() && min != null;
            button(g, min == null ? "Betrag ungültig" : ready ? "Auktion starten" : "Item anklicken",
                    bx, y + 180, 200, () -> {
                        if (!ready) return;
                        AuktionClient.minBid = min;
                        AuktionClient.start(inv.getItem(selected), seconds);
                        rebuildWidgets();
                    });
            return;
        }
        if (box != null) rebuildWidgets();
        g.renderItem(AuktionClient.item, width / 2 - 8, y + 30);
        text(g, AuktionClient.item.getCount() + "x " + AuktionClient.item.getHoverName().getString(), y + 52, WHITE);
        text(g, "Mindestgebot: $" + AuktionClient.money(AuktionClient.minBid), y + 68, LIGHT);
        text(g, AuktionClient.ended ? "Auktion beendet"
                : "Noch " + AuktionClient.secondsLeft() + " Sekunden", y + 84, WHITE);
        String top = AuktionClient.leader();
        text(g, top == null ? "Kein gültiges Gebot" : (AuktionClient.ended ? "Gewinner: " : "Vorne: ") + top
                + " mit $" + AuktionClient.money(AuktionClient.bids.get(top)), y + 100, GREEN);
        if (AuktionClient.ended) button(g, "Neue Auktion", bx, y + 140, 200, AuktionClient::reset);
        else button(g, "Jetzt beenden", bx, y + 140, 200, AuktionClient::finish);
    }

    private void gambling(GuiGraphics g, int y, int bx) {
        var bet = AuktionClient.current;
        long age = System.currentTimeMillis() - AuktionClient.spinStart;
        boolean spinning = bet != null && age < AuktionClient.SPIN;
        double angle = spinning ? Math.pow(1 - age / (double) AuktionClient.SPIN, 2) * 40 : 0;
        boolean green = bet == null || (Math.cos(angle) >= 0 ? bet.win() : !bet.win());
        int cx = width / 2, cy = y + 66, r = 34;
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) (Math.sqrt(r * r - dy * dy) * Math.max(0.08, Math.abs(Math.cos(angle))));
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, green ? GREEN : RED);
        }
        text(g, "$", cy - 4, WHITE);
        if (bet == null) text(g, "Warte auf Einsätze...", y + 108, WHITE);
        else {
            text(g, bet.player() + " setzt $" + AuktionClient.money(bet.amount()), y + 108, WHITE);
            if (!spinning) text(g, bet.win()
                    ? "GEWONNEN! Auszahlen: $" + AuktionClient.money(bet.amount().multiply(BigDecimal.valueOf(2)))
                    : "Verloren", y + 122, bet.win() ? GREEN : RED);
        }
        text(g, "Wartend: " + AuktionClient.queue.size(), y + 136, LIGHT);
        frame(g, "Höchsteinsatz", y + 150);
        boolean busy = !AuktionClient.item.isEmpty() && !AuktionClient.ended;
        boolean valid = AuktionClient.parse(maxText) != null;
        button(g, busy ? "Erst Auktion beenden" : !valid ? "Höchsteinsatz ungültig"
                : AuktionClient.gambling ? "Gambling: AN" : "Gambling: AUS", bx, y + 174, 200, () -> {
            if (AuktionClient.gambling) AuktionClient.gambling = false;
            else if (!busy && valid) AuktionClient.gambling = true;
        });
    }

    private void open(GuiGraphics g, int y, int bx) {
        if (AuktionClient.open.isEmpty()) text(g, "Nichts offen", y + 60, WHITE);
        int row = y + 26;
        for (var e : AuktionClient.open.entrySet().stream().limit(7).toList()) {
            String command = "/pay " + e.getKey() + " " + e.getValue().stripTrailingZeros().toPlainString();
            button(g, "Kopieren: " + e.getKey() + " $" + AuktionClient.money(e.getValue()), bx, row, 200, () -> {
                minecraft.keyboardHandler.setClipboard(command);
                AuktionClient.open.remove(e.getKey());
            });
            row += 24;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (Hit h : hits) {
                if (event.x() >= h.x() && event.x() < h.x() + h.w() && event.y() >= h.y() && event.y() < h.y() + h.h()) {
                    h.action().run();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
