package io.github.jose76tron.obsessedknocker.network;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/** Server -> client: opens a form-like screen (title, body, buttons). */
public record OpenMenuPayload(String title, String body, List<String> buttons) implements CustomPacketPayload {
	public static final Type<OpenMenuPayload> TYPE = new Type<>(ObsessedKnocker.id("open_menu"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OpenMenuPayload> CODEC = CustomPacketPayload.codec(
			OpenMenuPayload::write, OpenMenuPayload::read);

	private void write(RegistryFriendlyByteBuf buf) {
		buf.writeUtf(title, 256);
		buf.writeUtf(body, 4096);
		buf.writeVarInt(buttons.size());
		for (String button : buttons) {
			buf.writeUtf(button, 512);
		}
	}

	private static OpenMenuPayload read(RegistryFriendlyByteBuf buf) {
		String title = buf.readUtf(256);
		String body = buf.readUtf(4096);
		int size = buf.readVarInt();
		List<String> buttons = new ArrayList<>(Math.min(size, 64));
		for (int i = 0; i < size; i++) {
			buttons.add(buf.readUtf(512));
		}
		return new OpenMenuPayload(title, body, buttons);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
