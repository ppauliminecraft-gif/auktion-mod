package de.auktion;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import static de.auktion.Draw.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class AuktionScreen extends Screen {
    private record Hit(int x, int y, int w, int h, Runnable action) {}
    private final List<Hit> hits = new ArrayList<>();
    private static String minText = "", maxText = "", priceText = "1";
    private int time = 1;
    private String page = "menu";
    private int selected = -1, seconds = 60, mx, my;

    public AuktionScreen() {
        super(Component.literal("Auktion"));
    }

    private int left() { return width / 2 - 120; }
    private int top() { return height / 2 - 115; }

    private void go(String next) {
        page = next;
    }

    private void button(GuiGraphicsExtractor g, String text, int x, int y, int w, Runnable action) {
        boolean over = mx >= x && mx < x + w && my >= y && my < y + 20;
        round(g, x, y, w, 20, 7, GREEN);
        round(g, x + 1, y + 1, w - 2, 18, 6, over ? HOVER : MID);
        center(g, text, x + w / 2, y + 6, WHITE);
        hits.add(new Hit(x, y, w, 20, action));
    }

    private void line(GuiGraphicsExtractor g, String s, int y, int color) {
        center(g, s, width / 2, y, color);
    }

    private void frame(GuiGraphicsExtractor g, String label, String value, int y) {
        text(g, label, width / 2 - 104, y + 4, LIGHT);
        round(g, width / 2, y, 108, 16, 6, GREEN);
        round(g, width / 2 + 1, y + 1, 106, 14, 5, DARK);
        text(g, value + (System.currentTimeMillis() / 500 % 2 == 0 ? "|" : ""), width / 2 + 6, y + 4, WHITE);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        int x = left(), y = top(), bx = x + 20;
        round(g, x - 2, y - 2, 244, 234, 14, GREEN);
        round(g, x, y, 240, 230, 12, DARK);
        String title = switch (page) {
            case "auction" -> "AUKTION";
            case "gambling" -> "GAMBLING";
            case "giveaway" -> "GIVEAWAY";
            case "open" -> "OFFENE ZAHLUNGEN";
            default -> "MENÜ";
        };
        line(g, title, y + 7, LIGHT);

        if (page.equals("menu")) {
            button(g, "Auktion", bx, y + 50, 200, () -> go("auction"));
            button(g, "Gambling", bx, y + 80, 200, () -> go("gambling"));
            button(g, "Offene Zahlungen (" + AuktionClient.open.size() + ")", bx, y + 110, 200, () -> go("open"));
            button(g, "Auto-Auszahlung: " + (AuktionClient.autoPay ? "AN" : "AUS"), bx, y + 140, 200,
                    () -> AuktionClient.autoPay = !AuktionClient.autoPay);
            button(g, "Giveaway", bx, y + 170, 200, () -> go("giveaway"));
        } else {
            button(g, "Zurück", bx, y + 204, 200, () -> go("menu"));
            if (page.equals("auction")) auction(g, y, bx);
            else if (page.equals("gambling")) gambling(g, y, bx);
            else if (page.equals("giveaway")) giveaway(g, y, bx);
            else open(g, y, bx);
        }
    }

    private void auction(GuiGraphicsExtractor g, int y, int bx) {
        if (AuktionClient.item.isEmpty()) {
            line(g, "Wähle dein Item", y + 26, WHITE);
            var inv = minecraft.player.getInventory();
            for (int i = 0; i < 36; i++) {
                int slot = i;
                int sx = width / 2 - 90 + (i % 9) * 20;
                int sy = y + 40 + (i < 9 ? 66 : (i / 9 - 1) * 20);
                round(g, sx + 1, sy + 1, 18, 18, 4, i == selected ? GREEN : MID);
                ItemStack stack = inv.getItem(i);
                g.item(stack, sx + 2, sy + 2);
                g.itemDecorations(font, stack, sx + 2, sy + 2);
                hits.add(new Hit(sx, sy, 20, 20, () -> selected = slot));
            }
            frame(g, "Mindestgebot", minText, y + 134);
            button(g, "-10s", bx, y + 156, 40, () -> seconds = Math.max(30, seconds - 10));
            line(g, seconds + " Sekunden", y + 162, WHITE);
            button(g, "+10s", bx + 160, y + 156, 40, () -> seconds = Math.min(120, seconds + 10));
            BigDecimal min = AuktionClient.parse(minText);
            boolean ready = !Giveaway.running() && selected >= 0 && !inv.getItem(selected).isEmpty() && min != null;
            button(g, min == null ? "Betrag ungültig" : Giveaway.running() ? "Erst Giveaway beenden" : ready ? "Auktion starten" : "Item anklicken",
                    bx, y + 180, 200, () -> {
                        if (!ready) return;
                        AuktionClient.minBid = min;
                        AuktionClient.start(inv.getItem(selected), seconds);
                    });
            return;
        }
        g.item(AuktionClient.item, width / 2 - 8, y + 30);
        line(g, AuktionClient.item.getCount() + "x " + AuktionClient.item.getHoverName().getString(), y + 52, WHITE);
        line(g, "Mindestgebot: $" + AuktionClient.money(AuktionClient.minBid), y + 68, LIGHT);
        line(g, AuktionClient.ended ? "Auktion beendet"
                : "Noch " + AuktionClient.secondsLeft() + " Sekunden", y + 84, WHITE);
        String top = AuktionClient.leader();
        line(g, top == null ? "Kein gültiges Gebot" : (AuktionClient.ended ? "Gewinner: " : "Vorne: ") + top
                + " mit $" + AuktionClient.money(AuktionClient.bids.get(top)), y + 100, GREEN);
        if (AuktionClient.ended) button(g, "Neue Auktion", bx, y + 140, 200, AuktionClient::reset);
        else button(g, "Jetzt beenden", bx, y + 140, 200, AuktionClient::finish);
    }

    private void giveaway(GuiGraphicsExtractor g, int y, int bx) {
        if (Giveaway.item.isEmpty()) {
            var inv = minecraft.player.getInventory();
            for (int i = 0; i < 36; i++) {
                int slot = i;
                int sx = width / 2 - 90 + (i % 9) * 20;
                int sy = y + 26 + (i < 9 ? 66 : (i / 9 - 1) * 20);
                round(g, sx + 1, sy + 1, 18, 18, 4, i == selected ? GREEN : MID);
                g.item(inv.getItem(i), sx + 2, sy + 2);
                g.itemDecorations(font, inv.getItem(i), sx + 2, sy + 2);
                hits.add(new Hit(sx, sy, 20, 20, () -> selected = slot));
            }
            frame(g, "Preis pro Spieler", priceText, y + 122);
            button(g, "-", bx, y + 146, 40, () -> time = Math.max(0, time - 1));
            line(g, Giveaway.format(Giveaway.TIMES[time]), y + 152, WHITE);
            button(g, "+", bx + 160, y + 146, 40, () -> time = Math.min(Giveaway.TIMES.length - 1, time + 1));
            BigDecimal cost = AuktionClient.parse(priceText);
            boolean busy = !AuktionClient.item.isEmpty() && !AuktionClient.ended;
            boolean ready = !busy && selected >= 0 && !inv.getItem(selected).isEmpty()
                    && cost != null && cost.signum() > 0;
            button(g, busy ? "Erst Auktion beenden" : ready ? "Giveaway starten" : "Item und Preis wählen",
                    bx, y + 174, 200, () -> {
                        if (ready) Giveaway.start(inv.getItem(selected), cost, Giveaway.TIMES[time]);
                    });
            return;
        }
        g.item(Giveaway.item, width / 2 - 8, y + 22);
        line(g, Giveaway.item.getCount() + "x " + Giveaway.item.getHoverName().getString(), y + 42, WHITE);
        if (Giveaway.accepting()) {
            line(g, "Teilnahme: $" + AuktionClient.money(Giveaway.price), y + 70, LIGHT);
            line(g, "Spieler dabei: " + Giveaway.players.size(), y + 86, WHITE);
            line(g, "Noch " + Giveaway.timeLeft(), y + 102, GREEN);
            button(g, "Jetzt drehen", bx, y + 146, 200, Giveaway::draw);
            button(g, "Abbrechen (Geld zurück)", bx, y + 174, 200, Giveaway::cancel);
            return;
        }
        Giveaway.wheel(g, width / 2, y + 118, 56);
        if (Giveaway.done()) {
            line(g, Giveaway.winnerName() + " hat gewonnen!", y + 177, GREEN);
            button(g, "OK", bx + 70, y + 184, 60, Giveaway::clear);
        }
    }

    private void gambling(GuiGraphicsExtractor g, int y, int bx) {
        coin(g, width / 2, y + 70, 36);
        line(g, "Grün: doppelt zurück   Rot: verloren", y + 116, WHITE);
        line(g, "Wartend: " + AuktionClient.queue.size(), y + 136, LIGHT);
        frame(g, "Höchsteinsatz", maxText, y + 150);
        boolean busy = Giveaway.running() || !AuktionClient.item.isEmpty() && !AuktionClient.ended;
        BigDecimal max = AuktionClient.parse(maxText);
        boolean valid = max != null && max.signum() > 0;
        button(g, busy ? "Läuft schon etwas anderes" : !valid ? "Höchsteinsatz eingeben"
                : AuktionClient.gambling ? "Gambling: AN" : "Gambling: AUS", bx, y + 174, 200, () -> {
            if (AuktionClient.gambling) AuktionClient.gambling = false;
            else if (!busy && valid) {
                AuktionClient.maxBet = max;
                AuktionClient.gambling = true;
                onClose(); // Münze läuft oben links weiter
            }
        });
    }

    private void open(GuiGraphicsExtractor g, int y, int bx) {
        if (AuktionClient.open.isEmpty()) line(g, "Nichts offen", y + 60, WHITE);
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

    private void type(java.util.function.UnaryOperator<String> change) {
        if (page.equals("auction")) minText = change.apply(minText);
        if (page.equals("giveaway")) priceText = change.apply(priceText);
        if (page.equals("gambling")) {
            maxText = change.apply(maxText);
            BigDecimal value = AuktionClient.parse(maxText);
            if (value != null && value.signum() > 0) AuktionClient.maxBet = value;
        }
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        int c = event.codepoint();
        if ("0123456789.,kKmMbBtT".indexOf(c) < 0) return false;
        type(t -> t.length() < 16 ? t + (char) c : t);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 259) { // Rücktaste
            type(t -> t.isEmpty() ? t : t.substring(0, t.length() - 1));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
