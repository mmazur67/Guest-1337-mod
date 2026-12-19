package com.example.forsaken;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class NetworkHandler {
    private static final String VERSION = "1";
    private static SimpleChannel CHANNEL;
    private static int id = 0;

    public static void register() {
        CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(ForsakenMod.MODID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals
        );
        CHANNEL.messageBuilder(KeyMessage.class, id++)
            .encoder(KeyMessage::encode).decoder(KeyMessage::decode)
            .consumerMainThread(KeyMessage::handle).add();
    }

    public static void sendKey(String key) {
        CHANNEL.sendToServer(new KeyMessage(key));
    }

    public static class KeyMessage {
        private final String key;
        public KeyMessage(String key) { this.key = key; }
        public static void encode(KeyMessage msg, net.minecraft.network.FriendlyByteBuf buf) { buf.writeUtf(msg.key); }
        public static KeyMessage decode(net.minecraft.network.FriendlyByteBuf buf) { return new KeyMessage(buf.readUtf(8)); }
        public static void handle(KeyMessage msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null) return;
                if ("G".equals(msg.key)) {
                    ForsakenMod.toggleGuest(player);
                } else if ("LMB".equals(msg.key)) {
                    ForsakenMod.slash(player);
                } else if ("R".equals(msg.key) && ForsakenMod.GUEST.equals(ForsakenMod.ROLES.get(player.getUUID()))) {
                    ForsakenMod.parry(player);
                } else {
                    ForsakenMod.ability(player, msg.key);
                }
            });
            ctx.get().setPacketHandled(true);
        }
    }
}
