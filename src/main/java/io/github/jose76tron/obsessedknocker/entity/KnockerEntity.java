package io.github.jose76tron.obsessedknocker.entity;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.game.KnockerActions;
import io.github.jose76tron.obsessedknocker.game.KnockerManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.menu.MenuService;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * The Knocker. Server-side behaviour is a best-effort Java port of knocker.json, main.js and the
 * mcfunction files shipped with the Bedrock addon.
 */
public class KnockerEntity extends Monster {
	public static final int VARIANT_DEFAULT = 0;
	public static final int VARIANT_ANGRY = 1;
	public static final int VARIANT_THEFT = 2;
	public static final int VARIANT_PYRO = 3;
	public static final int VARIANT_PSY = 4;
	public static final int VARIANT_INVISIBLE = 5;

	public static final int ANIM_NONE = 0;
	public static final int ANIM_KNOCK = 1;
	public static final int ANIM_CHEST = 2;

	/** First appearance of natural Knockers: 2 in-game days (48000 ticks). */
	public static final long FIRST_APPEARANCE_TICKS = 48000L;

	private static final EntityDataAccessor<Integer> DATA_VARIANT = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM_TICKS = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_FROZEN = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.BOOLEAN);

	private KnockerMode mode = KnockerMode.STALK;
	private int modeTicks;
	private int actionCooldown;
	private int giftCooldown = 900;
	private int threatCooldown;
	private int busyTicks;
	private int sleepTicks;
	private int stage;
	private int stageTicks;
	private int guardianTicks;
	private int farTicks;
	private int playActionsLeft;
	private int cachedTier;
	private BlockPos taskPos;
	private final List<ItemStack> carriedLoot = new ArrayList<>();
	private long lastRepositionTick = -10000L;
	private boolean freshNaturalSpawn;
	private boolean dropLootOnDeath = true;
	private int creepTicks;

	public KnockerEntity(EntityType<? extends Monster> entityType, Level level) {
		super(entityType, level);
		this.setPersistenceRequired();
		this.setCanPickUpLoot(true);
		this.xpReward = 0;
		PathNavigation navigation = this.getNavigation();
		navigation.setCanOpenDoors(true);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 200.0)
				.add(Attributes.MOVEMENT_SPEED, 0.24)
				.add(Attributes.FOLLOW_RANGE, 48.0)
				.add(Attributes.ATTACK_DAMAGE, 9.0)
				.add(Attributes.KNOCKBACK_RESISTANCE, 1.0)
				.add(Attributes.STEP_HEIGHT, 0.6);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_VARIANT, VARIANT_DEFAULT);
		builder.define(DATA_ANIM, ANIM_NONE);
		builder.define(DATA_ANIM_TICKS, 0);
		builder.define(DATA_FROZEN, false);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new KnockerGoals.KnockerMeleeGoal(this));
		this.goalSelector.addGoal(2, new KnockerGoals.KnockerOpenDoorGoal(this));
		this.goalSelector.addGoal(5, new KnockerGoals.KnockerStrollGoal(this, 1.0));
		this.goalSelector.addGoal(9, new net.minecraft.world.entity.ai.goal.LookAtPlayerGoal(this, Player.class, 75.0F, 0.006F));
		this.targetSelector.addGoal(1, new KnockerGoals.KnockerProtectTargetGoal(this));
	}

	// ------------------------------------------------------------------ synced state

	public int getVariant() {
		return this.entityData.get(DATA_VARIANT);
	}

	public void setVariant(int variant) {
		this.entityData.set(DATA_VARIANT, Math.max(0, Math.min(5, variant)));
	}

	public int getAnimId() {
		return this.entityData.get(DATA_ANIM);
	}

	public int getAnimTicks() {
		return this.entityData.get(DATA_ANIM_TICKS);
	}

	public void playAnim(int animId) {
		this.entityData.set(DATA_ANIM, animId);
		this.entityData.set(DATA_ANIM_TICKS, 0);
	}

	public boolean isFrozen() {
		return this.entityData.get(DATA_FROZEN);
	}

	public void setFrozen(boolean frozen) {
		if (this.entityData.get(DATA_FROZEN) != frozen) {
			this.entityData.set(DATA_FROZEN, frozen);
			if (frozen) {
				this.getNavigation().stop();
			}
		}
	}

	// ------------------------------------------------------------------ accessors used by helpers

	public KnockerMode getMode() {
		return mode;
	}

	public int getModeTicks() {
		return modeTicks;
	}

	public int getBusyTicks() {
		return busyTicks;
	}

	public void setBusyTicks(int ticks) {
		this.busyTicks = ticks;
	}

	public int getActionCooldown() {
		return actionCooldown;
	}

	public void setActivityCooldown(int ticks) {
		this.actionCooldown = ticks;
	}

	public int getGiftCooldown() {
		return giftCooldown;
	}

	public void setGiftCooldown(int ticks) {
		this.giftCooldown = ticks;
	}

	public int getThreatCooldown() {
		return threatCooldown;
	}

	public void setThreatCooldown(int ticks) {
		this.threatCooldown = ticks;
	}

	public BlockPos getTaskPos() {
		return taskPos;
	}

	public List<ItemStack> getCarriedLoot() {
		return carriedLoot;
	}

	public long getLastRepositionTick() {
		return lastRepositionTick;
	}

	public void setLastRepositionTick(long tick) {
		this.lastRepositionTick = tick;
	}

	public int getCachedTier() {
		return cachedTier;
	}

	public boolean isSleepingDuringDay() {
		return mode == KnockerMode.SLEEP;
	}

	public boolean isAggressive() {
		return mode == KnockerMode.RUSH;
	}

	public boolean isProtectingPlayer() {
		return mode == KnockerMode.GUARDIAN || (mode == KnockerMode.STALK && cachedTier >= 3);
	}

	public boolean canFight() {
		if (isFrozen() || mode == KnockerMode.SLEEP) {
			return false;
		}
		if (mode == KnockerMode.RUSH || mode == KnockerMode.GUARDIAN) {
			return true;
		}
		return mode == KnockerMode.STALK && cachedTier >= 3 && getTarget() instanceof Enemy;
	}

	public boolean canOpenDoorsNow() {
		return mode == KnockerMode.RUSH || mode == KnockerMode.GUARDIAN || mode == KnockerMode.THIEF || mode == KnockerMode.PLAY
				|| (mode == KnockerMode.STALK && cachedTier >= 2);
	}

	public boolean canWander() {
		return mode == KnockerMode.STALK && !isFrozen() && getTarget() == null && busyTicks <= 0;
	}

	public boolean isPacifist(ServerPlayer player) {
		return player != null && player.entityTags().contains("k_pacifist");
	}

	public ServerPlayer getNearestPlayer(double radius) {
		if (!(this.level() instanceof ServerLevel level)) {
			return null;
		}
		return KnockerManager.nearestPlayer(level, this, radius);
	}

	@Override
	public void addAdditionalSaveData(net.minecraft.world.level.storage.ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putString("KnockerMode", mode.name());
		output.putInt("KnockerVariant", getVariant());
	}

	@Override
	public void readAdditionalSaveData(net.minecraft.world.level.storage.ValueInput input) {
		super.readAdditionalSaveData(input);
		input.getString("KnockerMode").ifPresent(name -> {
			try {
				this.mode = KnockerMode.valueOf(name);
			} catch (IllegalArgumentException ignored) {
				this.mode = KnockerMode.STALK;
			}
		});
		this.setVariant(input.getIntOr("KnockerVariant", VARIANT_DEFAULT));
		if (this.mode == KnockerMode.SLEEP) {
			this.mode = KnockerMode.STALK;
		}
	}

	// ------------------------------------------------------------------ spawn & interaction

	@Override
	public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
			EntitySpawnReason reason, SpawnGroupData spawnGroupData) {
		SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnGroupData);
		this.setPersistenceRequired();
		this.setCanPickUpLoot(true);
		switch (reason) {
			case NATURAL, PATROL -> this.freshNaturalSpawn = true;
			case CHUNK_GENERATION, STRUCTURE, SPAWNER, TRIAL_SPAWNER, JOCKEY, REINFORCEMENT, BREEDING, LOAD, DIMENSION_TRAVEL, TRIGGERED -> {
				// Existing/loaded entities stay as they are; structure or spawner Knockers count as natural ones.
				this.freshNaturalSpawn = reason == EntitySpawnReason.STRUCTURE || reason == EntitySpawnReason.SPAWNER;
			}
			default -> this.addTag("bypass");
		}
		return data;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
			MenuService.openMenu(serverPlayer, 1);
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}

	// ------------------------------------------------------------------ damage rules (damage_sensor)

	private boolean isBlockedDamage(DamageSource source) {
		if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)
				|| source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_DROWNING)
				|| source.is(DamageTypeTags.IS_LIGHTNING)) {
			return true;
		}
		String msg = source.getMsgId();
		return msg.equals("inWall") || msg.equals("magic") || msg.equals("indirectMagic") || msg.equals("wither") || msg.equals("thorns");
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (isBlockedDamage(source)) {
			return false;
		}
		boolean result = super.hurtServer(level, source, amount);
		if (result) {
			Entity attacker = source.getEntity();
			if (attacker instanceof ServerPlayer player) {
				onPlayerHit(player);
			} else if (attacker instanceof net.minecraft.world.entity.Mob mob && mob != this && mode == KnockerMode.GUARDIAN) {
				this.setTarget(mob);
			}
		}
		return result;
	}

	private void onPlayerHit(ServerPlayer player) {
		int roll = 1 + this.random.nextInt(13);
		switch (roll) {
			case 2 -> this.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 2, false, false));
			case 4 -> this.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 160, 2, false, false));
			case 5 -> this.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 1, false, false));
			case 6 -> repositionBehind(player, 2.5);
			case 7, 8, 9, 10 -> {
				// "sneak": ducks away for a moment
				this.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 3, false, false));
			}
			default -> {
			}
		}
		int tier = BondManager.getTier(player);
		if (tier < 3) {
			BondManager.addBond(player, -8);
		}
		if (!isPacifist(player) && !player.isCreative() && !player.isSpectator() && mode != KnockerMode.RUSH && mode != KnockerMode.GUARDIAN) {
			startRush(player, false);
		}
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return ModSounds.KNOCKER_BREATH;
	}

	@Override
	public int getAmbientSoundInterval() {
		return 560;
	}

	@Override
	protected float getSoundVolume() {
		return 0.7F;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return ModSounds.KNOCKER_HIT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return ModSounds.KNOCKER_DEATH;
	}

	@Override
	public boolean fireImmune() {
		return true;
	}

	@Override
	public boolean canBreatheUnderwater() {
		return true;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public boolean requiresCustomPersistence() {
		return true;
	}

	@Override
	public boolean canBeLeashed() {
		return false;
	}

	@Override
	public boolean shouldDropExperience() {
		return false;
	}

	@Override
	public boolean wantsToPickUp(ServerLevel level, ItemStack stack) {
		return true;
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
		super.dropCustomDeathLoot(level, source, recentlyHit);
		if (dropLootOnDeath) {
			for (ItemStack stack : carriedLoot) {
				if (!stack.isEmpty()) {
					net.minecraft.world.entity.item.ItemEntity item = new net.minecraft.world.entity.item.ItemEntity(level, getX(), getY() + 0.5, getZ(), stack.copy());
					item.setDefaultPickUpDelay();
					level.addFreshEntity(item);
				}
			}
			carriedLoot.clear();
		}
	}

	// ------------------------------------------------------------------ mode switching

	public void enterMode(KnockerMode newMode) {
		this.mode = newMode;
		this.modeTicks = 0;
		this.stage = 0;
		this.stageTicks = 0;
		this.farTicks = 0;
		this.getNavigation().stop();
		if (newMode == KnockerMode.STALK || newMode == KnockerMode.PLAY || newMode == KnockerMode.THIEF || newMode == KnockerMode.SLEEP) {
			this.setTarget(null);
		}
		switch (newMode) {
			case RUSH -> setVariant(VARIANT_ANGRY);
			case THIEF -> setVariant(VARIANT_THEFT);
			case SLEEP -> {
				setVariant(VARIANT_INVISIBLE);
				setInvisible(true);
				setSilent(true);
				sleepTicks = 0;
				taskPos = null;
			}
			default -> setVariant(VARIANT_DEFAULT);
		}
		if (newMode != KnockerMode.SLEEP && isInvisible()) {
			setInvisible(false);
			setSilent(false);
		}
	}

	public void startRush(net.minecraft.world.entity.LivingEntity target, boolean provoked) {
		if (mode == KnockerMode.GUARDIAN || mode == KnockerMode.SLEEP) {
			return;
		}
		if (target instanceof ServerPlayer p && (isPacifist(p) || p.isCreative() || p.isSpectator())) {
			return;
		}
		enterMode(KnockerMode.RUSH);
		this.setTarget(target);
		this.busyTicks = 0;
		this.getNavigation().moveTo(target, 2.0);
		if (target instanceof ServerPlayer p) {
			int tier = BondManager.getTier(p);
			if (!provoked) {
				if (tier < 3) {
					BondManager.addBond(p, -5);
				}
				ModLanguage language = KnockerLang.of(p);
				String line = Translations.pick(language, tier >= 2 ? "lines.rush_hurt" : "lines.rush_angry");
				BondManager.say(p, line, tier);
			} else {
				ModLanguage language = KnockerLang.of(p);
				BondManager.say(p, Translations.pick(language, "lines.rush_angry"), tier);
			}
		}
		KnockerUtil.playSound((ServerLevel) this.level(), this, ModSounds.KNOCKER_SCARE, SoundSource.HOSTILE, 1.0F, 0.8F, 24.0);
	}

	public void calmDown() {
		this.setTarget(null);
		enterMode(KnockerMode.STALK);
		this.actionCooldown = 80;
	}

	public void enterGuardian(int ticks) {
		enterMode(KnockerMode.GUARDIAN);
		this.guardianTicks = ticks;
		this.setTarget(null);
	}

	public void repositionBehind(ServerPlayer player, double dist) {
		Vec3 view = player.getViewVector(1.0F);
		double flat = Math.sqrt(view.x * view.x + view.z * view.z);
		if (flat < 1.0E-4) {
			flat = 1.0;
		}
		double backX = -view.x / flat;
		double backZ = -view.z / flat;
		double spread = (this.random.nextDouble() - 0.5) * 0.7;
		double x = player.getX() + backX * dist - backZ * spread * dist;
		double z = player.getZ() + backZ * dist + backX * spread * dist;
		if (this.level() instanceof ServerLevel level) {
			Vec3 spot = KnockerUtil.findSafeSpot(level, x, player.getY(), z);
			KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition());
		}
	}

	// ------------------------------------------------------------------ ticking

	@Override
	public void tick() {
		super.tick();
		if (this.level().isClientSide()) {
			return;
		}
		ServerLevel level = (ServerLevel) this.level();

		// synced animation timer
		int anim = getAnimId();
		if (anim != ANIM_NONE) {
			int ticks = getAnimTicks() + 1;
			int max = anim == ANIM_KNOCK ? 40 : 80;
			if (ticks >= max) {
				this.entityData.set(DATA_ANIM, ANIM_NONE);
				this.entityData.set(DATA_ANIM_TICKS, 0);
			} else {
				this.entityData.set(DATA_ANIM_TICKS, ticks);
			}
		}

		if (freshNaturalSpawn) {
			freshNaturalSpawn = false;
			boolean allowed = KnockerUtil.absoluteTime(level) >= FIRST_APPEARANCE_TICKS && !KnockerManager.otherNaturalKnockerExists(this);
			if (!allowed) {
				discardSilently();
				return;
			}
			KnockerUtil.playSound(level, getX(), getY(), getZ(), ModSounds.KNOCKER_SPAWN, SoundSource.HOSTILE, 1.0F, 1.0F, 64.0);
		}

		if (busyTicks > 0) {
			busyTicks--;
		}
		if (actionCooldown > 0) {
			actionCooldown--;
		}
		if (giftCooldown > 0) {
			giftCooldown--;
		}
		if (threatCooldown > 0) {
			threatCooldown--;
		}

		// cache nearest player's bond tier (used by goals and "Obsessed" protection)
		if (modeTicks % 10 == 0 || mode == KnockerMode.STALK) {
			ServerPlayer nearest = getNearestPlayer(48.0);
			cachedTier = nearest != null ? BondManager.getTier(nearest) : 0;
		}

		// daytime: vanish until night
		if (KnockerUtil.isDaytime(level) && mode != KnockerMode.SLEEP && mode != KnockerMode.RUSH && mode != KnockerMode.GUARDIAN) {
			enterMode(KnockerMode.SLEEP);
		}

		modeTicks++;
		switch (mode) {
			case SLEEP -> tickSleep(level);
			case STALK -> tickStalk(level);
			case PLAY -> tickPlay(level);
			case THIEF -> tickThief(level);
			case RUSH -> tickRush(level);
			case GUARDIAN -> tickGuardian(level);
		}
	}

	private void discardSilently() {
		this.dropLootOnDeath = false;
		this.discard();
	}

	private void tickSleep(ServerLevel level) {
		if (!KnockerUtil.isDaytime(level)) {
			// night came back before the 300 ticks ran out: wake up
			setInvisible(false);
			setSilent(false);
			enterMode(KnockerMode.STALK);
			return;
		}
		sleepTicks++;
		if (taskPos != null && !(level.getBlockState(taskPos).getBlock() instanceof BedBlock)) {
			taskPos = null;
		}
		if (taskPos == null && sleepTicks <= 120 && sleepTicks % 20 == 0) {
			taskPos = KnockerActions.findNearestBed(level, blockPosition(), 24, 8);
		}
		if (taskPos != null) {
			double d2 = distanceToSqr(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5);
			if (d2 > 3.0 && sleepTicks % 20 == 0) {
				getNavigation().moveTo(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5, 2.2);
			} else if (d2 <= 3.0) {
				getNavigation().stop();
			}
		}
		if (sleepTicks >= 300) {
			// event "despawn": the Knocker is gone for the day
			discardSilently();
		}
	}

	private void tickStalk(ServerLevel level) {
		if (isFrozen()) {
			getNavigation().stop();
			Vec3 delta = getDeltaMovement();
			setDeltaMovement(0.0, delta.y, 0.0);
			return;
		}
		// let the melee goal handle Obsessed protection fights
		if (getTarget() != null && getTarget().isAlive() && mode == KnockerMode.STALK && cachedTier >= 3 && getTarget() instanceof Enemy) {
			return;
		}
		ServerPlayer nearest = getNearestPlayer(48.0);
		if (nearest == null) {
			// nobody nearby: occasionally break an unattended window (the "window roll 6" of the leave event)
			if (busyTicks <= 0 && actionCooldown <= 0 && this.random.nextInt(70) == 0) {
				BlockPos glass = KnockerActions.findNearbyGlass(level, blockPosition(), 4);
				if (glass != null) {
					KnockerActions.knockWindow(this, level, glass, null);
				}
			}
			return;
		}
		double dist = distanceTo(nearest);
		int tier = BondManager.getTier(nearest);

		// gifts for Familiar / Obsessed
		if (tier >= 2 && giftCooldown <= 0 && dist <= 14.0 && busyTicks <= 0 && actionCooldown <= 0 && this.random.nextInt(140) == 0) {
			KnockerActions.tryGiveGift(this, level, nearest);
			giftCooldown = 2200 + this.random.nextInt(900);
		}

		// provocation: Watched / Familiar Knockers lash out when the player lets them get too close
		if ((tier == 1 || tier == 2) && busyTicks <= 0 && modeTicks > 30 && !isPacifist(nearest) && !nearest.isCreative() && !nearest.isSpectator()) {
			double chance = dist <= 2.0 ? 0.046 : dist <= 3.0 ? 0.012 : dist <= 4.0 ? 0.004 : 0.0;
			if (chance > 0.0 && this.random.nextDouble() < chance) {
				startRush(nearest, true);
				return;
			}
		}

		if (busyTicks > 0) {
			return;
		}

		if (actionCooldown <= 0) {
			BlockPos glass = KnockerActions.findNearbyGlass(level, blockPosition(), 4);
			BlockPos door = KnockerActions.findNearbyDoor(level, blockPosition(), 4);
			if (glass != null) {
				KnockerActions.knockWindow(this, level, glass, nearest);
				return;
			}
			if (door != null && nearest.distanceToSqr(this) < 20.0 * 20.0) {
				KnockerActions.knockDoor(this, level, door, nearest);
				return;
			}
			if (this.random.nextInt(50) == 0) {
				// Thief: only at Stranger / Watched while nobody is nearby (window roll 6 & psy roll 1..62)
				if (tier <= 1 && dist > 40.0 && !hasPlayerWithin(level, 48.0)) {
					BlockPos chest = KnockerActions.findChest(this, level, 24);
					if (chest != null) {
						taskPos = chest;
						enterMode(KnockerMode.THIEF);
						return;
					}
				}
				if (this.random.nextBoolean()) {
					BlockPos play = KnockerActions.findPlayTarget(this, level, 10);
					if (play != null) {
						taskPos = play;
						playActionsLeft = 1 + this.random.nextInt(3);
						enterMode(KnockerMode.PLAY);
						return;
					}
				}
			}
		}

		// stalking movement: keep the distance range of the current bond tier
		if (modeTicks % 10 == 0 || getNavigation().isDone()) {
			double desiredMin;
			double desiredMax;
			double speed;
			switch (tier) {
				case 0 -> {
					desiredMin = 20.0;
					desiredMax = 32.0;
					speed = 0.75;
				}
				case 1 -> {
					desiredMin = 12.0;
					desiredMax = 20.0;
					speed = 0.9;
				}
				case 2 -> {
					desiredMin = 6.0;
					desiredMax = 12.0;
					speed = 1.0;
				}
				default -> {
					desiredMin = 3.0;
					desiredMax = 7.0;
					speed = 1.1;
				}
			}
			if (dist > desiredMax) {
				getNavigation().moveTo(nearest, speed);
			} else if (dist < desiredMin) {
				Vec3 away = position().subtract(nearest.position());
				if (away.lengthSqr() > 1.0E-4) {
					away = away.normalize().scale(6.0);
					getNavigation().moveTo(getX() + away.x, getY(), getZ() + away.z, speed);
				}
			} else if (this.random.nextInt(4) == 0) {
				getNavigation().moveTo(nearest, speed * 0.8);
			}
		}
	}

	private boolean hasPlayerWithin(ServerLevel level, double radius) {
		for (ServerPlayer p : level.players()) {
			if (!p.isSpectator() && p.distanceToSqr(this) <= radius * radius) {
				return true;
			}
		}
		return false;
	}

	private void tickPlay(ServerLevel level) {
		if (busyTicks > 0) {
			return;
		}
		if (taskPos == null || !KnockerActions.isPlayable(level.getBlockState(taskPos))) {
			enterMode(KnockerMode.STALK);
			actionCooldown = 80;
			return;
		}
		double d2 = distanceToSqr(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5);
		if (d2 <= 6.25 || modeTicks > 260) {
			if (d2 > 36.0) {
				// too far away to interact
				enterMode(KnockerMode.STALK);
				return;
			}
			KnockerUtil.face(this, KnockerActions.center(taskPos));
			ServerPlayer nearest = getNearestPlayer(48.0);
			playAnim(ANIM_CHEST);
			boolean performed = KnockerActions.performPlayAction(this, level, taskPos, nearest);
			busyTicks = 78;
			if (performed && nearest != null) {
				BondManager.addBond(nearest, 1);
			}
			playActionsLeft--;
			actionCooldown = 40;
			if (playActionsLeft <= 0 || !performed) {
				enterMode(KnockerMode.STALK);
				actionCooldown = 140;
				busyTicks = 60;
			} else {
				BlockPos next = KnockerActions.findPlayTarget(this, level, 12);
				if (next == null || next.equals(taskPos)) {
					enterMode(KnockerMode.STALK);
					busyTicks = 60;
				} else {
					taskPos = next;
				}
			}
		} else if (modeTicks % 20 == 0) {
			getNavigation().moveTo(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5, 1.1);
		}
	}

	private void tickThief(ServerLevel level) {
		if (stage == 0) {
			if (taskPos == null || !(level.getBlockEntity(taskPos) instanceof net.minecraft.world.Container)) {
				enterMode(KnockerMode.STALK);
				actionCooldown = 100;
				return;
			}
			double d2 = distanceToSqr(taskPos.getX() + 0.5, taskPos.getY() + 0.5, taskPos.getZ() + 0.5);
			if (d2 <= 10.0 || modeTicks > 300) {
				KnockerUtil.face(this, KnockerActions.center(taskPos));
				playAnim(ANIM_CHEST);
				KnockerUtil.playSound(level, this, SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 1.0F, 1.0F, 25.0);
				stage = 1;
				stageTicks = 0;
			} else if (modeTicks % 20 == 0) {
				getNavigation().moveTo(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5, 1.1);
			}
		} else if (stage == 1) {
			stageTicks++;
			if (stageTicks >= 40) {
				List<ItemStack> stolen = KnockerActions.stealFromChest(this, level, taskPos);
				carriedLoot.addAll(stolen);
				KnockerUtil.playSound(level, this, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 1.0F, 1.0F, 25.0);
				ServerPlayer nearest = getNearestPlayer(64.0);
				KnockerActions.thiefChatter(this, nearest, !stolen.isEmpty(), false);
				busyTicks = 50;
				stage = 2;
				stageTicks = 0;
			}
		} else if (stage == 2) {
			stageTicks++;
			if (stageTicks < 50) {
				return;
			}
			if (carriedLoot.isEmpty()) {
				enterMode(KnockerMode.STALK);
				actionCooldown = 200;
				return;
			}
			// pick a hiding spot 18-30 blocks away from the nearest player
			BlockPos deposit = null;
			ServerPlayer nearest = getNearestPlayer(64.0);
			if (nearest != null) {
				double angle = this.random.nextDouble() * Math.PI * 2.0;
				double dist = 18.0 + this.random.nextDouble() * 12.0;
				int x = Mth.floor(nearest.getX() + Math.cos(angle) * dist);
				int z = Mth.floor(nearest.getZ() + Math.sin(angle) * dist);
				Vec3 spot = KnockerUtil.findSurfaceSpot(level, x, z);
				if (spot != null) {
					deposit = BlockPos.containing(spot.x, spot.y, spot.z);
				}
			}
			if (deposit == null) {
				Vec3 spot = KnockerUtil.findSafeSpot(level, getX(), getY(), getZ());
				deposit = BlockPos.containing(spot.x, spot.y, spot.z);
			}
			taskPos = deposit;
			stage = 3;
			stageTicks = 0;
		} else {
			stageTicks++;
			double d2 = distanceToSqr(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5);
			if (d2 <= 4.0 || stageTicks > 300) {
				boolean placed = KnockerActions.placeStolenChest(this, level, taskPos);
				ServerPlayer nearest = getNearestPlayer(64.0);
				KnockerActions.thiefChatter(this, nearest, placed, true);
				enterMode(KnockerMode.STALK);
				actionCooldown = 200;
				busyTicks = 40;
			} else if (stageTicks % 20 == 0) {
				getNavigation().moveTo(taskPos.getX() + 0.5, taskPos.getY(), taskPos.getZ() + 0.5, 1.15);
			}
		}
		if (modeTicks > 900) {
			enterMode(KnockerMode.STALK);
			actionCooldown = 100;
		}
	}

	private void tickRush(ServerLevel level) {
		net.minecraft.world.entity.LivingEntity target = getTarget();
		if (target == null || !target.isAlive() || target.level() != level
				|| (target instanceof ServerPlayer p && (p.isCreative() || p.isSpectator() || p.isSpectator()))) {
			net.minecraft.world.entity.LivingEntity next = KnockerManager.nearestAttackablePlayer(level, this, 24.0);
			if (next == null) {
				calmDown();
				return;
			}
			setTarget(next);
			target = next;
		}
		double dist = distanceTo(target);
		if (dist > 48.0) {
			farTicks++;
			if (farTicks > 100) {
				calmDown();
				return;
			}
		} else {
			farTicks = 0;
		}
		if (modeTicks > 1200) {
			calmDown();
			return;
		}
		if (getNavigation().isDone() && dist > 3.0 && modeTicks % 20 == 0) {
			getNavigation().moveTo(target, 2.0);
		}
	}

	private void tickGuardian(ServerLevel level) {
		if (guardianTicks > 0) {
			guardianTicks--;
		}
		if (guardianTicks <= 0) {
			calmDown();
			return;
		}
		net.minecraft.world.entity.LivingEntity target = getTarget();
		if (target == null || !target.isAlive()) {
			ServerPlayer owner = getNearestPlayer(40.0);
			if (owner != null && modeTicks % 20 == 0 && distanceToSqr(owner) > 16.0) {
				getNavigation().moveTo(owner, 1.2);
			}
		}
	}

	// ------------------------------------------------------------------ client-side helpers for StalkManager

	public boolean isLookingAtMe(ServerPlayer player) {
		if (player.level() != this.level() || distanceToSqr(player) > 40.0 * 40.0) {
			return false;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 view = player.getViewVector(1.0F);
		Vec3 end = eye.add(view.scale(40.0));
		net.minecraft.world.phys.EntityHitResult hit = net.minecraft.world.entity.projectile.ProjectileUtil.getEntityHitResult(
				player, eye, end, this.getBoundingBox().inflate(1.0), e -> e == this, 40.0);
		return hit != null;
	}

	public Holder<net.minecraft.world.effect.MobEffect> dummyEffect() {
		return MobEffects.DARKNESS;
	}
}
