package de.auktion;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class AuktionClient implements ClientModInitializer {
    public static Net.State state;
    private static long endMillis;

    public static int secondsLeft() {
        return (int) Math.max(0, (endMillis - System.currentTimeMillis() + 999) / 1000);
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("auktion", "main"));
        // LEFT_BRACKET ist auf der deutschen Tastatur die Taste Ü
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.auktion.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, category));

        ClientPlayNetworking.registerGlobalReceiver(Net.State.TYPE, (payload, ctx) -> {
            state = payload;
            endMillis = System.currentTimeMillis() + payload.seconds() * 1000L;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> state = null);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player == null) continue;
                if (ClientPlayNetworking.canSend(Net.Start.TYPE)) client.setScreen(new AuktionScreen());
                else client.player.displayClientMessage(
                        Component.literal("Der Server hat die Auktions-Mod nicht."), false);
            }
        });
    }
}
