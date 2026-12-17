package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.config.KnockerConfig;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.ArrayList;
import java.util.List;

/**
 * Rare natural-visit planner and visit lifecycle.
 *
 * A natural visit is a Knocker tagged {@link #TAG_VISIT} that is not tagged {@link #TAG_BYPASS}.
 * Natural Knockers have a per-tick time budget, vanish at dawn or when they leave the overworld,
 * and are discarded silently (no loot, no death drops) when the visit ends.
 *
 * Planner state is persisted in the scoreboard under the fake holder {@code #knocker}:
 * {@code ok_last_night} (last night evaluated), {@code ok_last_visit} (night of the last visit)
 * and {@code ok_next_night} (first night allowed to roll again).
 */
public final class KnockerVisitManager {
	public static final String TAG_VISIT = "ok_visit";
	public static final String TAG_BYPASS = "bypass";

	private static final String STATE_HOLDER = "#knocker";
	private static final String OBJECTIVE_LAST_NIGHT = "ok_last_night";
	private static final String OBJECTIVE_LAST_VISIT = "ok_last_visit";
	private static final String OBJECTIVE_NEXT_NIGHT = "ok_next_night";

	private static final int NIGHT_START_TOD = 13000;
	private static final int NIGHT_END_TOD = 23000;
	private static final long DAWN_START_TOD = 12000L;
	private static final long FIRST_NIGHT = 2L;
	private static final int DEFAULT_NEXT_ALLOWED_NIGHT = 2;

	private static final double SPAWN_MIN_DISTANCE = 44.0;
	private static final double SPAWN_MAX_DISTANCE = 64.0;
	private static final double SPAWN_MAX_VERTICAL = 32.0;
	private static final double VIEW_CONE_DOT_LIMIT = 0.10;
	private static final int BACK_SIDE_CANDIDATES = 16;
	private static final int FALLBACK_CANDIDATES = 8;
	private static final int ANGLE_RETRIES = 8;

	public enum VisitEndReason {
		TIME_BUDGET, DAWN, SCARED, AI_FINISHED, LEFT_OVERWORLD
	}

	private KnockerVisitManager() {
	}

	// ------------------------------------------------------------------ visit lifecycle

	/** A natural visit: alive, not removed, tagged ok_visit and not tagged bypass. */
	public static boolean isNaturalVisit(KnockerEntity k) {
		return k != null && k.isAlive() && !k.isRemoved()
				&& k.entityTags().contains(TAG_VISIT) && !k.entityTags().contains(TAG_BYPASS);
	}

	public static void beginNaturalVisit(KnockerEntity k, int visitTicks) {
		if (k == null) {
			return;
		}
		k.addTag(TAG_VISIT);
		k.removeTag(TAG_BYPASS);
		k.setVisitTicksRemaining(visitTicks);
	}

	/**
	 * Called every tick from {@code KnockerEntity.tick}. Returns true when the entity was retired
	 * and the caller must stop ticking it.
	 */
	public static boolean tickVisit(KnockerEntity k, ServerLevel level) {
		if (!isNaturalVisit(k) || level == null) {
			return false;
		}
		if (level.dimension() != Level.OVERWORLD) {
			onVisitEnded(k, VisitEndReason.LEFT_OVERWORLD);
			return true;
		}
		long clock = KnockerUtil.absoluteTime(level);
		long tod = Math.floorMod(clock, 24000L);
		if (tod >= NIGHT_END_TOD || tod < DAWN_START_TOD) {
			onVisitEnded(k, VisitEndReason.DAWN);
			return true;
		}
		int remaining = k.getVisitTicksRemaining() - 1;
		if (remaining <= 0) {
			onVisitEnded(k, VisitEndReason.TIME_BUDGET);
			return true;
		}
		k.setVisitTicksRemaining(remaining);
		return false;
	}

	public static void onScaredAway(KnockerEntity k) {
		onVisitEnded(k, VisitEndReason.SCARED);
	}

