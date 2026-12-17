package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.config.KnockerConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Per-player jumpscare cooldown tracker, based on the absolute world clock
 * ({@code KnockerUtil.absoluteTime(level)}).
 *
 * The old STALK / STARE / JUMPSCARE poll (teleport behind the player every 80 ticks,
 * proximity jumpscare and pacifist threat loop) has been removed: lurking, observation,
 * expulsions and the rare jumpscare are now driven by {@code KnockerEntity.tickStalk()},
 * and natural visit lifecycles by {@link KnockerVisitManager}.
 */
public final class StalkManager {
	private static final Map<UUID, Long> LAST_JUMPSCARE = new HashMap<>();

	private StalkManager() {
	}

	/** Clears transient state (called from KnockerManager.resetTransient). */
	public static void clear() {
		LAST_JUMPSCARE.clear();
	}

	/** Kept for KnockerManager.onServerTick; global stalking no longer needs a poll (no-op). */
	public static void tick(MinecraftServer server) {
		// No-op: stalking is handled per entity in KnockerEntity.tickStalk().
	}

	/**
	 * True when the player may receive a jumpscare: feature enabled and enough ticks
	 * elapsed since the last marked jumpscare (or never scared).
	 */
	public static boolean canJumpscare(ServerPlayer player, long nowTicks) {
		if (player == null || !KnockerConfig.jumpscareEnabled()) {
			return false;
		}
		Long last = LAST_JUMPSCARE.get(player.getUUID());
		if (last == null) {
			return true;
		}
		if (nowTicks < last) {
			// the world clock jumped backwards (/time set): allow it again
			return true;
		}
		long cooldown = Math.max(0L, KnockerConfig.jumpscareCooldownTicks());
		return nowTicks - last >= cooldown;
	}

	/** Records a jumpscare for the player at the given absolute time. */
	public static void markJumpscare(ServerPlayer player, long nowTicks) {
		if (player != null) {
			LAST_JUMPSCARE.put(player.getUUID(), nowTicks);
		}
	}
}
