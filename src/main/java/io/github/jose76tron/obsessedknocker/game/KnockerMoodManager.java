package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.config.KnockerConfig;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.entity.KnockerMode;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.HopperMenu;
import net.minecraft.world.inventory.ShulkerBoxMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side social / mood orchestration of the Knocker, ticked every 5 ticks from
 * {@link KnockerManager#onServerTick(MinecraftServer)}:
 *
 * <ul>
 *   <li><b>Behind you:</b> closing a chest, furnace or shulker box can make the Knocker appear
 *       right behind the player, breathing in silence. When the player turns around or moves,
 *       he vanishes and leaves a shy gift on the floor.</li>
 *   <li><b>Sleep watch:</b> on some nights, once the player is asleep, the Knocker enters the
 *       house (or peeks through a window) and watches them while they sleep.</li>
 *   <li><b>Jealousy:</b> petting a tamed animal or interacting with a villager can make the
 *       Knocker jealous: he stares, then shoves the animal/villager away from the player and
 *       steps between them and the player when the player talks to it again. It never hurts them.
 *       If the optional PatPat mod is installed, patting any other living creature or player can
 *       also trigger the same jealousy (PatPat is never required).</li>
 *   <li><b>Territorial defense:</b> if a zombie, skeleton, creeper, spider or enderman gets too
 *       close to the house while the player is inside, the Knocker may go kill it by himself.</li>
 * </ul>
 *
 * The per-Knocker routines live in {@link KnockerEntity}; this class only decides when they start.
 */
public final class KnockerMoodManager {
	/** Minimum server ticks between two "behind you" moments for the same player (2 min). */
	private static final int BEHIND_COOLDOWN_TICKS = 2400;
	/** Minimum server ticks between two territorial-defense episodes (60 s). */
	private static final int TERRITORIAL_COOLDOWN_TICKS = 1200;
	private static final double TERRITORIAL_CHANCE = 0.45;
	/** Hostile mobs this close to an indoor player count as approaching the house. */
	private static final double TERRITORIAL_INDOOR_RADIUS = 15.0;
	private static final double TERRITORIAL_MAX_KNOCKER_DIST = 40.0;
	private static final double TERRITORIAL_MAX_MOB_DIST = 40.0;
	/** Minimum server ticks between two jealousy rolls for the same player (12 s). */
	private static final int JEALOUS_INTERACT_COOLDOWN_TICKS = 240;
	private static final double JEALOUS_MAX_DIST = 32.0;
	// contact / space-control tunables
	private static final int BLOCK_COOLDOWN_TICKS = 2400;
	private static final int SWAP_COOLDOWN_TICKS = 1200;
	private static final int SHOVE_COOLDOWN_TICKS = 1800;
	private static final int OFFER_COOLDOWN_TICKS = 3000;
	private static final int CREEP_COOLDOWN_TICKS = 1200;
	private static final int SHADE_COOLDOWN_TICKS = 2400;
	private static final int OVERWHELM_COOLDOWN_TICKS = 1200;
	private static final int GIFT_RETURN_DELAY_TICKS = 200;
	private static final int GIFT_RETURN_STEP_TICKS = 60;
	/** The manager ticks every 5 ticks, so every "tick budget" in PlayerState advances in steps of 5. */
	private static final int SAMPLE_TICKS = 5;
	private static final long OFFLINE_STATE_TTL = 24000L;
	private static final long CLEANUP_INTERVAL = 1200L;
	private static final long NEVER = Long.MIN_VALUE;

	private static final class PlayerState {
		private boolean inContainer;
		private BlockPos containerPos;
		private long lastBehindTick = NEVER;
		private long lastJealousTick = NEVER;
		private long lastSleepNight = NEVER;
		private long lastSeenServerTick;
		// contact / attention bookkeeping
		private boolean hasLastPos;
		private double lastX;
		private double lastZ;
		private int stationaryTicks;
		private int movingTicks;
		private boolean prevCrouching;
		private boolean prevOnGround = true;
		private int calmTicks;
		private int weaponLookTicks;
		private long lastBlockTick = NEVER;
		private long lastSwapTick = NEVER;
		private long lastShoveTick = NEVER;
		private long lastOfferTick = NEVER;
		private long lastCreepTick = NEVER;
		private long lastShadeTick = NEVER;
		private long lastOverwhelmTick = NEVER;
		private UUID seenKnockerUuid;
		private Vec3 seenPlayerPos;
		private long seenTick = NEVER;
		// block spot scan cache (avoid rescanning 400+ blocks every 5 ticks while standing still)
		private long lastBlockScanTick = NEVER;
		private BlockPos lastBlockScanPos;
		private float lastBlockScanYaw;
		private Vec3 cachedBlockSpot;
		private boolean hasBlockSpotCache;
		// gift memory: a gift was thrown to the Knocker and a return gift is owed
		private int giftReturnTicks;
		private int pendingReturnGifts;
		private long lastGiftScanTick = NEVER;
	}

	private record SleepSpot(Vec3 pos, boolean windowPeek) {
	}

	private static final Map<UUID, PlayerState> STATES = new HashMap<>();
	private static long lastCleanupTick = -CLEANUP_INTERVAL;
	private static long lastTerritorialTick = NEVER;

	private KnockerMoodManager() {
	}

	/** Clears all transient state (server stopping / tests). */
	public static void clear() {
		STATES.clear();
		lastCleanupTick = -CLEANUP_INTERVAL;
		lastTerritorialTick = NEVER;
	}

	public static void clearPlayer(UUID uuid) {
		if (uuid != null) {
			STATES.remove(uuid);
		}
	}

	// ------------------------------------------------------------------ tick

	public static void tick(MinecraftServer server) {
		if (server == null) {
			return;
		}
		long now = server.getTickCount();
		cleanupIfNeeded(server, now);
		try {
			for (ServerLevel level : server.getAllLevels()) {
				// One Knocker lookup per level and tick: shared by every player and routine below.
				List<KnockerEntity> knockers = collectKnockers(level);
				for (ServerPlayer player : level.players()) {
					try {
						if (player == null || !player.isAlive() || player.isSpectator()) {
							continue;
						}
						PlayerState state = STATES.computeIfAbsent(player.getUUID(), id -> new PlayerState());
						state.lastSeenServerTick = now;
						tickContainer(player, level, state, now, knockers);
						tickMotionAndGestures(player, level, state, now, knockers);
						tickGifts(player, level, state, now, knockers);
						tickAttention(player, level, state, now, knockers);
						tickContact(player, level, state, now, knockers);
						tickSleep(player, level, state, knockers);
					} catch (Exception ignored) {
						// A player or level disappearing mid-tick must never break the server tick.
					}
				}
			}
		} catch (Exception ignored) {
		}
		if (now % 20 == 0) {
			try {
				tickTerritorial(server, now);
			} catch (Exception ignored) {
			}
		}
	}

	/** Snapshot of every alive Knocker in a level, fetched once per manager tick. */
	private static List<KnockerEntity> collectKnockers(ServerLevel level) {
		List<KnockerEntity> list = new ArrayList<>();
		list.addAll(level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved()));
		return list;
	}

	private static void cleanupIfNeeded(MinecraftServer server, long now) {
		if (lastCleanupTick <= now && now - lastCleanupTick < CLEANUP_INTERVAL) {
			return;
		}
		lastCleanupTick = now;
		try {
			Iterator<Map.Entry<UUID, PlayerState>> iterator = STATES.entrySet().iterator();
			while (iterator.hasNext()) {
				Map.Entry<UUID, PlayerState> entry = iterator.next();
				if (server.getPlayerList().getPlayer(entry.getKey()) == null
						&& now - entry.getValue().lastSeenServerTick > OFFLINE_STATE_TTL) {
					iterator.remove();
				}
			}
		} catch (Exception ignored) {
		}
	}

	// ------------------------------------------------------------------ "behind you" after closing a container

	private static void tickContainer(ServerPlayer player, ServerLevel level, PlayerState state, long now,
			List<KnockerEntity> knockers) {
		boolean container = isContainerMenu(player.containerMenu);
		if (container) {
			if (!state.inContainer) {
				state.inContainer = true;
				state.containerPos = player.blockPosition().immutable();
			}
			return;
		}
		if (!state.inContainer) {
			return;
		}
		state.inContainer = false;
		state.containerPos = null;
		tryBehindMoment(player, level, state, now, knockers);
	}

	private static boolean isContainerMenu(AbstractContainerMenu menu) {
		return menu instanceof ChestMenu || menu instanceof AbstractFurnaceMenu || menu instanceof ShulkerBoxMenu
				|| menu instanceof HopperMenu;
	}

	private static void tryBehindMoment(ServerPlayer player, ServerLevel level, PlayerState state, long now,
			List<KnockerEntity> knockers) {
		if (player.isCreative()) {
			return;
		}
		if (state.lastBehindTick != NEVER && now - state.lastBehindTick < BEHIND_COOLDOWN_TICKS) {
			return;
		}
		KnockerEntity knocker = nearestFreeKnocker(knockers, player, 48.0, false, true);
		if (knocker != null) {
			// Only consume the cooldown when there was actually a Knocker around to do it.
			state.lastBehindTick = now;
			knocker.startBehindMoment(player);
		}
	}

	/** Nearest Knocker in the cached list matching the free-Knocker rules (optionally excluding frozen ones). */
	private static KnockerEntity nearestFreeKnocker(List<KnockerEntity> knockers, ServerPlayer player, double radius,
			boolean excludeConversing, boolean excludeFrozen) {
		KnockerEntity best = null;
		double bestDist = radius * radius;
		for (KnockerEntity k : knockers) {
			if (!k.isAlive() || k.isRemoved() || k.getMode() != KnockerMode.STALK || KnockerVisitManager.isDayVisit(k)
					|| k.hasActiveMood() || (excludeConversing && k.isConversing()) || (excludeFrozen && k.isFrozen())) {
				continue;
			}
			double d = k.distanceToSqr(player);
			if (d <= bestDist) {
				bestDist = d;
				best = k;
			}
		}
		return best;
	}

	// ------------------------------------------------------------------ sleep watch

	private static void tickSleep(ServerPlayer player, ServerLevel level, PlayerState state, List<KnockerEntity> knockers) {
		if (!player.isSleeping()) {
			return;
		}
		long clock = KnockerUtil.absoluteTime(level);
		long night = Math.floorDiv(clock, 24000L);
		if (state.lastSleepNight == night) {
			return;
		}
		KnockerEntity knocker = null;
		double best = 96.0 * 96.0;
		for (KnockerEntity k : knockers) {
			if (!k.isAlive() || k.isRemoved() || k.getMode() != KnockerMode.STALK || KnockerVisitManager.isDayVisit(k)
					|| k.hasActiveMood() || k.isConversing() || k.isFrozen()) {
				continue;
			}
			double d = k.distanceToSqr(player);
			if (d <= best) {
				best = d;
				knocker = k;
			}
		}
		if (knocker == null) {
			return;
		}
		state.lastSleepNight = night;
		int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
		if (player.getRandom().nextDouble() >= KnockerEntity.sleepWatchChance(tier)) {
			return;
		}
		SleepSpot spot = findSleepWatchSpot(level, player);
		if (spot != null) {
			knocker.startSleepWatch(player, spot.pos(), spot.windowPeek());
		}
	}

	/**
	 * Finds where the Knocker watches the player sleep: inside the room near the bed when possible
	 * (free spot 2.4-4 blocks away with a clear line of sight), otherwise outside a nearby window.
	 */
	private static SleepSpot findSleepWatchSpot(ServerLevel level, ServerPlayer player) {
		BlockPos bed = player.getSleepingPos().orElse(player.blockPosition());
		Vec3 bedCenter = new Vec3(bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5);
		Vec3 playerEye = player.getEyePosition();

		Vec3 bestInside = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int ring = 0; ring < 3; ring++) {
			double radius = 2.4 + ring * 0.8;
			for (int i = 0; i < 16; i++) {
				double angle = Math.PI * 2.0 * i / 16.0;
				double x = bedCenter.x + Math.cos(angle) * radius;
				double z = bedCenter.z + Math.sin(angle) * radius;
				Vec3 spot = KnockerUtil.findSafeSpot(level, x, bed.getY(), z);
				BlockPos feet = BlockPos.containing(spot.x, spot.y, spot.z);
				if (!level.isLoaded(feet)) {
					continue;
				}
				double horizontal = horizontalDistance(spot, bedCenter);
				if (horizontal < 2.0 || horizontal > 4.3 || Math.abs(spot.y - bed.getY()) > 1.2) {
					continue;
				}
				if (spot.distanceToSqr(player.position()) < 1.7 * 1.7) {
					continue;
				}
				boolean roofed = !level.canSeeSky(feet);
				Vec3 eye = new Vec3(spot.x, spot.y + 1.75, spot.z);
				boolean sees = hasClearLineOfSight(level, eye, playerEye, player);
				double score = (sees ? 3.0 : 0.0) + (roofed ? 2.0 : 0.0) - Math.abs(horizontal - 2.8) * 0.4;
				if (score > bestScore) {
					bestScore = score;
					bestInside = spot;
				}
			}
		}
		if (bestInside != null && bestScore >= 3.0) {
			return new SleepSpot(bestInside, false);
		}

		// Peek through a window close to the bed.
		BlockPos glass = findNearestGlassTo(level, bed, 9);
		if (glass != null) {
			Vec3 glassCenter = KnockerActions.center(glass);
			double dx = glassCenter.x - bedCenter.x;
			double dz = glassCenter.z - bedCenter.z;
			double flat = Math.sqrt(dx * dx + dz * dz);
			if (flat < 0.2) {
				dx = glassCenter.x - player.getX();
				dz = glassCenter.z - player.getZ();
				flat = Math.sqrt(dx * dx + dz * dz);
			}
			if (flat < 0.2) {
				dx = 1.0;
				dz = 0.0;
				flat = 1.0;
			}
			double nx = dx / flat;
			double nz = dz / flat;
			for (double off : new double[]{1.35, 2.0, 2.6}) {
				Vec3 spot = KnockerUtil.findSafeSpot(level, glassCenter.x + nx * off, glass.getY() - 1.0,
						glassCenter.z + nz * off);
				if (horizontalDistance(spot, glassCenter) <= 3.0 && Math.abs(spot.y - (glass.getY() - 1.0)) <= 1.6
						&& spot.distanceToSqr(player.position()) > 1.5 * 1.5) {
					return new SleepSpot(spot, true);
				}
			}
		}
		if (bestInside != null) {
			return new SleepSpot(bestInside, false);
		}
		return null;
	}

	private static BlockPos findNearestGlassTo(ServerLevel level, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDist = (double) radius * radius;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -3, -radius), center.offset(radius, 3, radius))) {
			if (!level.isLoaded(pos) || !KnockerActions.isGlass(level.getBlockState(pos))) {
				continue;
			}
			double d = pos.distSqr(center);
			if (d <= bestDist) {
				bestDist = d;
				best = pos.immutable();
			}
		}
		return best;
	}

	private static boolean hasClearLineOfSight(ServerLevel level, Vec3 fromEye, Vec3 toEye, Entity context) {
		BlockHitResult hit = level.clip(new ClipContext(fromEye, toEye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, context));
		return hit.getType() == HitResult.Type.MISS;
	}

	private static double horizontalDistance(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	// ------------------------------------------------------------------ jealousy

	/**
	 * Called from the Fabric use/attack entity callbacks whenever a player right-clicks or hits an
	 * entity. Only tamed animals (pets) and villagers / wandering traders can cause jealousy.
	 */
	public static void onPlayerInteractEntity(ServerPlayer player, ServerLevel level, Entity target) {
		if (player == null || level == null || target == null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		if (!isJealousTarget(target)) {
			return;
		}
		tryStartJealousy(player, level, target);
	}

	/**
	 * Called by the optional PatPat compatibility mixin whenever a valid PatPat pat is handled on
	 * the server. Patting any other living creature (pets, animals, villagers, other players...)
	 * uses the same jealousy roll, cooldown and routines as petting/villager interaction.
	 * Patting the Knocker itself, or a creative/spectator player, never triggers jealousy.
	 */
	public static void onPlayerPatEntity(ServerPlayer player, ServerLevel level, Entity target) {
		if (!KnockerConfig.patpatJealousyEnabled()) {
			return;
		}
		if (player == null || level == null || target == null || !player.isAlive() || player.isSpectator()) {
			return;
		}
		if (!(target instanceof LivingEntity) || target == player || target instanceof KnockerEntity) {
			return;
		}
		if (target.level() != level || !target.isAlive() || target.isRemoved()) {
			return;
		}
		if (target instanceof ServerPlayer other && (other.isCreative() || other.isSpectator())) {
			return;
		}
		tryStartJealousy(player, level, target);
	}

	private static void tryStartJealousy(ServerPlayer player, ServerLevel level, Entity target) {
		// Talking to / patting the same pet, villager, mob or player while he is already jealous:
		// step between them.
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER,
				e -> e.isAlive() && !e.isRemoved() && e.isJealousOf(player, target))) {
			k.interposeJealousy(player, target);
			return;
		}
		MinecraftServer server = level.getServer();
		if (server == null) {
			return;
		}
		long now = server.getTickCount();
		PlayerState state = STATES.computeIfAbsent(player.getUUID(), id -> new PlayerState());
		state.lastSeenServerTick = now;
		if (state.lastJealousTick != NEVER && now - state.lastJealousTick < JEALOUS_INTERACT_COOLDOWN_TICKS) {
			return;
		}
		state.lastJealousTick = now;
		int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
		if (player.getRandom().nextDouble() >= KnockerEntity.jealousChance(tier)) {
			return;
		}
		KnockerEntity knocker = null;
		double best = JEALOUS_MAX_DIST * JEALOUS_MAX_DIST;
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved()
				&& e.isCommandable() && !e.isFollowingPlayer(player) && !e.isFrozen() && !e.isConversing())) {
			double d = k.distanceToSqr(player);
			if (d <= best) {
				best = d;
				knocker = k;
			}
		}
		if (knocker != null) {
			knocker.startJealousy(player, target);
		}
	}

	private static boolean isJealousTarget(Entity target) {
		if (target instanceof TamableAnimal tamable) {
			return tamable.isTame();
		}
		if (target instanceof AbstractHorse horse) {
			return horse.isTamed();
		}
		return target instanceof AbstractVillager;
	}

	// ------------------------------------------------------------------ territorial defense

	private static void tickTerritorial(MinecraftServer server, long now) {
		if (lastTerritorialTick != NEVER && now - lastTerritorialTick < TERRITORIAL_COOLDOWN_TICKS) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			// One Knocker lookup per level, and only once an indoor player actually needs it; the
			// candidates are then reused for every other indoor player in the same level.
			List<KnockerEntity> candidates = null;
			for (ServerPlayer player : level.players()) {
				if (player == null || !player.isAlive() || player.isSpectator() || player.isCreative()) {
					continue;
				}
				if (!isInsideHouse(level, player)) {
					continue;
				}
				if (candidates == null) {
					candidates = new ArrayList<>();
					for (KnockerEntity k : collectKnockers(level)) {
						if (k.getMode() == KnockerMode.STALK && !KnockerVisitManager.isDayVisit(k) && !k.hasActiveMood()
								&& !k.isConversing() && !k.isFrozen()) {
							candidates.add(k);
						}
					}
					if (candidates.isEmpty()) {
						break;
					}
				}
				// Monster scan is shared by every Knocker candidate for this player, and only fetched on demand.
				List<Monster> mobs = null;
				for (KnockerEntity knocker : candidates) {
					if (!knocker.isAlive() || knocker.isRemoved() || knocker.hasActiveMood() || knocker.isFrozen()
							|| knocker.distanceToSqr(player) > TERRITORIAL_MAX_KNOCKER_DIST * TERRITORIAL_MAX_KNOCKER_DIST) {
						continue;
					}
					if (mobs == null) {
						mobs = level.getEntitiesOfClass(Monster.class,
								player.getBoundingBox().inflate(TERRITORIAL_INDOOR_RADIUS),
								m -> m.isAlive() && !m.isRemoved() && isTerritorialIntruder(m));
					}
					LivingEntity mob = findTerritorialMob(mobs, player, knocker);
					if (mob == null) {
						continue;
					}
					if (player.getRandom().nextDouble() >= TERRITORIAL_CHANCE) {
						continue;
					}
					knocker.startTerritorial(player, mob);
					if (knocker.isTerritorial()) {
						lastTerritorialTick = now;
						ObsessedKnocker.LOGGER.info("Territorial defense: Knocker is going after {} near {}",
								mob.getName().getString(), player.getScoreboardName());
						return;
					}
				}
			}
		}
	}

	private static boolean isInsideHouse(ServerLevel level, ServerPlayer player) {
		BlockPos pos = player.blockPosition();
		if (!level.isLoaded(pos)) {
			return false;
		}
		if (!level.canSeeSky(pos)) {
			return true;
		}
		// Tolerates porches / thin roofs: a solid roof 3-5 blocks above also counts as indoors.
		for (int dy = 3; dy <= 5; dy++) {
			BlockPos above = pos.above(dy);
			if (level.isLoaded(above) && level.getBlockState(above).isSolid()) {
				return true;
			}
		}
		return false;
	}

	private static LivingEntity findTerritorialMob(List<Monster> mobs, ServerPlayer player, KnockerEntity knocker) {
		LivingEntity best = null;
		double bestDist = TERRITORIAL_INDOOR_RADIUS * TERRITORIAL_INDOOR_RADIUS;
		for (Monster mob : mobs) {
			if (mob == knocker || !mob.isAlive() || mob.isRemoved()) {
				continue;
			}
			double d = mob.distanceToSqr(player);
			if (d <= bestDist && knocker.distanceToSqr(mob) <= TERRITORIAL_MAX_MOB_DIST * TERRITORIAL_MAX_MOB_DIST) {
				bestDist = d;
				best = mob;
			}
		}
		return best;
	}

	private static boolean isTerritorialIntruder(Monster mob) {
		return mob instanceof Zombie || mob instanceof AbstractSkeleton || mob instanceof Creeper
				|| mob instanceof Spider || mob instanceof Enderman;
	}

	// ------------------------------------------------------------------ contact / space control / gestures

	private static boolean cooldownReady(long last, long now, int cooldown) {
		return last == NEVER || now - last >= cooldown;
	}

	private static boolean isContainerOpen(ServerPlayer player) {
		return isContainerMenu(player.containerMenu);
	}

	private static boolean isSolid(ServerLevel level, BlockPos pos) {
		return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** Nearest Knocker (from the per-tick cached list) that is stalking, not busy, not frozen and (optionally) not conversing. */
	private static KnockerEntity findFreeKnocker(List<KnockerEntity> knockers, ServerPlayer player, double radius,
			boolean excludeConversing) {
		return nearestFreeKnocker(knockers, player, radius, excludeConversing, true);
	}

	/**
	 * Same result as {@code !k.isLookingAtMe(player) && k.playerLookingDot(player) < 0.35}, but the cheap
	 * dot check goes first so the line-of-sight logic is only reached when the dot condition holds.
	 */
	private static boolean isLookingAwayFrom(KnockerEntity k, ServerPlayer player) {
		return k.playerLookingDot(player) < 0.35 && !k.isLookingAtMe(player);
	}

	/**
	 * Cached blocking-spot lookup: the 9x5x9 block scan only runs when the player changes block/rotation or
	 * every second, instead of four times per second while standing still facing the same way.
	 */
	private static Vec3 cachedBlockingSpot(ServerPlayer player, ServerLevel level, PlayerState state, long now) {
		BlockPos pos = player.blockPosition();
		float yaw = player.getYRot();
		boolean cacheHit = state.hasBlockSpotCache && state.lastBlockScanPos != null && state.lastBlockScanPos.equals(pos)
				&& Math.abs(Mth.wrapDegrees(yaw - state.lastBlockScanYaw)) < 8.0F
				&& state.lastBlockScanTick != NEVER && now - state.lastBlockScanTick < 20;
		if (cacheHit) {
			return state.cachedBlockSpot;
		}
		Vec3 spot = findBlockingSpot(player, level);
		state.hasBlockSpotCache = true;
		state.lastBlockScanPos = pos.immutable();
		state.lastBlockScanYaw = yaw;
		state.lastBlockScanTick = now;
		state.cachedBlockSpot = spot;
		return spot;
	}

	private static void tickMotionAndGestures(ServerPlayer player, ServerLevel level, PlayerState state, long now,
			List<KnockerEntity> knockers) {
		boolean first = !state.hasLastPos;
		double dx = state.hasLastPos ? player.getX() - state.lastX : 0.0;
		double dz = state.hasLastPos ? player.getZ() - state.lastZ : 0.0;
		double moved = Math.sqrt(dx * dx + dz * dz);
		state.lastX = player.getX();
		state.lastZ = player.getZ();
		state.hasLastPos = true;
		boolean stationary = moved < 0.035 && !player.isSleeping() && !player.isPassenger();
		if (stationary) {
			state.stationaryTicks += SAMPLE_TICKS;
			state.movingTicks = 0;
		} else {
			state.stationaryTicks = 0;
			if (player.onGround() && moved >= 0.05 && moved < 1.5 && !player.isSleeping() && !player.isPassenger()) {
				state.movingTicks += SAMPLE_TICKS;
			} else {
				state.movingTicks = 0;
			}
		}
		boolean crouching = player.isCrouching();
		boolean onGround = player.onGround();
		boolean crouchStart = crouching && !state.prevCrouching;
		boolean jumpStart = state.prevOnGround && !onGround && !player.isInWater() && !player.isFallFlying() && !player.isPassenger();
		state.prevCrouching = crouching;
		state.prevOnGround = onGround;

		if (!first && !player.isCreative() && (crouchStart || jumpStart)) {
			// Gesture reactions only when the Knocker can actually see the player (and is free to react).
			List<KnockerEntity> visible = new ArrayList<>();
			for (KnockerEntity k : knockers) {
				if (!k.isAlive() || k.isRemoved() || k.getMode() != KnockerMode.STALK || k.hasActiveMood()
						|| k.isConversing() || k.isInvisible() || k.distanceToSqr(player) > 22.0 * 22.0) {
					continue;
				}
				if (k.distanceToSqr(player) <= 6.0 * 6.0 || player.hasLineOfSight(k)) {
					visible.add(k);
				}
			}
			if (!visible.isEmpty()) {
				visible.sort((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player)));
				int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
				for (KnockerEntity k : visible) {
					if (crouchStart) {
						if (player.getRandom().nextDouble() < KnockerEntity.sneakImitateChance(tier)) {
							k.startSneakImitation();
							break;
						}
					} else if (jumpStart) {
						k.startHeadTilt();
						break;
					}
				}
			}
		}
	}

	// ---- calm / polite reward and "overwhelmed" / spite punishments ----

	private static void tickAttention(ServerPlayer player, ServerLevel level, PlayerState state, long now,
			List<KnockerEntity> knockers) {
		if (player.isCreative()) {
			return;
		}
		KnockerEntity looked = null;
		double best = 24.0 * 24.0;
		for (KnockerEntity k : knockers) {
			if (!k.isAlive() || k.isRemoved() || k.getMode() != KnockerMode.STALK) {
				continue;
			}
			double d = k.distanceToSqr(player);
			if (d > best) {
				continue;
			}
			// isLookingAtMe tests the crosshair clip before the line-of-sight raycast.
			if (k.isLookingAtMe(player)) {
				best = d;
				looked = k;
			}
		}
		int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
		if (looked != null) {
			if (state.seenKnockerUuid == null || !state.seenKnockerUuid.equals(looked.getUUID())) {
				state.calmTicks = 0;
				state.weaponLookTicks = 0;
			}
			state.seenKnockerUuid = looked.getUUID();
			state.seenPlayerPos = player.position();
			state.seenTick = now;
			boolean still = state.stationaryTicks >= SAMPLE_TICKS;
			if (still && KnockerEntity.isSheathed(player)) {
				// Calm, respectful attention: still, no weapon drawn, letting himself be seen.
				state.calmTicks += SAMPLE_TICKS;
				state.weaponLookTicks = 0;
				if (state.calmTicks >= 30 && !looked.hasActiveMood() && !looked.isConversing()
						&& !KnockerVisitManager.isDayVisit(looked)) {
					looked.startPolite(player);
					state.calmTicks = 0;
				}
			} else if (KnockerEntity.holdsWeapon(player)) {
				// Aggressive / overwhelming attention: staring with a sword or axe in hand.
				state.calmTicks = 0;
				state.weaponLookTicks += SAMPLE_TICKS;
				boolean canReact = looked.isPolite()
						|| (looked.getMode() == KnockerMode.STALK && !looked.hasActiveMood() && !KnockerVisitManager.isDayVisit(looked));
				if (state.weaponLookTicks >= 35 && canReact
						&& cooldownReady(state.lastOverwhelmTick, now, OVERWHELM_COOLDOWN_TICKS)) {
					state.lastOverwhelmTick = now;
					state.weaponLookTicks = 0;
					looked.startOverwhelmed(player);
					state.seenKnockerUuid = null;
				}
			} else {
				state.calmTicks = 0;
				state.weaponLookTicks = 0;
			}
		} else {
			state.calmTicks = 0;
			state.weaponLookTicks = 0;
		}

		// Punishment for turning your back: after a sighting, running away or locking yourself behind walls.
		if (state.seenKnockerUuid != null && state.seenTick != NEVER && now - state.seenTick <= 100) {
			KnockerEntity target = null;
			for (KnockerEntity k : knockers) {
				if (k.isAlive() && !k.isRemoved() && k.getUUID().equals(state.seenKnockerUuid)) {
					target = k;
					break;
				}
			}
			if (target == null) {
				state.seenKnockerUuid = null;
			} else if (!KnockerVisitManager.isDayVisit(target) && target.getMode() == KnockerMode.STALK) {
				double movedFromSeen = state.seenPlayerPos == null ? 0.0 : Math.sqrt(player.distanceToSqr(state.seenPlayerPos));
				// Neither fleeing nor hiding can trigger without moving >1.5 blocks from where he was seen.
				boolean ranAway = false;
				boolean hidAway = false;
				if (movedFromSeen > 1.5) {
					ranAway = movedFromSeen > 4.0 && !target.isLookingAtMe(player);
					hidAway = !player.hasLineOfSight(target) && now - state.seenTick >= 5;
				}
				if ((ranAway || hidAway) && (target.isPolite() || target.isCreeping() || !target.hasActiveMood())) {
					state.seenKnockerUuid = null;
					state.calmTicks = 0;
					state.weaponLookTicks = 0;
					target.startSpite(player);
					return;
				}
			}
		}
	}

	// ---- blocking, swap, shoulder shove, offer, creep, close shadowing ----

	private static void tickContact(ServerPlayer player, ServerLevel level, PlayerState state, long now,
			List<KnockerEntity> knockers) {
		if (player.isCreative() || player.isSleeping() || knockers.isEmpty()) {
			return;
		}
		int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
		boolean containerOpen = isContainerOpen(player);

		// 1) Blocking the doorway / narrow corridor the player is facing.
		if (cooldownReady(state.lastBlockTick, now, BLOCK_COOLDOWN_TICKS)) {
			KnockerEntity k = findFreeKnocker(knockers, player, 32.0, true);
			if (k != null && player.getRandom().nextDouble() < KnockerEntity.blockChance(tier)) {
				Vec3 spot = cachedBlockingSpot(player, level, state, now);
				if (spot != null) {
					k.startBlocking(player, spot);
					if (k.isBlocking()) {
						state.lastBlockTick = now;
						return;
					}
				}
			}
		}

		// 2) Face-to-face off-hand swap in a blink.
		if (!player.getOffhandItem().isEmpty() && cooldownReady(state.lastSwapTick, now, SWAP_COOLDOWN_TICKS)) {
			KnockerEntity k = null;
			double best = 4.5 * 4.5;
			for (KnockerEntity e : knockers) {
				if (!e.isAlive() || e.isRemoved() || e.getMode() != KnockerMode.STALK || e.hasActiveMood()
						|| KnockerVisitManager.isDayVisit(e)) {
					continue;
				}
				double d = e.distanceToSqr(player);
				if (d > best || d > 4.5 * 4.5) {
					continue;
				}
				// Cheap facing/distance checks before the line-of-sight raycast.
				if (!e.isFacingPlayer(player) || !player.hasLineOfSight(e)) {
					continue;
				}
				best = d;
				k = e;
			}
			if (k != null && player.getRandom().nextDouble() < KnockerEntity.swapChance(tier)) {
				state.lastSwapTick = now;
				k.swapOffhand(player);
			}
		}

		// 3) Shoulder shove: a creeping Knocker that reached the player's back, or one already close behind.
		if (cooldownReady(state.lastShoveTick, now, SHOVE_COOLDOWN_TICKS)
				&& (state.stationaryTicks >= 25 || containerOpen)) {
			for (KnockerEntity e : knockers) {
				if (!e.isAlive() || e.isRemoved() || !e.isCreeping() || e.distanceToSqr(player) > 4.2 * 4.2) {
					continue;
				}
				if (!isLookingAwayFrom(e, player)) {
					continue;
				}
				if (player.getRandom().nextDouble() < KnockerEntity.shoveChance(tier)) {
					e.startShoulderShove(player);
					if (e.isShoving()) {
						state.lastShoveTick = now;
						return;
					}
				}
			}
		}
		if (cooldownReady(state.lastShoveTick, now, SHOVE_COOLDOWN_TICKS)
				&& (state.stationaryTicks >= 40 || containerOpen)) {
			KnockerEntity k = findFreeKnocker(knockers, player, 6.5, true);
			if (k != null && isLookingAwayFrom(k, player)
					&& player.getRandom().nextDouble() < KnockerEntity.shoveChance(tier)) {
				k.startShoulderShove(player);
				if (k.isShoving()) {
					state.lastShoveTick = now;
					return;
				}
			}
		}

		// 4) Slow "forced exchange": stops in front of the player holding an item out.
		if (state.stationaryTicks >= 60 && !containerOpen && cooldownReady(state.lastOfferTick, now, OFFER_COOLDOWN_TICKS)) {
			KnockerEntity k = findFreeKnocker(knockers, player, 40.0, true);
			if (k != null && k.getMainHandItem().isEmpty()) {
				double d = k.distanceTo(player);
				if (d >= 6.5 && d <= 40.0 && isLookingAwayFrom(k, player)
						&& player.getRandom().nextDouble() < KnockerEntity.offerChance(tier)) {
					k.startOffer(player);
					if (k.isOffering()) {
						state.lastOfferTick = now;
						return;
					}
				}
			}
		}

		// 5) Creeping closer when ignored while standing still (or busy with a container).
		if ((state.stationaryTicks >= 100 || containerOpen) && cooldownReady(state.lastCreepTick, now, CREEP_COOLDOWN_TICKS)) {
			KnockerEntity k = findFreeKnocker(knockers, player, 24.0, true);
			if (k != null) {
				double d = k.distanceTo(player);
				if (d >= 6.5 && isLookingAwayFrom(k, player)
						&& player.getRandom().nextDouble() < KnockerEntity.creepChance(tier)) {
					k.startCreeping(player);
					if (k.isCreeping()) {
						state.lastCreepTick = now;
						return;
					}
				}
			}
		}

		// 6) Walking around: glued one block behind the player's back.
		if (state.movingTicks >= 15 && cooldownReady(state.lastShadeTick, now, SHADE_COOLDOWN_TICKS)) {
			KnockerEntity k = findFreeKnocker(knockers, player, 40.0, true);
			if (k != null && isLookingAwayFrom(k, player)
					&& player.getRandom().nextDouble() < KnockerEntity.shadeChance(tier)) {
				k.startShade(player);
				if (k.isShading()) {
					state.lastShadeTick = now;
				}
			}
		}
	}

	/** Spot right in front of the player: the door frame they face, or a narrow corridor ahead. */
	private static Vec3 findBlockingSpot(ServerPlayer player, ServerLevel level) {
		Vec3 view = player.getViewVector(1.0F);
		double vx = view.x;
		double vz = view.z;
		double vflat = Math.sqrt(vx * vx + vz * vz);
		if (vflat < 1.0E-4) {
			vx = 0.0;
			vz = 1.0;
			vflat = 1.0;
		}
		vx /= vflat;
		vz /= vflat;
		// 1) A door within 3.5 blocks, roughly in front of the player.
		BlockPos center = player.blockPosition();
		BlockPos bestDoor = null;
		double bestScore = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-4, -2, -4), center.offset(4, 2, 4))) {
			if (!(level.getBlockState(pos).getBlock() instanceof DoorBlock)) {
				continue;
			}
			Vec3 c = KnockerActions.center(pos);
			double dx = c.x - player.getX();
			double dz = c.z - player.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist > 3.5 || dist < 0.6) {
				continue;
			}
			double dot = (dx * vx + dz * vz) / dist;
			if (dot < 0.25) {
				continue;
			}
			double score = dist - dot;
			if (score < bestScore) {
				bestScore = score;
				bestDoor = pos.immutable();
			}
		}
		if (bestDoor != null) {
			Vec3 c = KnockerActions.center(bestDoor);
			double dx = c.x - player.getX();
			double dz = c.z - player.getZ();
			double dist = Math.sqrt(dx * dx + dz * dz);
			double step = Math.min(dist - 0.35, 1.9);
			if (step < 0.9) {
				step = Math.min(dist * 0.6, 0.9);
			}
			double x = player.getX() + dx / dist * step;
			double z = player.getZ() + dz / dist * step;
			Vec3 spot = KnockerUtil.findSafeSpot(level, x, player.getY(), z);
			if (horizontalDistance(spot, new Vec3(x, player.getY(), z)) <= 1.8) {
				return spot;
			}
		}
		// 2) A narrow, straight corridor the player is facing.
		boolean alongX = Math.abs(vx) >= Math.abs(vz);
		int sign = alongX ? (vx >= 0.0 ? 1 : -1) : (vz >= 0.0 ? 1 : -1);
		BlockPos feet = player.blockPosition();
		boolean walls;
		BlockPos ahead1;
		BlockPos ahead2;
		Vec3 rawAhead;
		if (alongX) {
			walls = isSolid(level, feet.offset(0, 0, -1)) && isSolid(level, feet.offset(0, 0, 1))
					&& isSolid(level, feet.offset(0, 1, -1)) && isSolid(level, feet.offset(0, 1, 1));
			ahead1 = feet.offset(sign, 0, 0);
			ahead2 = feet.offset(sign * 2, 0, 0);
			rawAhead = new Vec3(player.getX() + sign * 2.0, player.getY(), player.getZ());
		} else {
			walls = isSolid(level, feet.offset(-1, 0, 0)) && isSolid(level, feet.offset(1, 0, 0))
					&& isSolid(level, feet.offset(-1, 1, 0)) && isSolid(level, feet.offset(1, 1, 0));
			ahead1 = feet.offset(0, 0, sign);
			ahead2 = feet.offset(0, 0, sign * 2);
			rawAhead = new Vec3(player.getX(), player.getY(), player.getZ() + sign * 2.0);
		}
		if (walls && KnockerUtil.isFree(level, ahead1) && KnockerUtil.isFree(level, ahead2)) {
			Vec3 spot = KnockerUtil.findSafeSpot(level, rawAhead.x, rawAhead.y, rawAhead.z);
			if (horizontalDistance(spot, rawAhead) <= 1.8) {
				return spot;
			}
		}
		return null;
	}

	// ---- gifts: throwing an item to the Knocker makes him remember and return a gift ----

	private static void tickGifts(ServerPlayer player, ServerLevel level, PlayerState state, long now,
			List<KnockerEntity> knockers) {
		if (player.isCreative()) {
			return;
		}
		// Return gift pending: delivered once a Knocker is near the player again. While none is near it
		// retries on the next sample instead of getting stuck at zero.
		if (state.pendingReturnGifts > 0) {
			state.giftReturnTicks = Math.max(0, state.giftReturnTicks - SAMPLE_TICKS);
			if (state.giftReturnTicks <= 0) {
				KnockerEntity near = null;
				double best = 24.0 * 24.0;
				for (KnockerEntity k : knockers) {
					if (!k.isAlive() || k.isRemoved() || KnockerVisitManager.isDayVisit(k)) {
						continue;
					}
					double d = k.distanceToSqr(player);
					if (d <= best) {
						best = d;
						near = k;
					}
				}
				if (near != null) {
					int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
					ItemStack gift = rollReturnGift(player.getRandom(), state.pendingReturnGifts);
					String giftName = gift.getCount() + "x " + gift.getHoverName().getString();
					KnockerManager.giveItem(player, gift);
					KnockerUtil.playSound(level, near, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.6F, 1.15F, 10.0);
					BondManager.addBond(player, 1);
					BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.giftReturn"), tier, 4);
					state.pendingReturnGifts--;
					state.giftReturnTicks = state.pendingReturnGifts > 0 ? GIFT_RETURN_STEP_TICKS : 0;
					ObsessedKnocker.LOGGER.info("Gift return to {}: {} ({} still pending)", player.getScoreboardName(), giftName,
							state.pendingReturnGifts);
				}
			}
		}
		if (knockers.isEmpty()) {
			return;
		}
		// New gifts: at most one scan every 10 ticks, and only when a free Knocker is within 10 blocks.
		if (state.lastGiftScanTick != NEVER && now - state.lastGiftScanTick < 10) {
			return;
		}
		List<KnockerEntity> receivers = new ArrayList<>();
		for (KnockerEntity k : knockers) {
			if (!k.isAlive() || k.isRemoved() || k.getMode() != KnockerMode.STALK || KnockerVisitManager.isDayVisit(k)
					|| k.hasActiveMood() || k.distanceToSqr(player) > 10.0 * 10.0) {
				continue;
			}
			receivers.add(k);
		}
		if (receivers.isEmpty()) {
			// No item scan and no throttle stamp: as soon as a Knocker is in range we check immediately.
			return;
		}
		state.lastGiftScanTick = now;
		// Items thrown by the player (thrower set) or brand-new unclaimed drops next to them (some drop paths
		// do not stamp the thrower, so fresh items near the player are treated as gifts too).
		List<ItemEntity> thrown = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(9.0),
				it -> it.isAlive() && !it.isRemoved() && !it.getItem().isEmpty()
						&& (it.getOwner() == player || (it.getOwner() == null && it.tickCount <= 20)));
		if (thrown.isEmpty()) {
			return;
		}
		thrown.sort((a, b) -> Double.compare(a.distanceToSqr(player), b.distanceToSqr(player)));
		for (ItemEntity item : thrown) {
			KnockerEntity receiver = null;
			double best = 6.0 * 6.0;
			for (KnockerEntity k : receivers) {
				if (!k.isAlive() || k.isRemoved() || k.distanceToSqr(item) > best) {
					continue;
				}
				best = k.distanceToSqr(item);
				receiver = k;
			}
			if (receiver == null) {
				continue;
			}
			ItemStack gifted = item.getItem().copy();
			item.discard();
			state.pendingReturnGifts = Math.min(3, state.pendingReturnGifts + 1);
			if (state.giftReturnTicks <= 0) {
				state.giftReturnTicks = GIFT_RETURN_DELAY_TICKS;
			}
			int tier = Math.max(0, Math.min(3, BondManager.getTier(player)));
			BondManager.addBond(player, 2);
			KnockerUtil.playSound(level, receiver, SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.8F, 0.8F, 8.0);
			BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.giftAccepted"), tier, 4);
			ObsessedKnocker.LOGGER.info("Gift received from {}: {}x {} (return gift due in {} ticks)", player.getScoreboardName(),
					gifted.getCount(), gifted.getHoverName().getString(), state.giftReturnTicks);
			break;
		}
	}

	/** Small gift the Knocker makes back from random items after the player threw him one. */
	private static ItemStack rollReturnGift(RandomSource random, int pending) {
		Item[] pool = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.OXEYE_DAISY, Items.FEATHER, Items.COAL,
				Items.APPLE, Items.BREAD, Items.COOKIE, Items.HONEYCOMB, Items.GOLD_NUGGET, Items.AMETHYST_SHARD,
				Items.RABBIT_FOOT, Items.BONE, Items.STRING, Items.SWEET_BERRIES, Items.GLOW_BERRIES,
				Items.NAUTILUS_SHELL, Items.PRISMARINE_SHARD, Items.INK_SAC};
		Item item = pool[random.nextInt(pool.length)];
		int count = 1 + random.nextInt(Math.min(3, Math.max(1, pending)));
		return new ItemStack(item, count);
	}

	// ------------------------------------------------------------------ gifts

	/** Small shy gift left behind after the "behind you" moment; rarer items with higher bond. */
	public static ItemStack rollShyGift(RandomSource random, int tier) {
		int t = Math.max(0, Math.min(3, tier));
		double rareChance = 0.10 + 0.12 * t;
		if (random.nextDouble() < rareChance) {
			Item[] rare = {Items.DIAMOND, Items.EMERALD, Items.AMETHYST_SHARD, Items.GOLDEN_APPLE, Items.ENDER_PEARL,
					Items.RABBIT_FOOT, Items.NAUTILUS_SHELL, Items.ECHO_SHARD, Items.GLOW_INK_SAC, Items.PRISMARINE_CRYSTALS,
					Items.HEART_OF_THE_SEA};
			return new ItemStack(rare[random.nextInt(rare.length)]);
		}
		return switch (random.nextInt(10)) {
			case 0 -> new ItemStack(Items.POPPY);
			case 1 -> new ItemStack(Items.DANDELION);
			case 2 -> new ItemStack(Items.CORNFLOWER);
			case 3 -> new ItemStack(Items.OXEYE_DAISY);
			case 4 -> new ItemStack(Items.AZURE_BLUET);
			case 5 -> new ItemStack(Items.FEATHER, 1 + random.nextInt(2));
			case 6 -> new ItemStack(Items.COAL, 1 + random.nextInt(2));
			case 7 -> new ItemStack(Items.APPLE);
			case 8 -> new ItemStack(Items.SWEET_BERRIES, 2 + random.nextInt(3));
			default -> new ItemStack(Items.HONEYCOMB);
		};
	}

	/** Absurd / random item left on the doormat after the noon visit. */
	public static ItemStack rollNoonGift(RandomSource random) {
		Item[] pool = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.OXEYE_DAISY, Items.BLUE_ORCHID, Items.FEATHER,
				Items.COAL, Items.CHARCOAL, Items.EGG, Items.PUFFERFISH, Items.BONE, Items.STRING, Items.SLIME_BALL,
				Items.SPIDER_EYE, Items.FERMENTED_SPIDER_EYE, Items.POISONOUS_POTATO, Items.CHORUS_FRUIT, Items.RABBIT_FOOT,
				Items.NAUTILUS_SHELL, Items.GOLD_NUGGET, Items.PRISMARINE_SHARD, Items.AMETHYST_SHARD, Items.GLOW_INK_SAC,
				Items.ROTTEN_FLESH, Items.SWEET_BERRIES, Items.HONEYCOMB, Items.INK_SAC, Items.TURTLE_SCUTE};
		Item item = pool[random.nextInt(pool.length)];
		int count = 1;
		if (item == Items.FEATHER || item == Items.COAL || item == Items.CHARCOAL) {
			count = 1 + random.nextInt(3);
		} else if (item == Items.SWEET_BERRIES) {
			count = 2 + random.nextInt(2);
		}
		return new ItemStack(item, count);
	}
}
