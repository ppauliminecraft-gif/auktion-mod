package de.auktion;

import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class AuktionMod implements ModInitializer {
    private UUID seller, bidder;
    private String sellerName = "", bidderName = "";
    private ItemStack item = ItemStack.EMPTY; // leer = keine Auktion
    private int bid, ticksLeft;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playC2S().register(Net.Start.TYPE, Net.Start.CODEC);
        PayloadTypeRegistry.playC2S().register(Net.Bid.TYPE, Net.Bid.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.State.TYPE, Net.State.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(Net.Start.TYPE,
                (p, ctx) -> start(ctx.server(), ctx.player(), p.slot(), p.seconds()));
        ServerPlayNetworking.registerGlobalReceiver(Net.Bid.TYPE,
                (p, ctx) -> bid(ctx.server(), ctx.player(), p.amount()));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (!item.isEmpty() && --ticksLeft <= 0) finish(server);
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (ServerPlayNetworking.canSend(handler.player, Net.State.TYPE))
                ServerPlayNetworking.send(handler.player, state());
        });
        // Verkäufer oder Höchstbietender geht: Abbruch, damit nichts verloren geht
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            UUID id = handler.player.getUUID();
            if (!item.isEmpty() && (id.equals(seller) || id.equals(bidder))) cancel(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            if (!item.isEmpty()) cancel(server);
        });
    }

    private void start(MinecraftServer server, ServerPlayer player, int slot, int seconds) {
        if (!item.isEmpty()) { msg(player, "Es läuft schon eine Auktion."); return; }
        if (!player.isAlive() || slot < 0 || slot >= 36 || seconds < 30 || seconds > 120) return;
        Inventory inv = player.getInventory();
        if (inv.getItem(slot).isEmpty()) return;

        item = inv.removeItem(slot, inv.getItem(slot).getCount());
        seller = player.getUUID();
        sellerName = player.getName().getString();
        bidder = null;
        bidderName = "";
        bid = 0;
        ticksLeft = seconds * 20;
        broadcast(server, sellerName + " versteigert " + describe() + " (" + seconds + "s). Drücke Ü zum Bieten!");
        sync(server);
    }

    private void bid(MinecraftServer server, ServerPlayer player, int amount) {
        if (item.isEmpty() || !player.isAlive()) return;
        if (player.getUUID().equals(seller)) { msg(player, "Du kannst nicht auf deine eigene Auktion bieten."); return; }
        if (amount <= bid || amount > 2304) { msg(player, "Dein Gebot ist zu niedrig oder ungültig."); return; }

        boolean raising = player.getUUID().equals(bidder);
        int needed = raising ? amount - bid : amount;
        Inventory inv = player.getInventory();
        int have = 0;
        for (int i = 0; i < 36; i++) if (inv.getItem(i).is(Items.DIAMOND)) have += inv.getItem(i).getCount();
        if (have < needed) { msg(player, "Du hast nicht genug Diamanten."); return; }

        int rest = needed;
        for (int i = 0; i < 36 && rest > 0; i++) {
            if (inv.getItem(i).is(Items.DIAMOND))
                rest -= inv.removeItem(i, Math.min(rest, inv.getItem(i).getCount())).getCount();
        }
        if (!raising && bidder != null) giveDiamonds(server.getPlayerList().getPlayer(bidder), bid);

        bidder = player.getUUID();
        bidderName = player.getName().getString();
        bid = amount;
        ticksLeft = Math.max(ticksLeft, 10 * 20); // Schutz gegen Last-Second-Gebote
        broadcast(server, bidderName + " bietet " + bid + " Diamanten!");
        sync(server);
    }

    private void finish(MinecraftServer server) {
        ServerPlayer s = server.getPlayerList().getPlayer(seller);
        if (bidder == null) {
            give(s, item.copy());
            broadcast(server, "Auktion beendet: keine Gebote, Item geht zurück.");
        } else {
            give(server.getPlayerList().getPlayer(bidder), item.copy());
            giveDiamonds(s, bid);
            broadcast(server, bidderName + " gewinnt " + describe() + " für " + bid + " Diamanten!");
        }
        reset(server);
    }

    private void cancel(MinecraftServer server) {
        give(server.getPlayerList().getPlayer(seller), item.copy());
        if (bidder != null) giveDiamonds(server.getPlayerList().getPlayer(bidder), bid);
        broadcast(server, "Auktion abgebrochen. Item und Diamanten gehen zurück.");
        reset(server);
    }

    private void reset(MinecraftServer server) {
        item = ItemStack.EMPTY;
        seller = bidder = null;
        sellerName = bidderName = "";
        bid = ticksLeft = 0;
        sync(server);
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (player == null) return;
        if (player.isAlive()) player.getInventory().placeItemBackInInventory(stack);
        else player.drop(stack, false);
    }

    private static void giveDiamonds(ServerPlayer player, int amount) {
        for (; amount > 0; amount -= 64) give(player, new ItemStack(Items.DIAMOND, Math.min(64, amount)));
    }

    private String describe() {
        return item.getCount() + "x " + item.getHoverName().getString();
    }

    private Net.State state() {
        return new Net.State(!item.isEmpty(), sellerName, item.copy(), bid, bidderName, (ticksLeft + 19) / 20);
    }

    private void sync(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            if (ServerPlayNetworking.canSend(p, Net.State.TYPE)) ServerPlayNetworking.send(p, state());
    }

    private static void msg(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal("[Auktion] " + text));
    }

    private static void broadcast(MinecraftServer server, String text) {
        server.getPlayerList().broadcastSystemMessage(Component.literal("[Auktion] " + text), false);
    }
}
