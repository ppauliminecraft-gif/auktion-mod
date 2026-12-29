package de.auktion;

import com.mojang.blaze3d.platform.InputConstants;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class AuktionClient implements ClientModInitializer {
    // Nur Meldungen, die GENAU so beginnen und enden: Chat und /msg haben etwas davor
    private static final Pattern PAY = Pattern.compile(
            "^You received \\$([0-9][0-9,]*(?:\\.[0-9]+)?)([KMBTkmbt]?) from (?:.*[^A-Za-z0-9_.*])?([.*]?[A-Za-z0-9_]{1,16})\\.$");

    public static ItemStack item = ItemStack.EMPTY; // leer = keine Auktion
    public static boolean ended;
    public static int version;
    public static final Map<String, BigDecimal> bids = new LinkedHashMap<>();
    public static final Map<String, BigDecimal> late = new LinkedHashMap<>();
    public static final Map<String, BigDecimal> refunds = new LinkedHashMap<>();
    private static long endMillis;

    public static int secondsLeft() {
        return (int) Math.max(0, (endMillis - System.currentTimeMillis() + 999) / 1000);
    }

    public static String leader() {
        String best = null;
        for (Map.Entry<String, BigDecimal> e : bids.entrySet())
            if (best == null || e.getValue().compareTo(bids.get(best)) > 0) best = e.getKey();
        return best;
    }

    public static String money(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    public static void start(ItemStack stack, int seconds) {
        reset();
        item = stack.copy();
        endMillis = System.currentTimeMillis() + seconds * 1000L;
        Minecraft mc = Minecraft.getInstance();
        mc.player.connection.sendChat("Auktion: " + name() + " für " + seconds
                + "s! Bieten mit /pay " + mc.player.getName().getString() + " <Betrag>");
    }

    public static void reset() {
        item = ItemStack.EMPTY;
        ended = false;
        bids.clear();
        late.clear();
        refunds.clear();
        version++;
    }

    private static String name() {
        return item.getCount() + "x " + item.getHoverName().getString();
    }

    public static void finish() {
        if (item.isEmpty() || ended) return;
        ended = true;
        version++;
        Minecraft mc = Minecraft.getInstance();
        String winner = leader();
        if (winner == null) {
            mc.player.connection.sendChat("Auktion vorbei: keine Gebote für " + name() + ".");
            return;
        }
        mc.player.connection.sendChat("Auktion vorbei! " + winner + " gewinnt " + name()
                + " für $" + money(bids.get(winner)));
        bids.forEach((player, amount) -> {
            if (!player.equals(winner)) addRefund(player, amount);
        });
    }

    private static void addRefund(String player, BigDecimal amount) {
        refunds.merge(player, amount, BigDecimal::add);
        note("Zurückzahlen: /pay " + player + " " + money(refunds.get(player)));
        version++;
    }

    private static void note(String text) {
        Minecraft.getInstance().player.displayClientMessage(Component.literal("[Auktion] " + text), false);
    }

    private static void onMessage(Component message, boolean overlay) {
        if (overlay || item.isEmpty()) return;
        Matcher m = PAY.matcher(message.getString().trim());
        if (!m.matches()) return;

        BigDecimal amount = new BigDecimal(m.group(1).replace(",", ""));
        int power = "KMBT".indexOf(m.group(2).toUpperCase()) + 1;
        if (!m.group(2).isEmpty()) amount = amount.movePointRight(3 * power);
        String player = m.group(3);

        if (ended || secondsLeft() == 0) {
            finish();
            late.merge(player, amount, BigDecimal::add);
            addRefund(player, amount);
            return;
        }
        BigDecimal old = bids.remove(player); // neu einsortieren: bei Gleichstand gewinnt der Frühere
        bids.put(player, old == null ? amount : old.add(amount));
        version++;
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("auktion", "main"));
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.auktion.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, category));

        ClientReceiveMessageEvents.GAME.register(AuktionClient::onMessage);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            while (key.consumeClick()) client.setScreen(new AuktionScreen());
            if (item.isEmpty() || ended) return;
            if (secondsLeft() == 0) {
                finish();
                return;
            }
            String top = leader();
            client.player.displayClientMessage(Component.literal("Auktion: " + secondsLeft() + "s | "
                    + (top == null ? "noch kein Gebot" : top + " $" + money(bids.get(top)))), true);
        });
    }
}
