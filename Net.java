package de.auktion;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class Net {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("auktion", name));
    }

    public record Start(int slot, int seconds) implements CustomPacketPayload {
        public static final Type<Start> TYPE = Net.type("start");
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Start::slot,
                ByteBufCodecs.VAR_INT, Start::seconds,
                Start::new);
        @Override public Type<Start> type() { return TYPE; }
    }

    public record Bid(int amount) implements CustomPacketPayload {
        public static final Type<Bid> TYPE = Net.type("bid");
        public static final StreamCodec<RegistryFriendlyByteBuf, Bid> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Bid::amount,
                Bid::new);
        @Override public Type<Bid> type() { return TYPE; }
    }

    public record State(boolean active, String seller, ItemStack item, int bid, String bidder, int seconds)
            implements CustomPacketPayload {
        public static final Type<State> TYPE = Net.type("state");
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, State::active,
                ByteBufCodecs.STRING_UTF8, State::seller,
                ItemStack.OPTIONAL_STREAM_CODEC, State::item,
                ByteBufCodecs.VAR_INT, State::bid,
                ByteBufCodecs.STRING_UTF8, State::bidder,
                ByteBufCodecs.VAR_INT, State::seconds,
                State::new);
        @Override public Type<State> type() { return TYPE; }
    }
}
