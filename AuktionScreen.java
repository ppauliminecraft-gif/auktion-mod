package de.auktion;

import java.math.BigDecimal;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class AuktionScreen extends Screen {
    private int selected = -1;
    private int seconds = 60;
    private int shownVersion;
    private Button startButton;

    public AuktionScreen() {
        super(Component.literal("Auktion"));
    }

    private int slotX(int slot) { return width / 2 - 90 + (slot % 9) * 20; }
    private int slotY(int slot) { return height / 2 - 55 + (slot < 9 ? 66 : (slot / 9 - 1) * 20); }

    private void button(String text, int y, Button.OnPress action) {
        addRenderableWidget(Button.builder(Component.literal(text), action)
                .bounds(width / 2 - 110, y, 220, 20).build());
    }

    @Override
    protected void init() {
        shownVersion = AuktionClient.version;
        if (!AuktionClient.item.isEmpty()) {
            if (!AuktionClient.ended) {
                button("Jetzt beenden", height / 2 + 40, b -> AuktionClient.finish());
                return;
            }
            int y = height / 2 - 30;
            for (var e : AuktionClient.refunds.entrySet().stream().limit(5).toList()) {
                String command = "/pay " + e.getKey() + " " + AuktionClient.money(e.getValue());
                button("Kopieren: " + command, y, b -> {
                    minecraft.keyboardHandler.setClipboard(command);
                    AuktionClient.refunds.remove(e.getKey());
                    AuktionClient.version++;
                });
                y += 22;
            }
            button("Neue Auktion", height / 2 + 84, b -> AuktionClient.reset());
            return;
        }

        for (int i = 0; i < 36; i++) {
            int slot = i;
            addRenderableWidget(Button.builder(Component.empty(), b -> {
                selected = slot;
                startButton.active = !minecraft.player.getInventory().getItem(slot).isEmpty();
            }).bounds(slotX(i), slotY(i), 20, 20).build());
        }
        addRenderableWidget(new AbstractSliderButton(width / 2 - 90, height / 2 + 38, 180, 20,
                Component.literal("Dauer: " + seconds + " Sekunden"), (seconds - 30) / 90.0) {
            @Override protected void updateMessage() {
                setMessage(Component.literal("Dauer: " + seconds + " Sekunden"));
            }
            @Override protected void applyValue() {
                seconds = 30 + (int) Math.round(value * 90);
            }
        });
        startButton = addRenderableWidget(Button.builder(Component.literal("Auktion starten"), b -> {
            ItemStack stack = minecraft.player.getInventory().getItem(selected);
            if (!stack.isEmpty()) AuktionClient.start(stack, seconds);
            onClose();
        }).bounds(width / 2 - 90, height / 2 + 62, 180, 20).build());
        startButton.active = selected >= 0 && !minecraft.player.getInventory().getItem(selected).isEmpty();
    }

    @Override
    public void tick() {
        if (shownVersion != AuktionClient.version) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        int middle = width / 2;

        if (AuktionClient.item.isEmpty()) {
            g.drawCenteredString(font, "Klicke auf das Item, das du versteigern willst",
                    middle, height / 2 - 72, 0xFFFFFFFF);
            for (int i = 0; i < 36; i++) {
                if (i == selected) g.fill(slotX(i) + 1, slotY(i) + 1, slotX(i) + 19, slotY(i) + 19, 0x8055FF55);
                ItemStack stack = minecraft.player.getInventory().getItem(i);
                if (stack.isEmpty()) continue;
                g.renderItem(stack, slotX(i) + 2, slotY(i) + 2);
                g.renderItemDecorations(font, stack, slotX(i) + 2, slotY(i) + 2);
            }
            return;
        }

        int y = height / 2 - 90;
        g.renderItem(AuktionClient.item, middle - 8, y);
        g.drawCenteredString(font, AuktionClient.item.getHoverName(), middle, y + 20, 0xFFFFFFFF);
        g.drawCenteredString(font, AuktionClient.ended ? "Auktion beendet"
                : "Noch " + AuktionClient.secondsLeft() + " Sekunden", middle, y + 34, 0xFFFFFF55);
        String top = AuktionClient.leader();
        BigDecimal best = top == null ? null : AuktionClient.bids.get(top);
        g.drawCenteredString(font, top == null ? "Keine Gebote"
                : (AuktionClient.ended ? "Gewinner: " : "Vorne: ") + top + " mit $" + AuktionClient.money(best),
                middle, y + 46, 0xFF55FFFF);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
