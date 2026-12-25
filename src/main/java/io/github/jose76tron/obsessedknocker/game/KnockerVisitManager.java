package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.config.KnockerConfig;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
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
 * Natural visits are either nocturnal ({@link #beginNaturalVisit}) or daytime stalks
 * ({@link #beginDayVisit}, additionally tagged {@link #TAG_DAY_VISIT}). Natural Knockers have a
 * per-tick time budget, vanish at dawn (night visits) or dusk (day visits) or when they leave the
 * overworld, and are discarded silently (no loot, no death drops) when the visit ends.
 *
 * Planner state is persisted in the scoreboard under the fake holder {@code #knocker}:
 * night state {@code ok_last_night} (last night evaluated), {@code ok_last_visit} (night of the
 * last visit) and {@code ok_next_night} (first night allowed to roll again); day state
 * {@code ok_last_day} (last day evaluated), {@code ok_next_day} (first day allowed to roll again)
 * and {@code ok_day_stalk} (day of the last day stalk, which warns the following night).
 * Noon-visit state: {@code ok_last_noon_day} (last day evaluated), {@code ok_next_noon_day}
 * (first day allowed to roll again) and {@code ok_noon_day} (day of the last noon visit).
 */
public final class KnockerVisitManager {
	public static final String TAG_VISIT = "ok_visit";
	public static final String TAG_BYPASS = "bypass";
	public static final String TAG_DAY_VISIT = "ok_day_visit";

	private static final String STATE_HOLDER = "#knocker";
	private static final String OBJECTIVE_LAST_NIGHT = "ok_last_night";
	private static final String OBJECTIVE_LAST_VISIT = "ok_last_visit";
	private static final String OBJECTIVE_NEXT_NIGHT = "ok_next_night";
	private static final String OBJECTIVE_LAST_DAY = "ok_last_day";
	private static final String OBJECTIVE_NEXT_DAY = "ok_next_day";
	private static final String OBJECTIVE_DAY_STALK = "ok_day_stalk";
	private static final String OBJECTIVE_LAST_NOON_DAY = "ok_last_noon_day";
	private static final String OBJECTIVE_NEXT_NOON_DAY = "ok_next_noon_day";
	private static final String OBJECTIVE_NOON_DAY = "ok_noon_day";

	private static final int NIGHT_START_TOD = 13000;
	private static final int NIGHT_END_TOD = 23000;
	private static final long DAWN_START_TOD = 12000L;
	private static final long FIRST_NIGHT = 2L;
	private static final int DEFAULT_NEXT_ALLOWED_NIGHT = 2;
	private static final int DAY_START_TOD = 1000;
	private static final int DAY_END_TOD = 9000;
	private static final int DAY_VISIT_END_TOD = 12000;
	private static final long FIRST_DAY = 2L;
	private static final int DEFAULT_NEXT_ALLOWED_DAY = 2;
	private static final int NOON_START_TOD = 6000;
	private static final int NOON_END_TOD = 7200;
	private static final long FIRST_NOON_DAY = 1L;
	private static final int DEFAULT_NEXT_ALLOWED_NOON = 1;
	private static final int NOON_DOOR_RADIUS = 16;
	private static final long NOON_MAX_GAP_DAYS = 4L;

	private static final double SPAWN_MIN_DISTANCE = 44.0;
	private static final double SPAWN_MAX_DISTANCE = 64.0;
	private static final double SPAWN_MAX_VERTICAL = 32.0;
	private static final double VIEW_CONE_DOT_LIMIT = 0.10;
	private static final int BACK_SIDE_CANDIDATES = 16;
	private static final int FALLBACK_CANDIDATES = 8;
	private static final int ANGLE_RETRIES = 8;

	public enum VisitEndReason {
		TIME_BUDGET, DAWN, DUSK, SCARED, AI_FINISHED, LEFT_OVERWORLD, CALLED
	}

	private KnockerVisitManager() {
	}

	// ------------------------------------------------------------------ visit lifecycle

	/** A natural visit: alive, not removed, tagged ok_visit and not tagged bypass. */
	public static boolean isNaturalVisit(KnockerEntity k) {
		return k != null && k.isAlive() && !k.isRemoved()
				&& k.entityTags().contains(TAG_VISIT) && !k.entityTags().contains(TAG_BYPASS);
	}

	/** A daytime natural visit: natural visit additionally tagged ok_day_visit. */
	public static boolean isDayVisit(KnockerEntity k) {
		return isNaturalVisit(k) && k.entityTags().contains(TAG_DAY_VISIT);
	}

	/** A nocturnal natural visit: natural visit without the ok_day_visit tag. */
	public static boolean isNightVisit(KnockerEntity k) {
		return isNaturalVisit(k) && !k.entityTags().contains(TAG_DAY_VISIT);
	}

	/** Starts a nocturnal natural visit. */
	public static void beginNaturalVisit(KnockerEntity k, int visitTicks) {
		if (k == null) {
			return;
		}
		k.addTag(TAG_VISIT);
		k.removeTag(TAG_BYPASS);
		k.removeTag(TAG_DAY_VISIT);
		k.setVisitTicksRemaining(visitTicks);
	}

	/** Starts a daytime natural visit (day stalk). */
	public static void beginDayVisit(KnockerEntity k, int visitTicks) {
		if (k == null) {
			return;
		}
		k.addTag(TAG_VISIT);
		k.addTag(TAG_DAY_VISIT);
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
		if (isDayVisit(k)) {
			// Daytime visits end at dusk; the nocturnal dawn rule does not apply to them.
			if (tod < DAY_START_TOD || tod >= DAY_VISIT_END_TOD) {
				onVisitEnded(k, VisitEndReason.DUSK);
				return true;
			}
		} else if (tod >= NIGHT_END_TOD || tod < DAWN_START_TOD) {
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
	 * {@link VisitEndReason#CALLED} converts the visit into a bypass Knocker instead of discarding it.
	 */
	public static void onVisitEnded(KnockerEntity k, VisitEndReason reason) {
		if (k == null || reason == null) {
			return;
		}
		if (reason == VisitEndReason.CALLED) {
			onCalled(k);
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

	/**
	 * A named action (Find me / Help) claimed the visit: turn the natural visit into a bypass
	 * Knocker without discarding the entity, so the caller keeps full control of it.
	 */
	public static void onCalled(KnockerEntity k) {
		if (!isNaturalVisit(k)) {
			return;
		}
		long night = currentNight(k);
		ObsessedKnocker.LOGGER.info("Natural Knocker visit ended: CALLED at night {}", night);
		k.removeTag(TAG_VISIT);
		k.removeTag(TAG_DAY_VISIT);
		k.addTag(TAG_BYPASS);
		k.setVisitTicksRemaining(-1);
	}

	private static long currentNight(KnockerEntity k) {
		if (k.level() instanceof ServerLevel level && level.getServer() != null) {
			return Math.floorDiv(KnockerUtil.absoluteTime(level), 24000L);
		}
		return -1L;
	}

	// ------------------------------------------------------------------ planner

	/** Called every second (20 ticks) from {@code KnockerManager.onServerTick}. */
	public static void tickPlanner(MinecraftServer server) {
		if (server == null) {
			return;
		}
		// Night visits and day stalks follow allow_natural_spawn; the noon knock has its own switch.
		if (KnockerConfig.allowNaturalSpawn()) {
			tickNightPlanner(server);
			tickDayPlanner(server);
		}
		tickNoonPlanner(server);
	}

	private static void tickNightPlanner(MinecraftServer server) {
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
		int dayStalk = readScore(scoreboard, state, OBJECTIVE_DAY_STALK, -1);
		// A day stalk on this cycle warns the night: ignore the rest and roll with a higher chance.
		boolean warned = dayStalk == night;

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
		// A night warned by a day stalk ignores the rest.
		if (!warned && night < nextAllowed) {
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
		double chance = warned ? KnockerConfig.nightChanceAfterDayStalk() : KnockerConfig.spawnChancePerNight();
		if (random.nextDouble() >= chance) {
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
		ObsessedKnocker.LOGGER.info("Natural Knocker visit started at night {} (next allowed night {}){}",
				night, nextAllowedNight, warned ? " [day-stalk warning]" : "");
	}

	private static void tickDayPlanner(MinecraftServer server) {
		if (!KnockerConfig.dayStalkEnabled()) {
			return;
		}
		ServerLevel overworld = server.overworld();
		long clock = KnockerUtil.absoluteTime(overworld);
		long tod = Math.floorMod(clock, 24000L);
		if (tod < DAY_START_TOD || tod >= DAY_END_TOD) {
			return;
		}
		long dayL = Math.floorDiv(clock, 24000L);
		if (dayL < FIRST_DAY) {
			return;
		}
		int day = (int) Math.max(0L, Math.min((long) Integer.MAX_VALUE, dayL));

		Scoreboard scoreboard = server.getScoreboard();
		ScoreHolder state = ScoreHolder.forNameOnly(STATE_HOLDER);
		int lastEvalDay = readScore(scoreboard, state, OBJECTIVE_LAST_DAY, -1);
		int nextAllowedDay = readScore(scoreboard, state, OBJECTIVE_NEXT_DAY, DEFAULT_NEXT_ALLOWED_DAY);

		// Tolerate the world clock jumping backwards (e.g. /time set).
		long maxAllowed = (long) day + KnockerConfig.maxDayGapDays();
		if (nextAllowedDay > maxAllowed) {
			nextAllowedDay = (int) Math.min(Integer.MAX_VALUE, maxAllowed);
			writeScore(scoreboard, state, OBJECTIVE_NEXT_DAY, nextAllowedDay);
		}
		if (lastEvalDay > day) {
			lastEvalDay = -1;
		}

		// One evaluation per day; consume the day even if nobody is online or no stalk happens.
		if (lastEvalDay >= day) {
			return;
		}
		writeScore(scoreboard, state, OBJECTIVE_LAST_DAY, day);

		// Cooldown: minimum rest days plus the random extra days from the last day stalk.
		if (day < nextAllowedDay) {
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
		if (random.nextDouble() >= KnockerConfig.dayStalkChancePerDay()) {
			return;
		}

		ServerPlayer target = eligible.get(random.nextInt(eligible.size()));
		KnockerEntity knocker = spawnNear(overworld, target);
		if (knocker == null) {
			// Spawn failed: the day stays consumed, without an extra cooldown.
			return;
		}
		beginDayVisit(knocker, KnockerConfig.dayStalkDurationTicks());
		writeScore(scoreboard, state, OBJECTIVE_DAY_STALK, day);
		int rest = KnockerConfig.dayStalkMinDaysBetween()
				+ random.nextInt(KnockerConfig.dayStalkExtraRandomDays() + 1);
		int nextAllowedDayAfter = (int) Math.min(Integer.MAX_VALUE, (long) day + 1L + rest);
		writeScore(scoreboard, state, OBJECTIVE_NEXT_DAY, nextAllowedDayAfter);
		ObsessedKnocker.LOGGER.info("Natural Knocker day stalk started on day {} (next allowed day {})",
				day, nextAllowedDayAfter);
	}

	// ------------------------------------------------------------------ noon visit (three polite knocks + doormat gift)

	/**
	 * Once per day around noon (full sun), rolls whether a player near a door gets "the noon visit":
	 * three polite knocks on the door and, when nobody is there, a small absurd gift on the doormat.
	 * No Knocker entity is ever spawned for this event.
	 */
	private static void tickNoonPlanner(MinecraftServer server) {
		if (!KnockerConfig.noonKnockEnabled()) {
			return;
		}
		ServerLevel overworld = server.overworld();
		long clock = KnockerUtil.absoluteTime(overworld);
		long tod = Math.floorMod(clock, 24000L);
		if (tod < NOON_START_TOD || tod >= NOON_END_TOD) {
			return;
		}
		long dayL = Math.floorDiv(clock, 24000L);
		if (dayL < FIRST_NOON_DAY) {
			return;
		}
		int day = (int) Math.max(0L, Math.min((long) Integer.MAX_VALUE, dayL));

		Scoreboard scoreboard = server.getScoreboard();
		ScoreHolder state = ScoreHolder.forNameOnly(STATE_HOLDER);
		int lastEval = readScore(scoreboard, state, OBJECTIVE_LAST_NOON_DAY, -1);
		int nextAllowed = readScore(scoreboard, state, OBJECTIVE_NEXT_NOON_DAY, DEFAULT_NEXT_ALLOWED_NOON);

		// Tolerate the world clock jumping backwards (e.g. /time set).
		long maxAllowed = (long) day + NOON_MAX_GAP_DAYS;
		if (nextAllowed > maxAllowed) {
			nextAllowed = (int) Math.min(Integer.MAX_VALUE, maxAllowed);
			writeScore(scoreboard, state, OBJECTIVE_NEXT_NOON_DAY, nextAllowed);
		}
		if (lastEval > day) {
			lastEval = -1;
		}
		// One evaluation per day; consume the day even if nobody is eligible or no knock happens.
		if (lastEval >= day) {
			return;
		}
		writeScore(scoreboard, state, OBJECTIVE_LAST_NOON_DAY, day);
		if (day < nextAllowed) {
			return;
		}

		List<ServerPlayer> eligible = new ArrayList<>();
		for (ServerPlayer player : overworld.players()) {
			if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
				continue;
			}
			if (KnockerActions.findNearbyDoor(overworld, player.blockPosition(), NOON_DOOR_RADIUS) != null) {
				eligible.add(player);
			}
		}
		if (eligible.isEmpty()) {
			return;
		}
		RandomSource random = overworld.getRandom();
		if (random.nextDouble() >= KnockerConfig.noonKnockChancePerDay()) {
			return;
		}
		ServerPlayer target = eligible.get(random.nextInt(eligible.size()));
		BlockPos door = KnockerActions.findNearbyDoor(overworld, target.blockPosition(), NOON_DOOR_RADIUS);
		if (door == null) {
			return;
		}
		performNoonVisit(overworld, target, door);
		writeScore(scoreboard, state, OBJECTIVE_NOON_DAY, day);
		int rest = random.nextInt(3);
		int nextAllowedAfter = (int) Math.min(Integer.MAX_VALUE, (long) day + 1L + rest);
		writeScore(scoreboard, state, OBJECTIVE_NEXT_NOON_DAY, nextAllowedAfter);
		ObsessedKnocker.LOGGER.info("Noon visit: three polite knocks at the door of {} on day {} (next allowed day {})",
				target.getScoreboardName(), day, nextAllowedAfter);
	}

	private static void performNoonVisit(ServerLevel level, ServerPlayer player, BlockPos doorPos) {
		BlockPos door = doorPos;
		BlockState doorState = level.getBlockState(door);
		if (doorState.getBlock() instanceof DoorBlock && doorState.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
			door = door.below();
		}
		final BlockPos knockDoor = door.immutable();
		MinecraftServer server = level.getServer();
		if (server == null) {
			return;
		}
		long now = server.getTickCount();
		// Three polite knocks, 10 ticks apart.
		for (int i = 0; i < 3; i++) {
			int delay = 1 + i * 10;
			KnockerScheduler.run(now, delay, () -> {
				try {
					KnockerUtil.playSound(level, knockDoor.getX() + 0.5, knockDoor.getY() + 0.5, knockDoor.getZ() + 0.5,
							ModSounds.KNOCKER_KNOCK_POLITE, SoundSource.BLOCKS, 1.2F, 1.0F, 16.0);
				} catch (Exception ignored) {
				}
			});
		}
		// A small absurd gift is left on the doormat right after the third knock.
		KnockerScheduler.run(now, 24, () -> {
			try {
				BlockPos spot = findDoormatSpot(level, knockDoor, player);
				ItemStack stack = KnockerMoodManager.rollNoonGift(level.getRandom());
				ItemEntity item = new ItemEntity(level, spot.getX() + 0.5, spot.getY() + 0.2, spot.getZ() + 0.5, stack);
				item.setPickUpDelay(10);
				item.setDeltaMovement(0.0, 0.08, 0.0);
				level.addFreshEntity(item);
			} catch (Exception ignored) {
			}
		});
	}

	/** Free, ground-supported block next to the door (the "doormat"), avoiding the player's own feet. */
	private static BlockPos findDoormatSpot(ServerLevel level, BlockPos doorPos, ServerPlayer player) {
		BlockPos playerPos = player != null ? player.blockPosition() : null;
		BlockPos best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) {
					continue;
				}
				BlockPos feet = doorPos.offset(dx, 0, dz);
				if (!level.isLoaded(feet) || !KnockerUtil.isFree(level, feet)) {
					continue;
				}
				BlockPos below = feet.below();
				if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
					continue;
				}
				boolean straight = Math.abs(dx) + Math.abs(dz) == 1;
				double score = straight ? 2.0 : 1.0;
				if (playerPos != null && feet.equals(playerPos)) {
					score -= 3.0;
				}
				if (score > bestScore) {
					bestScore = score;
					best = feet.immutable();
				}
			}
		}
		if (best != null) {
			return best;
		}
		// Fallbacks: in front of the door, above the doorway, or the door block itself as last resort.
		BlockState state = level.getBlockState(doorPos);
		if (state.getBlock() instanceof DoorBlock) {
			BlockPos front = doorPos.relative(state.getValue(DoorBlock.FACING)).immutable();
			if (KnockerUtil.isFree(level, front)) {
				return front;
			}
		}
		BlockPos above = doorPos.above(2).immutable();
		if (KnockerUtil.isFree(level, above)) {
			return above;
		}
		return doorPos.immutable();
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
