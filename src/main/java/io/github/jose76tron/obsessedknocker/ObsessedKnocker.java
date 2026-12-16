package io.github.jose76tron.obsessedknocker;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.game.KnockerManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.menu.MenuService;
import io.github.jose76tron.obsessedknocker.network.MenuSelectPayload;
import io.github.jose76tron.obsessedknocker.network.OpenMenuPayload;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModItems;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ObsessedKnocker implements ModInitializer {
	public static final String MOD_ID = "obsessedknocker";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("The Obsessed Knocker is loading...");

		KnockerLang.loadConfig();

		ModSounds.init();
		ModEntities.init();
		ModItems.init();

		// ---------------------------------------------------------------- networking
		PayloadTypeRegistry.clientboundPlay().register(OpenMenuPayload.TYPE, OpenMenuPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(MenuSelectPayload.TYPE, MenuSelectPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(MenuSelectPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			if (player == null) {
				return;
			}
			context.server().execute(() -> MenuService.handleSelect(player, payload.selection()));
		});

		// ---------------------------------------------------------------- server tick
		ServerLifecycleEvents.SERVER_STARTING.register(server -> KnockerLang.loadConfig());
		ServerTickEvents.END_SERVER_TICK.register(KnockerManager::onServerTick);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			KnockerScheduler.clear();
			KnockerManager.resetTransient();
		});

		// ---------------------------------------------------------------- player join: The Whisper
		ServerPlayerEvents.JOIN.register(player -> {
			MinecraftServer server = player.level().getServer();
			if (server == null) {
				return;
			}
			int now = server.getTickCount();
			int[] delays = {1, 5, 20, 60, 100};
			for (int delay : delays) {
				KnockerScheduler.run(now, delay, () -> {
					if (server.getPlayerList().getPlayer(player.getUUID()) == player && player.isAlive()) {
						KnockerManager.giveWhisperIfMissing(player);
					}
				});
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player != null) {
				MenuService.clearPlayer(player.getUUID());
			}
		});

		// ---------------------------------------------------------------- .lang chat command (per-player language)
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
			String msg = message.signedContent().trim();
			if (msg.startsWith(".lang")) {
				String[] parts = msg.split("\\s+");
				String arg = parts.length > 1 ? parts[1] : "";
				sender.sendSystemMessage(Component.literal(KnockerLang.handleLangCommand(sender, arg)));
				return false;
			}
			return true;
		});

		// ---------------------------------------------------------------- .bond chat command
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
			String msg = message.signedContent().trim();
			if (!msg.startsWith(".bond")) {
				return true;
			}
			String[] parts = msg.split("\\s+");
			String arg = parts.length > 1 ? parts[1] : "";
			MinecraftServer server = sender.level().getServer();
			if (server != null) {
				String reply = BondManager.handleBondCommand(server, sender, arg);
				sender.sendSystemMessage(Component.literal(reply));
			}
			return false;
		});

}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
