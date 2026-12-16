package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.entity.KnockerMode;
import io.github.jose76tron.obsessedknocker.menu.Dialogue;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server side orchestration: tick scheduler, whisper upkeep, natural spawns and shared helpers.
 */
public final class KnockerManager {
	private static final Map<UUID, Long> LAST_WHISPER_GIVE = new HashMap<>();

	private KnockerManager() {
	}

	public static void onServerTick(MinecraftServer server) {
		int tick = server.getTickCount();
		KnockerScheduler.tick(tick);

		if (tick % 200 == 0) {
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				giveWhisperIfMissing(player);
			}
		}
		if (tick % 5 == 0) {
			StalkManager.tick(server);
		}
		if (tick % 20 == 0) {
			AmbientManager.tick(server);
		}
		if (tick % 100 == 0) {
			tryNaturalSpawn(server);
		}
	}

	// ------------------------------------------------------------------ whisper item

	public static boolean hasWhisper(ServerPlayer player) {
		for (ItemStack stack : player.getInventory().getNonEquipmentItems()) {
			if (stack.getItem() == io.github.jose76tron.obsessedknocker.registry.ModItems.WHISPER) {
				return true;
			}
		}
		return false;
	}

	public static void giveWhisperIfMissing(ServerPlayer player) {
		if (player.isSpectator() || hasWhisper(player)) {
			return;
		}
		giveItem(player, new ItemStack(io.github.jose76tron.obsessedknocker.registry.ModItems.WHISPER));
	}

	public static void giveItem(ServerPlayer player, ItemStack stack) {
		if (stack.isEmpty()) {
			return;
		}
		if (player.getInventory().add(stack)) {
			return;
		}
		ItemEntity item = new ItemEntity(player.level(), player.getX(), player.getY() + 0.5, player.getZ(), stack);
		item.setDefaultPickUpDelay();
		player.level().addFreshEntity(item);
	}

	// ------------------------------------------------------------------ knockers lookup

	public static KnockerEntity findAnyKnocker(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			List<KnockerEntity> found = new java.util.ArrayList<>(level.getEntities(ModEntities.KNOCKER, k -> k.isAlive() && !k.isRemoved()));
			if (!found.isEmpty()) {
				return found.get(0);
			}
		}
		return null;
	}

	/** True if another natural (non-bypass) Knocker already exists in any loaded level. */
	public static boolean otherNaturalKnockerExists(KnockerEntity self) {
		MinecraftServer server = self.level().getServer();
		if (server == null) {
			return false;
		}
		for (ServerLevel level : server.getAllLevels()) {
			List<KnockerEntity> found = new java.util.ArrayList<>(level.getEntities(ModEntities.KNOCKER,
					k -> k != self && k.isAlive() && !k.isRemoved() && !k.entityTags().contains("bypass")));
			if (!found.isEmpty()) {
				return true;
			}
		}
		return false;
	}

	public static ServerPlayer nearestPlayer(ServerLevel level, LivingEntity center, double radius) {
		ServerPlayer best = null;
		double bestDist = radius * radius;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			double d = player.distanceToSqr(center);
			if (d <= bestDist) {
				bestDist = d;
				best = player;
			}
		}
		return best;
	}

	public static LivingEntity nearestAttackablePlayer(ServerLevel level, LivingEntity center, double radius) {
		ServerPlayer best = null;
		double bestDist = radius * radius;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
				continue;
			}
			double d = player.distanceToSqr(center);
			if (d <= bestDist) {
				bestDist = d;
				best = player;
			}
		}
		return best;
	}

	// ------------------------------------------------------------------ natural spawning

	private static void tryNaturalSpawn(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		long absolute = KnockerUtil.absoluteTime(overworld);
		if (absolute < KnockerEntity.FIRST_APPEARANCE_TICKS) {
			return;
		}
		long timeOfDay = Math.floorMod(absolute, 24000L);
		// night only (sunset 13000 .. sunrise 23000)
		if (timeOfDay < 13000L || timeOfDay > 23000L) {
			return;
		}
		if (findAnyKnocker(server) != null) {
			return;
		}
		List<ServerPlayer> players = overworld.players().stream()
				.filter(p -> p.isAlive() && !p.isSpectator())
				.toList();
		if (players.isEmpty()) {
			return;
		}
		if (overworld.getRandom().nextDouble() > 0.45) {
			return;
		}
		ServerPlayer player = players.get(overworld.getRandom().nextInt(players.size()));
		double angle = overworld.getRandom().nextDouble() * Math.PI * 2.0;
		double distance = 24.0 + overworld.getRandom().nextDouble() * 40.0;
		int x = net.minecraft.util.Mth.floor(player.getX() + Math.cos(angle) * distance);
		int z = net.minecraft.util.Mth.floor(player.getZ() + Math.sin(angle) * distance);
		Vec3 spot = KnockerUtil.findSurfaceSpot(overworld, x, z);
		if (spot == null) {
			return;
		}
		if (Math.abs(spot.y - player.getY()) > 40.0) {
			return;
		}
		// the spawn rules of the addon use the overworld biome tag and light 0..15, weight 30 (dark) / 5 (bright)
		if (!overworld.getBlockState(net.minecraft.core.BlockPos.containing(spot.x, spot.y - 0.1, spot.z)).isSolid()) {
			return;
		}
		EntityType<KnockerEntity> type = ModEntities.KNOCKER;
		KnockerEntity knocker = type.spawn(overworld, net.minecraft.core.BlockPos.containing(spot.x, spot.y, spot.z), EntitySpawnReason.NATURAL);
		if (knocker != null) {
			// spawn sound is handled by the entity on its first tick (after the singleton check)
		}
	}

	public static void resetTransient() {
		StalkManager.clear();
		LAST_WHISPER_GIVE.clear();
	}
}
