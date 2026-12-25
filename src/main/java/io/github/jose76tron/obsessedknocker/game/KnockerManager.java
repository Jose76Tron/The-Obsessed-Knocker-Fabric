package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Server side orchestration: tick scheduler and shared helpers.
 */
public final class KnockerManager {
	private KnockerManager() {
	}

	public static void onServerTick(MinecraftServer server) {
		int tick = server.getTickCount();
		KnockerScheduler.tick(tick);

		if (tick % 5 == 0) {
			StalkManager.tick(server);
		}
		if (tick % 5 == 0) {
			KnockerMoodManager.tick(server);
		}
		if (tick % 20 == 0) {
			AmbientManager.tick(server);
		}
		if (tick % 20 == 0) {
			KnockerVisitManager.tickPlanner(server);
		}
	}

	// ------------------------------------------------------------------ shared helpers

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
			List<? extends KnockerEntity> found = level.getEntities(ModEntities.KNOCKER, k -> k.isAlive() && !k.isRemoved());
			if (!found.isEmpty()) {
				return found.get(0);
			}
		}
		return null;
	}

	/** True if a natural visit Knocker (tag ok_visit, not bypass) exists in any loaded level. */
	public static boolean anyNaturalKnockerExists(MinecraftServer server) {
		if (server == null) {
			return false;
		}
		for (ServerLevel level : server.getAllLevels()) {
			if (!level.getEntities(ModEntities.KNOCKER, KnockerVisitManager::isNaturalVisit).isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** True if another natural (non-bypass) Knocker already exists in any loaded level. */
	public static boolean otherNaturalKnockerExists(KnockerEntity self) {
		if (self == null) {
			return false;
		}
		MinecraftServer server = self.level().getServer();
		if (server == null) {
			return false;
		}
		for (ServerLevel level : server.getAllLevels()) {
			if (!level.getEntities(ModEntities.KNOCKER, k -> k != self && KnockerVisitManager.isNaturalVisit(k)).isEmpty()) {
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

	public static void resetTransient() {
		StalkManager.clear();
		KnockerMoodManager.clear();
	}
}
