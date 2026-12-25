package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.entity.KnockerMode;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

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
 *       steps between them and the player when the player talks to it again. It never hurts them.</li>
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
				for (ServerPlayer player : level.players()) {
					try {
						if (player == null || !player.isAlive() || player.isSpectator()) {
							continue;
						}
						PlayerState state = STATES.computeIfAbsent(player.getUUID(), id -> new PlayerState());
						state.lastSeenServerTick = now;
						tickContainer(player, level, state, now);
						tickSleep(player, level, state);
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

	private static void tickContainer(ServerPlayer player, ServerLevel level, PlayerState state, long now) {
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
		tryBehindMoment(player, level, state, now);
	}

	private static boolean isContainerMenu(AbstractContainerMenu menu) {
		return menu instanceof ChestMenu || menu instanceof AbstractFurnaceMenu || menu instanceof ShulkerBoxMenu
				|| menu instanceof HopperMenu;
	}

	private static void tryBehindMoment(ServerPlayer player, ServerLevel level, PlayerState state, long now) {
		if (player.isCreative()) {
			return;
		}
		if (state.lastBehindTick != NEVER && now - state.lastBehindTick < BEHIND_COOLDOWN_TICKS) {
			return;
		}
		KnockerEntity knocker = null;
		double best = 48.0 * 48.0;
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved()
				&& e.getMode() == KnockerMode.STALK && !KnockerVisitManager.isDayVisit(e)
				&& !e.hasActiveMood() && !e.isFrozen())) {
			double d = k.distanceToSqr(player);
			if (d <= best) {
				best = d;
				knocker = k;
			}
		}
		if (knocker != null) {
			// Only consume the cooldown when there was actually a Knocker around to do it.
			state.lastBehindTick = now;
			knocker.startBehindMoment(player);
		}
	}

	// ------------------------------------------------------------------ sleep watch

	private static void tickSleep(ServerPlayer player, ServerLevel level, PlayerState state) {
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
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved()
				&& e.getMode() == KnockerMode.STALK && !KnockerVisitManager.isDayVisit(e)
				&& !e.hasActiveMood() && !e.isConversing() && !e.isFrozen())) {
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
		// Talking to the same pet/villager while he is already jealous: step between them.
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
			for (ServerPlayer player : level.players()) {
				if (player == null || !player.isAlive() || player.isSpectator() || player.isCreative()) {
					continue;
				}
				if (!isInsideHouse(level, player)) {
					continue;
				}
				List<? extends KnockerEntity> knockers = level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved()
						&& e.getMode() == KnockerMode.STALK && !KnockerVisitManager.isDayVisit(e)
						&& !e.hasActiveMood() && !e.isConversing() && !e.isFrozen()
						&& e.distanceToSqr(player) <= TERRITORIAL_MAX_KNOCKER_DIST * TERRITORIAL_MAX_KNOCKER_DIST);
				for (KnockerEntity knocker : knockers) {
					LivingEntity mob = findTerritorialMob(level, player, knocker);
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

	private static LivingEntity findTerritorialMob(ServerLevel level, ServerPlayer player, KnockerEntity knocker) {
		LivingEntity best = null;
		double bestDist = TERRITORIAL_INDOOR_RADIUS * TERRITORIAL_INDOOR_RADIUS;
		List<Monster> mobs = level.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(TERRITORIAL_INDOOR_RADIUS),
				m -> m != knocker && m.isAlive() && !m.isRemoved() && isTerritorialIntruder(m));
		for (Monster mob : mobs) {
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
