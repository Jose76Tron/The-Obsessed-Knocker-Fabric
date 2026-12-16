package io.github.jose76tron.obsessedknocker.network;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Client -> server: index of the button pressed in the currently open Knocker form. */
public record MenuSelectPayload(int selection) implements CustomPacketPayload {
	public static final Type<MenuSelectPayload> TYPE = new Type<>(ObsessedKnocker.id("menu_select"));

	public static final StreamCodec<RegistryFriendlyByteBuf, MenuSelectPayload> CODEC = CustomPacketPayload.codec(
			MenuSelectPayload::write, MenuSelectPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeVarInt(selection);
	}

	private static MenuSelectPayload read(RegistryFriendlyByteBuf buf) {
		return new MenuSelectPayload(buf.readVarInt());
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