	/**
	 * Ends a natural visit. Idempotent; bypass or non-visit Knockers are never touched.
	 */
	public static void onVisitEnded(KnockerEntity k, VisitEndReason reason) {
		if (k == null || reason == null) {
			return;
		}
		if (!isNaturalVisit(k)) {
			return;
		}
		if (!k.isAlive() || k.isRemoved()) {
			return;
		}
		long night = currentNight(k);
		ObsessedKnocker.LOGGER.info("Natural Knocker visit ended: {} at night {}", reason, night);
		k.discardSilently();
	}

	private static long currentNight(KnockerEntity k) {
		if (k.level() instanceof ServerLevel level && level.getServer() != null) {
			return Math.floorDiv(KnockerUtil.absoluteTime(level), 24000L);
		}
		return -1L;
	}

	// ------------------------------------------------------------------ nightly planner

	/** Called every second (20 ticks) from {@code KnockerManager.onServerTick}. */
	public static void tickPlanner(MinecraftServer server) {
		if (server == null || !KnockerConfig.allowNaturalSpawn()) {
			return;
		}
		ServerLevel overworld = server.overworld();
		long clock = KnockerUtil.absoluteTime(overworld);
		long tod = Math.floorMod(clock, 24000L);
		if (tod < NIGHT_START_TOD || tod >= NIGHT_END_TOD) {
			return;
		}
		long nightL = Math.floorDiv(clock, 24000L);
		if (nightL < FIRST_NIGHT) {
			return;
		}
		int night = (int) Math.max(0L, Math.min((long) Integer.MAX_VALUE, nightL));

		Scoreboard scoreboard = server.getScoreboard();
		ScoreHolder state = ScoreHolder.forNameOnly(STATE_HOLDER);
		int lastEval = readScore(scoreboard, state, OBJECTIVE_LAST_NIGHT, -1);
		int nextAllowed = readScore(scoreboard, state, OBJECTIVE_NEXT_NIGHT, DEFAULT_NEXT_ALLOWED_NIGHT);
		int lastVisit = readScore(scoreboard, state, OBJECTIVE_LAST_VISIT, -1);

		// Tolerate the world clock jumping backwards (e.g. /time set).
		long maxAllowed = (long) night + KnockerConfig.maxGapNights();
		if (nextAllowed > maxAllowed) {
			nextAllowed = (int) Math.min(Integer.MAX_VALUE, maxAllowed);
			writeScore(scoreboard, state, OBJECTIVE_NEXT_NIGHT, nextAllowed);
		}
		if (lastEval > night) {
			lastEval = -1;
		}
		if (lastVisit > night) {
			lastVisit = -1;
		}

		// One evaluation per night; consume the night even if nobody is online or no visit happens.
		if (lastEval >= night) {
			return;
		}
		writeScore(scoreboard, state, OBJECTIVE_LAST_NIGHT, night);

		// Cooldown: minimum rest nights plus the random extra nights from the last visit.
		if (night < nextAllowed) {
			return;
		}

		List<ServerPlayer> eligible = new ArrayList<>();
		for (ServerPlayer player : overworld.players()) {
			if (player.isAlive() && !player.isSpectator() && !player.isCreative()) {
				eligible.add(player);
			}
		}
		if (eligible.isEmpty()) {
			return;
		}
		if (KnockerManager.anyNaturalKnockerExists(server)) {
			return;
		}
		RandomSource random = overworld.getRandom();
		if (random.nextDouble() >= KnockerConfig.spawnChancePerNight()) {
			return;
		}

		ServerPlayer target = eligible.get(random.nextInt(eligible.size()));
		KnockerEntity knocker = spawnNear(overworld, target);
		if (knocker == null) {
			// Spawn failed: the night stays consumed, without an extra cooldown.
			return;
		}
		beginNaturalVisit(knocker, KnockerConfig.visitDurationTicks());
		int rest = KnockerConfig.minNightsBetweenVisits() + random.nextInt(KnockerConfig.extraRandomNights() + 1);
		int nextAllowedNight = (int) Math.min(Integer.MAX_VALUE, (long) night + 1L + rest);
		writeScore(scoreboard, state, OBJECTIVE_LAST_VISIT, night);
		writeScore(scoreboard, state, OBJECTIVE_NEXT_NIGHT, nextAllowedNight);
		ObsessedKnocker.LOGGER.info("Natural Knocker visit started at night {} (next allowed night {})", night, nextAllowedNight);
	}

