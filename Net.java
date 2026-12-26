package com.example.wandcraft;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public class Net {
    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(Wandcraft.ID, "main"), () -> "1", "1"::equals, "1"::equals);

    static void register() {
        CHANNEL.registerMessage(0, Integer.class, (i, buf) -> buf.writeVarInt(i), FriendlyByteBuf::readVarInt, (i, ctx) -> {
            ctx.get().enqueueWork(() -> {
                var player = ctx.get().getSender();
                if (player == null || i < 0 || i >= Spell.values().length) return;
                for (InteractionHand hand : InteractionHand.values()) {
                    ItemStack stack = player.getItemInHand(hand);
                    if (stack.getItem() instanceof WandItem) {
                        stack.getOrCreateTag().putInt("spell", i);
                        return;
                    }
                }
            });
            ctx.get().setPacketHandled(true);
        });
    }
}
