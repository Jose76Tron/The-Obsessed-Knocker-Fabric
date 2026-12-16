package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.entity.KnockerMode;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.menu.Dialogue;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Port of the "STALK / STARE / JUMPSCARE SYSTEM" and the pacifist threat poll of main.js.
 * Runs every 5 server ticks.
 */
public final class StalkManager {
	public static final double STALK_MAX_DISTANCE = 40.0;
	public static final int STALK_REPOSITION_CD = 80;
	public static final double JUMPSCARE_RANGE = 5.0;
	public static final int JUMPSCARE_COOLDOWN = 4800;

	private static final Map<UUID, Long> LAST_JUMPSCARE = new HashMap<>();

	private StalkManager() {
	}

	public static void clear() {
		LAST_JUMPSCARE.clear();
	}

	public static void tick(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			List<KnockerEntity> knockers = new java.util.ArrayList<>(level.getEntities(ModEntities.KNOCKER,
					k -> k.isAlive() && !k.isRemoved() && k.getMode() == KnockerMode.STALK));
			if (knockers.isEmpty()) {
				continue;
			}
			List<ServerPlayer> players = level.players();
			if (players.isEmpty()) {
				continue;
			}
			long now = KnockerUtil.absoluteTime(level);
			for (KnockerEntity knocker : knockers) {
				boolean watchedByAnyone = false;
				double closestDist = Double.MAX_VALUE;
				ServerPlayer closestPlayer = null;

				for (ServerPlayer player : players) {
					if (!player.isAlive() || player.isSpectator()) {
						continue;
					}
					double dist = Math.sqrt(player.distanceToSqr(knocker));
					if (dist > STALK_MAX_DISTANCE) {
						continue;
					}
					if (knocker.isLookingAtMe(player)) {
						watchedByAnyone = true;
						if (dist < closestDist) {
							closestDist = dist;
							closestPlayer = player;
						}
					} else if (!watchedByAnyone && dist < closestDist) {
						closestDist = dist;
						closestPlayer = player;
					}
				}

				boolean wasWatched = knocker.isFrozen();
				if (watchedByAnyone) {
					if (!wasWatched) {
						knocker.setFrozen(true);
						if (closestPlayer != null) {
							KnockerUtil.face(knocker, closestPlayer.getEyePosition());
						}
						KnockerUtil.playSound(level, knocker, ModSounds.KNOCKER_WHISTLE, SoundSource.HOSTILE, 0.5F, 1.3F, 8.0);
					} else if (closestPlayer != null) {
						KnockerUtil.face(knocker, closestPlayer.getEyePosition());
					}
				} else {
					if (wasWatched) {
						knocker.setFrozen(false);
					}
					if (closestPlayer != null && knocker.getBusyTicks() <= 0) {
						int tier = BondManager.getTier(closestPlayer);
						long lastReposition = knocker.getLastRepositionTick();
						boolean cooledDown = (now - lastReposition) >= STALK_REPOSITION_CD;
						if (tier >= 1 && cooledDown && closestDist > JUMPSCARE_RANGE) {
							double targetDist = tier >= 3 ? 7.0 : (tier == 2 ? 12.0 : 18.0);
							knocker.repositionBehind(closestPlayer, targetDist);
							knocker.setLastRepositionTick(now);
						} else if (tier >= 2 && closestDist <= JUMPSCARE_RANGE && players.size() == 1) {
							long lastScare = LAST_JUMPSCARE.getOrDefault(closestPlayer.getUUID(), (long) -JUMPSCARE_COOLDOWN);
							if ((now - lastScare) >= JUMPSCARE_COOLDOWN) {
								jumpscare(level, closestPlayer, knocker);
								LAST_JUMPSCARE.put(closestPlayer.getUUID(), now);
							}
						}
					}
				}

				// Pacifist threats: within striking range, but combat disabled for that player
				if (!watchedByAnyone && closestPlayer != null && knocker.getBusyTicks() <= 0 && knocker.getThreatCooldown() <= 0
						&& closestPlayer.entityTags().contains("k_pacifist") && !closestPlayer.isCreative()) {
					int tier = BondManager.getTier(closestPlayer);
					double range = tier == 1 ? 4.0 : tier == 2 ? 3.0 : tier == 3 ? 2.0 : 0.0;
					if (range > 0.0 && closestDist <= range && ThreadLocalRandom.current().nextDouble() < 0.02) {
						BondManager.say(closestPlayer, Dialogue.threat(KnockerLang.of(closestPlayer), tier), tier);
						knocker.setThreatCooldown(100 + ThreadLocalRandom.current().nextInt(80));
					}
				}
			}
		}
	}

	private static void jumpscare(ServerLevel level, ServerPlayer player, KnockerEntity knocker) {
		Vec3 dir = player.getViewVector(1.0F);
		Vec3 dest = KnockerUtil.findSafeSpot(level, player.getX() + dir.x * 1.3, player.getY(), player.getZ() + dir.z * 1.3);
		KnockerUtil.teleportAndFace(knocker, dest.x, dest.y, dest.z, player.getEyePosition());
		KnockerUtil.playSound(level, knocker, ModSounds.KNOCKER_SCARE, SoundSource.HOSTILE, 1.0F, 1.0F, 8.0);
		String line = Translations.pick(KnockerLang.of(player), "lines.jumpscare");
		BondManager.say(player, line, BondManager.getTier(player));
		MinecraftServer server = level.getServer();
		if (server != null) {
			KnockerScheduler.run(server.getTickCount(), 12, () -> {
				if (knocker.isAlive() && !knocker.isRemoved() && knocker.level() == level) {
					knocker.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false));
					if (player.level() == level) {
						knocker.repositionBehind(player, 24.0);
					}
				}
			});
		}
	}
}
