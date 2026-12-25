package io.github.jose76tron.obsessedknocker;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.chat.ChatService;
import io.github.jose76tron.obsessedknocker.game.KnockerManager;
import io.github.jose76tron.obsessedknocker.game.KnockerMoodManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.menu.MenuService;
import io.github.jose76tron.obsessedknocker.network.MenuSelectPayload;
import io.github.jose76tron.obsessedknocker.network.OpenMenuPayload;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModItems;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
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

		// The Whisper is a creative-only item: it is intentionally never handed out automatically.
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer player = handler.getPlayer();
			if (player != null) {
				MenuService.clearPlayer(player.getUUID());
				ChatService.clearPlayer(player.getUUID());
				KnockerMoodManager.clearPlayer(player.getUUID());
			}
		});

		// ---------------------------------------------------------------- jealousy hooks (petting pets / talking to villagers)
		UseEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
				KnockerMoodManager.onPlayerInteractEntity(serverPlayer, serverLevel, entity);
			}
			return InteractionResult.PASS;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer && level instanceof ServerLevel serverLevel) {
				KnockerMoodManager.onPlayerInteractEntity(serverPlayer, serverLevel, entity);
			}
			return InteractionResult.PASS;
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

		// Chat conversation with the Knocker: messages starting with '>' are private whispers.
		ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> {
			String msg = message.signedContent().trim();
			if (!msg.startsWith(ChatService.PREFIX)) {
				return true;
			}
			return !ChatService.handleChatMessage(sender, msg);
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