	// ------------------------------------------------------------------ near spawn

	private static KnockerEntity spawnNear(ServerLevel level, ServerPlayer player) {
		RandomSource random = level.getRandom();
		Vec3 view = player.getViewVector(1.0F);
		double flatLength = Math.sqrt(view.x * view.x + view.z * view.z);
		double lookX = 0.0;
		double lookZ = 0.0;
		if (flatLength > 1.0E-4) {
			lookX = view.x / flatLength;
			lookZ = view.z / flatLength;
		}
		// First try behind / beside the player (outside the view cone), then any angle.
		for (int i = 0; i < BACK_SIDE_CANDIDATES; i++) {
			KnockerEntity knocker = trySpawnCandidate(level, player, random, lookX, lookZ, true);
			if (knocker != null) {
				return knocker;
			}
		}
		for (int i = 0; i < FALLBACK_CANDIDATES; i++) {
			KnockerEntity knocker = trySpawnCandidate(level, player, random, lookX, lookZ, false);
			if (knocker != null) {
				return knocker;
			}
		}
		return null;
	}

	private static KnockerEntity trySpawnCandidate(ServerLevel level, ServerPlayer player, RandomSource random,
			double lookX, double lookZ, boolean requireBackSide) {
		double angle = random.nextDouble() * Math.PI * 2.0;
		if (requireBackSide) {
			boolean found = false;
			for (int attempt = 0; attempt < ANGLE_RETRIES; attempt++) {
				if (Math.cos(angle) * lookX + Math.sin(angle) * lookZ < VIEW_CONE_DOT_LIMIT) {
					found = true;
					break;
				}
				angle = random.nextDouble() * Math.PI * 2.0;
			}
			if (!found) {
				return null;
			}
		}
		double distance = SPAWN_MIN_DISTANCE + random.nextDouble() * (SPAWN_MAX_DISTANCE - SPAWN_MIN_DISTANCE);
		int x = Mth.floor(player.getX() + Math.cos(angle) * distance);
		int z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
		if (!level.isLoaded(new BlockPos(x, player.getBlockY(), z))) {
			return null;
		}
		Vec3 spot = KnockerUtil.findSurfaceSpot(level, x, z);
		if (spot == null) {
			return null;
		}
		if (Math.abs(spot.y - player.getY()) > SPAWN_MAX_VERTICAL) {
			return null;
		}
		BlockPos pos = BlockPos.containing(spot.x, spot.y, spot.z);
		BlockPos below = pos.below();
		if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
			return null;
		}
		return ModEntities.KNOCKER.spawn(level, pos, EntitySpawnReason.NATURAL);
	}

	// ------------------------------------------------------------------ scoreboard state

	private static int readScore(Scoreboard scoreboard, ScoreHolder holder, String objectiveName, int defaultValue) {
		Objective objective = scoreboard.getObjective(objectiveName);
		if (objective == null) {
			return defaultValue;
		}
		ReadOnlyScoreInfo info = scoreboard.getPlayerScoreInfo(holder, objective);
		return info == null ? defaultValue : info.value();
	}

	private static void writeScore(Scoreboard scoreboard, ScoreHolder holder, String objectiveName, int value) {
		Objective objective = scoreboard.getObjective(objectiveName);
		if (objective == null) {
			objective = scoreboard.addObjective(objectiveName, ObjectiveCriteria.DUMMY,
					Component.literal(objectiveName), ObjectiveCriteria.RenderType.INTEGER, false, null);
		}
		ScoreAccess access = scoreboard.getOrCreatePlayerScore(holder, objective);
		access.set(value);
	}
}
