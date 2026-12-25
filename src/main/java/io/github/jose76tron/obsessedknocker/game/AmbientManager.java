package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.entity.KnockerMode;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Subtle, rare dread cues tied to natural Knocker visits.
 *
 * <p>Night visits use the full dread catalogue. Day visits (the daytime follower) use a minimal
 * catalogue of distant voices only (whistle and mutter): no breaths, darkness, actionbar messages
 * or house voices are ever triggered during the day.
 *
 * <p>The layer is intentionally silent while the Knocker is visible to a player: cues are only
 * considered for players who have no line of sight to a non-frozen, stalking, natural Knocker that
 * is not looking straight at them. Sounds are played at the Knocker's position with a tight
 * audible radius, with the only exception of physical "house" voices (door / window / roof) that
 * are anchored to the block they come from so nearby players can hear them from the right place.
 *
 * <p>Anti-spam is enforced per player: at least 30 seconds between any two cues, a small per-cycle
 * budget that grows slightly with the bond tier (smaller during the day), per-cue cooldowns and
 * per-cycle caps, and no cue ever repeats twice in a row.
 *
 * <p>Called every 20 ticks from {@link KnockerManager#onServerTick(MinecraftServer)}; never throws
 * if a level, entity or player disappears mid-iteration.
 */
public final class AmbientManager {
	/** Ticks in a Minecraft day; also the night bucket used to reset budgets. */
	private static final long NIGHT_TICKS = 24000L;
	/** Minimum separation between any two cues for the same player (30 s). */
	private static final long GLOBAL_SEPARATION = 600L;
	/** The visitor must have been stalking for this long before any cue can fire. */
	private static final int SETTLE_TICKS = 80;
	/** Offline players keep their state for this long (server ticks) before it is dropped. */
	private static final long OFFLINE_STATE_TTL = 24000L;
	private static final long CLEANUP_INTERVAL = 1200L;
	/** Sentinel for "never happened"; the absolute world clock is never negative. */
	private static final long NEVER = -10000L;

	private static final Map<UUID, DreadState> STATES = new HashMap<>();
	private static long lastCleanupTick = -CLEANUP_INTERVAL;

	private AmbientManager() {
	}

	/**
	 * The catalogue of cues. Every entry lists its night weight for the weighted pick, cooldown in
	 * absolute ticks, per-cycle cap per player and the player-to-Knocker distance window. Day
	 * visits use a reduced catalogue with their own weights (see {@link #DAY_CUES}).
	 */
	private enum Cue {
		BREATH("breath_hidden", 35, 900L, 2, 4.0, 16.0),
		WHISTLE("whistle_far", 15, 2400L, 1, 24.0, 48.0),
		MUTTER("mutter", 10, 2400L, 1, 18.0, 40.0),
		DARKNESS("darkness_hidden", 12, 2400L, 1, 3.0, 8.0),
		ACTIONBAR("actionbar", 12, 1800L, 1, 10.0, 32.0),
		DOOR("door_voice", 8, 3600L, 1, 14.0, 44.0),
		WINDOW("window_voice", 8, 3600L, 1, 14.0, 36.0),
		ROOF("roof_steps", 6, 3600L, 1, 18.0, 44.0);

		private final String id;
		private final int weight;
		private final long cooldownTicks;
		private final int maxPerNight;
		private final double minDist;
		private final double maxDist;

		Cue(String id, int weight, long cooldownTicks, int maxPerNight, double minDist, double maxDist) {
			this.id = id;
			this.weight = weight;
			this.cooldownTicks = cooldownTicks;
			this.maxPerNight = maxPerNight;
			this.minDist = minDist;
			this.maxDist = maxDist;
		}
	}

	/** Daytime catalogue weights; only used for natural day visits. */
	private static final int DAY_WHISTLE_WEIGHT = 60;
	private static final int DAY_MUTTER_WEIGHT = 40;
	/** Minimal daytime catalogue: distant voices only, never physical or status cues. */
	private static final Cue[] DAY_CUES = {Cue.WHISTLE, Cue.MUTTER};

	/** Per-player anti-spam memory. */
	private static final class DreadState {
		private long nightKey = Long.MIN_VALUE;
		private UUID knockerId;
		private long lastCueTick = NEVER;
		private int budgetUsed;
		private String lastCueId;
		private long lastActionbarTick = NEVER;
		private Long lastWhisper;
		/** Alternates ellipsis (false) and whisper (true) across actionbar cues and nights. */
		private boolean nextActionbarWhisper;
		private long lastSeenServerTick;
		private final Map<String, Long> lastByCue = new HashMap<>();
		private final Map<String, Integer> countByCue = new HashMap<>();

		/**
		 * Resets the nightly budget when the night or the visiting Knocker changes. Global
		 * separation, the last cue id and per-cue cooldowns deliberately survive so a change of
		 * night or visitor can never be used to bypass the anti-spam rules.
		 */
		private void beginNight(long night, UUID knocker) {
			this.nightKey = night;
			this.knockerId = knocker;
			this.budgetUsed = 0;
			this.countByCue.clear();
		}
	}

	/** Lazily resolved block targets for the position-anchored cues. */
	private static final class CueTargets {
		private BlockPos door;
		private BlockPos glass;
		private BlockPos roof;
	}

	public static void tick(MinecraftServer server) {
		if (server == null) {
			return;
		}
		long serverTick = server.getTickCount();
		cleanupIfNeeded(server, serverTick);
		ThreadLocalRandom random = ThreadLocalRandom.current();
		for (ServerLevel level : server.getAllLevels()) {
			try {
				tickLevel(server, level, serverTick, random);
			} catch (Exception ignored) {
				// A level disappearing mid-tick must never break the server tick.
			}
		}
	}

	private static void tickLevel(MinecraftServer server, ServerLevel level, long serverTick, ThreadLocalRandom random) {
		if (level == null) {
			return;
		}
		List<KnockerEntity> knockers;
		try {
			knockers = new ArrayList<>(level.getEntities(ModEntities.KNOCKER,
					k -> k.isAlive() && !k.isRemoved()
							&& k.getMode() == KnockerMode.STALK
							&& !k.isFrozen()
							&& !k.hasActiveMood()
							&& !k.isConversing()
							&& k.getModeTicks() > SETTLE_TICKS
							&& KnockerVisitManager.isNaturalVisit(k)));
		} catch (Exception e) {
			return;
		}
		if (knockers.isEmpty()) {
			return;
		}
		for (KnockerEntity knocker : knockers) {
			try {
				tickKnocker(server, level, knocker, serverTick, random);
			} catch (Exception ignored) {
			}
		}
	}

	private static void tickKnocker(MinecraftServer server, ServerLevel level, KnockerEntity knocker, long serverTick,
			ThreadLocalRandom random) {
		if (knocker == null || knocker.isRemoved() || !knocker.isAlive() || knocker.level() != level
				|| knocker.getMode() != KnockerMode.STALK || knocker.isFrozen()
				|| knocker.hasActiveMood() || knocker.isConversing()
				|| knocker.getModeTicks() <= SETTLE_TICKS) {
			return;
		}
		// Only natural visits produce cues; day and night visits pick from different catalogues.
		if (!KnockerVisitManager.isNaturalVisit(knocker)) {
			return;
		}
		boolean dayVisit = KnockerVisitManager.isDayVisit(knocker);
		if (!dayVisit && !KnockerVisitManager.isNightVisit(knocker)) {
			return;
		}
		long now;
		long nightKey;
		try {
			now = KnockerUtil.absoluteTime(level);
			nightKey = Math.floorDiv(now, NIGHT_TICKS);
		} catch (Exception e) {
			return;
		}
		UUID knockerId = knocker.getUUID();

		for (ServerPlayer player : level.players()) {
			try {
				if (player == null || !player.isAlive() || player.isSpectator() || player.level() != level) {
					continue;
				}
				if (player.hurtTime > 0) {
					continue;
				}
				DreadState state = STATES.computeIfAbsent(player.getUUID(), id -> new DreadState());
				state.lastSeenServerTick = serverTick;
				if (state.nightKey != nightKey || !knockerId.equals(state.knockerId)) {
					state.beginNight(nightKey, knockerId);
				}

				// Gold rule: complete silence while the Knocker can be seen, is watching the player
				// or is frozen in place.
				if (knocker.isFrozen() || knocker.isInvisible()
						|| knocker.isLookingAtMe(player) || player.hasLineOfSight(knocker)) {
					continue;
				}

				// Global anti-spam gates: separation, per-cycle budget and settling time.
				if (now - state.lastCueTick < GLOBAL_SEPARATION) {
					continue;
				}
				int tier = BondManager.getTier(player);
				int maxBudget = dayVisit
						? 1 + (tier >= 2 ? 1 : 0)
						: 3 + Math.max(0, Math.min(3, tier) - 1);
				if (state.budgetUsed >= maxBudget) {
					continue;
				}

				float dist = player.distanceTo(knocker);
				attemptCue(level, server, knocker, player, state, tier, dayVisit, dist, now, serverTick, random);
			} catch (Exception ignored) {
				// A player, entity or level disappearing mid-tick must never throw.
			}
		}
	}

	private static void attemptCue(ServerLevel level, MinecraftServer server, KnockerEntity knocker, ServerPlayer player,
			DreadState state, int tier, boolean dayVisit, float dist, long now, long serverTick,
			ThreadLocalRandom random) {
		Cue[] catalogue = dayVisit ? DAY_CUES : Cue.values();
		Cue[] available = new Cue[catalogue.length];
		int count = 0;
		int totalWeight = 0;
		CueTargets targets = new CueTargets();
		for (Cue cue : catalogue) {
			// Never the same cue twice in a row.
			if (cue.id.equals(state.lastCueId)) {
				continue;
			}
			if (!isReady(state, cue, now)) {
				continue;
			}
			if (dist < cue.minDist || dist > cue.maxDist) {
				continue;
			}
			// Position checks (door / glass / roof) only run after all gates above passed.
			if (!passesSpecialGate(level, player, cue, targets)) {
				continue;
			}
			available[count++] = cue;
			totalWeight += weightOf(cue, dayVisit);
		}
		if (count == 0 || totalWeight <= 0) {
			return;
		}

		int roll = random.nextInt(totalWeight);
		Cue chosen = available[count - 1];
		for (int i = 0; i < count; i++) {
			roll -= weightOf(available[i], dayVisit);
			if (roll < 0) {
				chosen = available[i];
				break;
			}
		}

		if (!applyCue(level, server, knocker, player, state, tier, dist, now, serverTick, random, chosen, targets)) {
			return;
		}
		state.lastCueId = chosen.id;
		state.lastCueTick = now;
		state.budgetUsed++;
		state.lastByCue.put(chosen.id, now);
		state.countByCue.merge(chosen.id, 1, Integer::sum);
		if (chosen == Cue.ACTIONBAR) {
			state.lastActionbarTick = now;
		}
	}

	/** Weighted-pick weight; day visits only ever reach WHISTLE and MUTTER. */
	private static int weightOf(Cue cue, boolean dayVisit) {
		if (!dayVisit) {
			return cue.weight;
		}
		return switch (cue) {
			case WHISTLE -> DAY_WHISTLE_WEIGHT;
			case MUTTER -> DAY_MUTTER_WEIGHT;
			default -> 0;
		};
	}

	private static boolean isReady(DreadState state, Cue cue, long now) {
		if (state.countByCue.getOrDefault(cue.id, 0) >= cue.maxPerNight) {
			return false;
		}
		Long last = state.lastByCue.get(cue.id);
		return last == null || now - last >= cue.cooldownTicks;
	}

	private static boolean passesSpecialGate(ServerLevel level, ServerPlayer player, Cue cue, CueTargets targets) {
		BlockPos center = player.blockPosition();
		return switch (cue) {
			case DOOR -> {
				if (!isRoofed(level, center)) {
					yield false;
				}
				if (targets.door == null) {
					targets.door = findNearestDoor(level, center, 8);
				}
				yield targets.door != null;
			}
			case WINDOW -> {
				if (targets.glass == null) {
					targets.glass = findNearestGlass(level, center, 3);
				}
				yield targets.glass != null;
			}
			case ROOF -> {
				if (targets.roof == null) {
					targets.roof = findRoofAbove(level, center);
				}
				yield targets.roof != null;
			}
			default -> true;
		};
	}

	private static boolean applyCue(ServerLevel level, MinecraftServer server, KnockerEntity knocker, ServerPlayer player,
			DreadState state, int tier, float dist, long now, long serverTick, ThreadLocalRandom random, Cue cue,
			CueTargets targets) {
		switch (cue) {
			case BREATH -> {
				float pitch = 0.9F + random.nextFloat() * 0.1F;
				KnockerUtil.playSound(level, knocker.getX(), knocker.getY(), knocker.getZ(),
						ModSounds.KNOCKER_BREATH, SoundSource.AMBIENT, 0.5F, pitch, 16.0);
				return true;
			}
			case WHISTLE -> {
				float pitch = 0.9F + random.nextFloat() * 0.15F;
				KnockerUtil.playSound(level, knocker.getX(), knocker.getY(), knocker.getZ(),
						ModSounds.KNOCKER_WHISTLE, SoundSource.AMBIENT, 0.4F, pitch, 28.0);
				return true;
			}
			case MUTTER -> {
				KnockerUtil.playSound(level, knocker.getX(), knocker.getY(), knocker.getZ(),
						ModSounds.KNOCKER_IDLE, SoundSource.AMBIENT, 0.35F, 0.9F, 24.0);
				return true;
			}
			case DARKNESS -> {
				player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, false, false));
				return true;
			}
			case ACTIONBAR -> {
				ModLanguage language = KnockerLang.of(player);
				String text;
				boolean notAlone = (tier == 0 || tier == 2)
						&& dist >= 14.0F && dist <= 28.0F
						&& random.nextDouble() < 0.35;
				if (notAlone) {
					text = Translations.text(language, "messages.ambient_not_alone");
				} else if (state.nextActionbarWhisper) {
					text = Translations.pick(language, "ambient.whisper");
					state.nextActionbarWhisper = false;
					state.lastWhisper = now;
				} else {
					text = Translations.text(language, "ambient.ellipsis");
					state.nextActionbarWhisper = true;
				}
				player.sendSystemMessage(Component.literal(text), true);
				return true;
			}
			case DOOR -> {
				BlockPos doorPos = targets.door != null ? targets.door : findNearestDoor(level, player.blockPosition(), 8);
				if (doorPos == null) {
					return false;
				}
				KnockerUtil.playSound(level, doorPos.getX() + 0.5, doorPos.getY() + 0.5, doorPos.getZ() + 0.5,
						ModSounds.KNOCKER_SOUNDDOOR, SoundSource.AMBIENT, 1.0F, 1.0F, 16.0);
				return true;
			}
			case WINDOW -> {
				BlockPos glassPos = targets.glass != null ? targets.glass : findNearestGlass(level, player.blockPosition(), 3);
				if (glassPos == null) {
					return false;
				}
				KnockerUtil.playSound(level, glassPos.getX() + 0.5, glassPos.getY() + 0.5, glassPos.getZ() + 0.5,
						ModSounds.KNOCKER_SOUNDWINDOW, SoundSource.AMBIENT, 1.0F, 0.85F, 14.0);
				return true;
			}
			case ROOF -> {
				BlockPos roofPos = targets.roof != null ? targets.roof : findRoofAbove(level, player.blockPosition());
				if (roofPos == null) {
					return false;
				}
				scheduleRoofSteps(server, level, roofPos, serverTick, random);
				return true;
			}
			default -> {
				return false;
			}
		}
	}

	/**
	 * Schedules three soft steps on top of the player's roof, 6 ticks apart, through the shared
	 * KnockerScheduler. No blocks or entities are touched.
	 */
	private static void scheduleRoofSteps(MinecraftServer server, ServerLevel level, BlockPos roofPos, long serverTick,
			ThreadLocalRandom random) {
		double baseX = roofPos.getX() + 0.5;
		double baseZ = roofPos.getZ() + 0.5;
		double stepX = (random.nextBoolean() ? 1.0 : -1.0) * 0.28;
		double stepZ = (random.nextBoolean() ? 1.0 : -1.0) * 0.18;
		double[] xs = new double[3];
		double[] zs = new double[3];
		float[] pitches = new float[3];
		for (int i = 0; i < 3; i++) {
			double offset = i - 1.0;
			xs[i] = baseX + stepX * offset + (random.nextDouble() - 0.5) * 0.1;
			zs[i] = baseZ + stepZ * offset + (random.nextDouble() - 0.5) * 0.1;
			pitches[i] = 0.85F + 0.07F * i;
		}
		for (int i = 0; i < 3; i++) {
			int step = i;
			int delay = 1 + i * 6;
			KnockerScheduler.run(serverTick, delay, () -> {
				try {
					if (level.getServer() == null) {
						return;
					}
					KnockerUtil.playSound(level, xs[step], roofPos.getY() + 1.0, zs[step],
							SoundEvents.ZOMBIE_STEP, SoundSource.AMBIENT, 0.55F, pitches[step], 12.0);
				} catch (Exception ignored) {
				}
			});
		}
	}

	private static boolean isRoofed(ServerLevel level, BlockPos pos) {
		if (!level.canSeeSky(pos)) {
			return true;
		}
		for (int dy = 3; dy <= 5; dy++) {
			BlockPos above = pos.above(dy);
			if (level.isLoaded(above) && level.getBlockState(above).isSolid()) {
				return true;
			}
		}
		return false;
	}

	private static BlockPos findRoofAbove(ServerLevel level, BlockPos playerPos) {
		for (int dy = 3; dy <= 5; dy++) {
			BlockPos roof = playerPos.above(dy);
			if (!level.isLoaded(roof)) {
				continue;
			}
			if (level.getBlockState(roof).isSolid()
					&& level.getBlockState(roof.above()).isAir()
					&& level.getBlockState(roof.above(2)).isAir()) {
				return roof.immutable();
			}
		}
		return null;
	}

	private static BlockPos findNearestDoor(ServerLevel level, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDistSqr = (double) radius * radius;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
				center.offset(radius, radius, radius))) {
			if (!level.isLoaded(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof DoorBlock) {
				double d = pos.distSqr(center);
				if (d <= bestDistSqr) {
					bestDistSqr = d;
					best = pos.immutable();
				}
			}
		}
		return best;
	}

	private static BlockPos findNearestGlass(ServerLevel level, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDistSqr = (double) radius * radius;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
				center.offset(radius, radius, radius))) {
			if (!level.isLoaded(pos)) {
				continue;
			}
			if (KnockerActions.isGlass(level.getBlockState(pos))) {
				double d = pos.distSqr(center);
				if (d <= bestDistSqr) {
					bestDistSqr = d;
					best = pos.immutable();
				}
			}
		}
		return best;
	}

	private static void cleanupIfNeeded(MinecraftServer server, long serverTick) {
		if (lastCleanupTick <= serverTick && serverTick - lastCleanupTick < CLEANUP_INTERVAL) {
			return;
		}
		lastCleanupTick = serverTick;
		try {
			Iterator<Map.Entry<UUID, DreadState>> iterator = STATES.entrySet().iterator();
			while (iterator.hasNext()) {
				Map.Entry<UUID, DreadState> entry = iterator.next();
				if (server.getPlayerList().getPlayer(entry.getKey()) == null
						&& serverTick - entry.getValue().lastSeenServerTick > OFFLINE_STATE_TTL) {
					iterator.remove();
				}
			}
		} catch (Exception ignored) {
		}
	}
}
