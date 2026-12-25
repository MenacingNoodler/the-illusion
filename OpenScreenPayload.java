package com.illusionary;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server tells the client which menu to open, with a short status line. */
public record OpenScreenPayload(String page, String status) implements CustomPacketPayload {
    public static final Type<OpenScreenPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("illusionary", "open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OpenScreenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, OpenScreenPayload::page,
            ByteBufCodecs.STRING_UTF8, OpenScreenPayload::status,
            OpenScreenPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
