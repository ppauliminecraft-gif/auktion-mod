package de.auktion;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

public class AuktionScreen extends Screen {
    private int selected = -1;
    private int seconds = 60;
    private boolean bidMode;
    private Button startButton;

    public AuktionScreen() {
        super(Component.literal("Auktion"));
    }

    private static boolean running() {
        return AuktionClient.state != null && AuktionClient.state.active();
    }

    // Position eines Inventar-Slots: oben das Inventar, unten die Hotbar
    private int slotX(int slot) { return width / 2 - 90 + (slot % 9) * 20; }
    private int slotY(int slot) { return height / 2 - 55 + (slot < 9 ? 66 : (slot / 9 - 1) * 20); }

    @Override
    protected void init() {
        bidMode = running();
        if (bidMode) {
            int[] steps = {1, 5, 10};
            for (int i = 0; i < steps.length; i++) {
                int step = steps[i];
                addRenderableWidget(Button.builder(Component.literal("+" + step + " Diamanten"),
                        b -> {
                            if (running()) ClientPlayNetworking.send(new Net.Bid(AuktionClient.state.bid() + step));
                        }).bounds(width / 2 - 154 + i * 104, height / 2 + 30, 100, 20).build());
            }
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
            ClientPlayNetworking.send(new Net.Start(selected, seconds));
            onClose();
        }).bounds(width / 2 - 90, height / 2 + 62, 180, 20).build());
        startButton.active = selected >= 0 && !minecraft.player.getInventory().getItem(selected).isEmpty();
    }

    @Override
    public void tick() {
        if (bidMode != running()) rebuildWidgets();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);

        if (bidMode && running()) {
            Net.State s = AuktionClient.state;
            int y = height / 2 - 60;
            g.drawCenteredString(font, s.seller() + " versteigert:", width / 2, y, 0xFFFFFFFF);
            drawItem(g, s.item(), width / 2 - 8, y + 14, mouseX, mouseY);
            g.drawCenteredString(font, s.item().getHoverName(), width / 2, y + 34, 0xFFFFFFFF);
            String top = s.bid() == 0 ? "Noch kein Gebot" : "Höchstgebot: " + s.bid() + " von " + s.bidder();
            g.drawCenteredString(font, top, width / 2, y + 50, 0xFF55FFFF);
            g.drawCenteredString(font, "Noch " + AuktionClient.secondsLeft() + " Sekunden",
                    width / 2, y + 64, 0xFFFFFF55);
            return;
        }

        g.drawCenteredString(font, "Klicke auf das Item, das du versteigern willst",
                width / 2, height / 2 - 72, 0xFFFFFFFF);
        for (int i = 0; i < 36; i++) {
            if (i == selected) g.fill(slotX(i) + 1, slotY(i) + 1, slotX(i) + 19, slotY(i) + 19, 0x8055FF55);
            drawItem(g, minecraft.player.getInventory().getItem(i), slotX(i) + 2, slotY(i) + 2, mouseX, mouseY);
        }
    }

    private void drawItem(GuiGraphics g, ItemStack stack, int x, int y, int mouseX, int mouseY) {
        if (stack.isEmpty()) return;
        g.renderItem(stack, x, y);
        g.renderItemDecorations(font, stack, x, y);
        if (mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16)
            g.setTooltipForNextFrame(font, stack, mouseX, mouseY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
