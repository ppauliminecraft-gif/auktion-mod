package de.auktion;

import com.mojang.blaze3d.platform.InputConstants;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;

public class AuktionClient implements ClientModInitializer {
    private static final Pattern PAY = Pattern.compile(
            "^You received \\$([0-9][0-9,]*(?:\\.[0-9]+)?)([KMBTkmbt]?) from (?:.*[^A-Za-z0-9_.*])?([.*]?[A-Za-z0-9_]{1,16})\\.$");
    public static final long SPIN = 2500, PAUSE = 2000;

    public record Bet(String player, BigDecimal amount, boolean win) {}

    // Auktion
    public static ItemStack item = ItemStack.EMPTY;
    public static boolean ended;
    public static BigDecimal minBid = BigDecimal.ZERO;
    public static final Map<String, BigDecimal> bids = new LinkedHashMap<>();
    private static long endMillis;
    // Gambling
    public static boolean gambling;
    public static BigDecimal maxBet = BigDecimal.ZERO;
    public static final ArrayDeque<Bet> queue = new ArrayDeque<>();
    public static Bet current;
    public static long spinStart;
    private static boolean settled;
    private static final SecureRandom RANDOM = new SecureRandom();
    // Alles, was noch bezahlt werden muss
    public static final Map<String, BigDecimal> open = new LinkedHashMap<>();

    /** "500", "10k", "1,5M", "2B" -> Zahl; leer = 0; ungültig = null */
    public static BigDecimal parse(String text) {
        String t = text.trim().replace(',', '.').toUpperCase();
        if (t.isEmpty()) return BigDecimal.ZERO;
        if (!t.matches("[0-9]{1,15}(\\.[0-9]{1,3})?[KMBT]?")) return null;
        int power = "KMBT".indexOf(t.charAt(t.length() - 1)) + 1;
        if (power > 0) t = t.substring(0, t.length() - 1);
        return new BigDecimal(t).movePointRight(3 * power);
    }

    public static String money(BigDecimal value) {
        String[] units = {"", "K", "M", "B", "T"};
        int i = 0;
        while (i < 4 && value.compareTo(BigDecimal.valueOf(1000)) >= 0) {
            value = value.movePointLeft(3);
            i++;
        }
        return value.stripTrailingZeros().toPlainString() + units[i];
    }

    public static int secondsLeft() {
        return (int) Math.max(0, (endMillis - System.currentTimeMillis() + 999) / 1000);
    }

    public static String leader() {
        String best = null;
        for (var e : bids.entrySet()) {
            if (e.getValue().compareTo(minBid) < 0) continue;
            if (best == null || e.getValue().compareTo(bids.get(best)) > 0) best = e.getKey();
        }
        return best;
    }

    public static void start(ItemStack stack, int seconds) {
        reset();
        gambling = false;
        item = stack.copy();
        endMillis = System.currentTimeMillis() + seconds * 1000L;
    }

    public static boolean autoPay = true;
    private static int payDelay;

    // Zahlungen nur auf Articsmp erkennen und senden
    private static boolean onServer() {
        var server = Minecraft.getInstance().getCurrentServer();
        return server != null && server.ip.toLowerCase().contains("articsmp");
    }

    private static void tickPay(Minecraft client) {
        if (payDelay > 0) payDelay--;
        if (!autoPay || payDelay > 0 || open.isEmpty() || !onServer()) return;
        var next = open.entrySet().iterator().next();
        String name = next.getKey();
        String amount = next.getValue().stripTrailingZeros().toPlainString();
        open.remove(name);
        client.player.connection.sendCommand("pay " + name + " " + amount);
        payDelay = 30; // 1,5 Sekunden Abstand
    }

    public static void reset() {
        finish();
        item = ItemStack.EMPTY;
        ended = false;
        bids.clear();
    }

    public static void finish() {
        if (item.isEmpty() || ended) return;
        ended = true;
        String winner = leader();
        bids.forEach((player, amount) -> {
            if (!player.equals(winner)) owe(player, amount);
        });
    }

    static void owe(String player, BigDecimal amount) {
        open.merge(player, amount, BigDecimal::add);
    }

    private static void onMessage(Component message, boolean overlay) {
        if (overlay || !onServer()) return;
        Matcher m = PAY.matcher(message.getString().trim());
        if (!m.matches()) return;
        BigDecimal amount = new BigDecimal(m.group(1).replace(",", ""));
        if (!m.group(2).isEmpty())
            amount = amount.movePointRight(3 * ("KMBT".indexOf(m.group(2).toUpperCase()) + 1));
        String player = m.group(3);

        if (Giveaway.accepting()) {
            Giveaway.pay(player, amount);
            return;
        }
        if (gambling) {
            if (maxBet.signum() > 0 && amount.compareTo(maxBet) > 0) owe(player, amount); // zu hoch: zurück
            else queue.add(new Bet(player, amount, RANDOM.nextBoolean()));
            return;
        }
        if (item.isEmpty()) {
            if (Giveaway.spun()) owe(player, amount); // zu spät fürs Giveaway: zurück
            return;
        }
        if (ended || secondsLeft() == 0) {
            finish();
            owe(player, amount);
            return;
        }
        BigDecimal old = bids.remove(player);
        bids.put(player, old == null ? amount : old.add(amount));
    }

    private static void tickCoin() {
        long age = System.currentTimeMillis() - spinStart;
        if (current != null && !settled && age >= SPIN) {
            if (current.win()) owe(current.player(), current.amount().multiply(BigDecimal.valueOf(2)));
            settled = true;
        }
        if ((current == null || age >= SPIN + PAUSE) && !queue.isEmpty()) {
            current = queue.poll();
            spinStart = System.currentTimeMillis();
            settled = false;
        }
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("auktion", "main"));
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.auktion.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_BRACKET, category));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("auktion", "coin"),
                (graphics, delta) -> {
                    Draw.hud(graphics);
                    Giveaway.hud(graphics);
                });
        ClientReceiveMessageEvents.GAME.register(AuktionClient::onMessage);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> gambling = false);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null) return;
            while (key.consumeClick()) client.setScreen(new AuktionScreen());
            tickCoin();
            tickPay(client);
            Giveaway.tick();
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
