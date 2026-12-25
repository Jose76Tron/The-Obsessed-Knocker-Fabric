package io.github.jose76tron.obsessedknocker.entity;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.config.KnockerConfig;
import io.github.jose76tron.obsessedknocker.game.KnockerActions;
import io.github.jose76tron.obsessedknocker.game.KnockerManager;
import io.github.jose76tron.obsessedknocker.game.KnockerMoodManager;
import io.github.jose76tron.obsessedknocker.game.KnockerVisitManager;
import io.github.jose76tron.obsessedknocker.game.StalkManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.menu.MenuService;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvent;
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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The Knocker. Server-side behaviour is a stealthy horror stalker:
 * it lurks at hidden anchors, freezes when observed, stares from afar and only
 * rarely jumpscares. RUSH and GUARDIAN are kept from the original addon port.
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

	/** Duration of a conversation (Find me / talk to him): 30 s. */
	public static final int CONVERSATION_TICKS = 600;

	// ---- stalker tunables (indexed by bond tier: 0 Stranger, 1 Watched, 2 Familiar, 3 Obsessed) ----
	private static final double[] BAND_MIN = {20.0, 16.0, 12.0, 9.0};
	private static final double[] BAND_MAX = {32.0, 26.0, 20.0, 15.0};
	private static final double[] FLEE_DIST = {12.0, 11.0, 9.0, 7.0};
	private static final int[] FREEZE_LIMIT_TICKS = {100, 90, 80, 70};
	private static final int[] RELOCATE_COOLDOWN_TICKS = {420, 360, 300, 240};

	private static final double FOCUS_RADIUS = 80.0;
	private static final double OBSERVATION_RANGE = 48.0;
	private static final double CLOSE_OBSERVATION_RANGE = 4.0;
	private static final int ANCHOR_SAMPLES = 28;
	private static final int ANCHOR_SEARCH_INTERVAL = 10;
	private static final int MAX_STALK_TELEPORTS_PER_VISIT = 10;
	private static final double FOCUS_DRIFT_LIMIT = 14.0;
	private static final int RELOCATE_MIN_UNSEEN_TICKS = 40;
	private static final double REENGAGE_MIN_DIST = 28.0;
	private static final double REENGAGE_MAX_DIST = 42.0;
	private static final double REENGAGE_CHANCE = 0.35;
	private static final int JUMPSCARE_MIN_MODE_TICKS = 1200;
	private static final double JUMPSCARE_DISTANCE = 2.4;
	private static final int JUMPSCARE_LINGER_TICKS = 20;
	private static final double JUMPSCARE_CHANCE = 0.05;
	private static final double VANISH_WHISTLE_RANGE = 16.0;

	// ---- daytime follower tunables (indexed by bond tier: 0 Stranger .. 3 Obsessed) ----
	private static final double[] DAY_FLEE_DIST = {14.0, 13.0, 12.0, 11.0};
	private static final int[] DAY_FREEZE_LIMIT_TICKS = {60, 55, 50, 45};
	private static final double DAY_FOLLOW_START = 26.0;
	private static final double DAY_FOLLOW_STOP = 19.0;
	private static final double DAY_FOLLOW_SPEED = 1.15;
	private static final double DAY_LOST_DISTANCE = 56.0;
	private static final int DAY_LOST_TICKS = 80;
	private static final int DAY_STUCK_TICKS = 100;
	private static final int DAY_MAX_CATCHUPS = 2;
	private static final int MAX_DAY_ESCAPES = 3;
	private static final double DAY_RELOCATE_MIN = 26.0;
	private static final double DAY_RELOCATE_MAX = 38.0;
	private static final double DAY_CATCHUP_MIN = 22.0;
	private static final double DAY_CATCHUP_MAX = 32.0;

	// ---- companion / mood / event tunables (indexed by bond tier: 0 Stranger .. 3 Obsessed) ----
	private static final double[] FOLLOW_CHANCE = {0.25, 0.55, 0.85, 1.0};
	private static final int[] FOLLOW_TICKS = {400, 1200, 3600, 7200};
	private static final double[] FOLLOW_STOP_DIST = {9.0, 6.0, 4.0, 3.0};
	private static final double FOLLOW_SPEED = 1.35;
	private static final double[] SING_REFUSE_CHANCE = {0.70, 0.35, 0.0, 0.0};
	private static final int SING_SHORT_TICKS = 152;
	private static final int SING_LONG_TICKS = 372;
	private static final double[] JEALOUS_CHANCE = {0.15, 0.30, 0.55, 1.0};
	private static final int[] JEALOUS_TICKS = {220, 300, 380, 460};
	private static final int INTERPOSE_TICKS = 70;
	private static final double[] OFFEND_CHANCE = {0.35, 0.60, 0.90, 1.0};
	private static final double[] SLEEP_WATCH_CHANCE = {0.30, 0.45, 0.60, 0.75};
	private static final int BEHIND_TICKS = 200;
	private static final int SLEEP_WATCH_TICKS = 400;
	private static final int OFFEND_WATCH_TICKS = 40;
	private static final int OFFEND_KNOCKS = 6;
	private static final int OFFEND_KNOCK_INTERVAL = 6;
	private static final int TERRITORIAL_TICKS = 500;

	// ---- physical contact / space control tunables (indexed by bond tier: 0 Stranger .. 3 Obsessed) ----
	private static final double[] BLOCK_CHANCE = {0.35, 0.55, 0.80, 1.0};
	private static final int[] BLOCK_QUIET_TICKS = {70, 60, 50, 40};
	private static final double[] SHOVE_CHANCE = {0.20, 0.40, 0.65, 1.0};
	private static final double[] SHADE_CHANCE = {0.25, 0.45, 0.65, 1.0};
	private static final double[] CREEP_CHANCE = {0.25, 0.45, 0.65, 1.0};
	private static final double[] OFFER_CHANCE = {0.20, 0.40, 0.60, 1.0};
	private static final double[] SWAP_CHANCE = {0.35, 0.55, 0.75, 1.0};
	private static final double[] SNEAK_IMITATE_CHANCE = {0.35, 0.50, 0.75, 1.0};
	private static final int BLOCK_TICKS = 220;
	private static final int SHOVE_TICKS = 16;
	private static final int SHADE_TICKS = 260;
	private static final int CREEP_TICKS = 320;
	private static final int OFFER_TICKS = 380;
	private static final double OFFER_STOP_DIST = 2.6;
	private static final int POLITE_TICKS = 320;
	private static final int SPITE_TICKS = 220;
	private static final int SPITE_KNOCK_PHASE = 80;
	private static final int HEAD_TILT_TICKS = 24;
	private static final int SNEAK_IMITATE_TICKS = 60;

	private static final EntityDataAccessor<Integer> DATA_VARIANT = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_ANIM_TICKS = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_FROZEN = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.BOOLEAN);
	/** Synced to clients: 0 = not a natural visit, 1 = natural night visit, 2 = natural day visit. */
	private static final EntityDataAccessor<Integer> DATA_VISIT_KIND = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);
	/** Synced head-tilt intensity (0..20) shown when reacting to the player jumping nearby. */
	private static final EntityDataAccessor<Integer> DATA_HEAD_TILT = SynchedEntityData.defineId(KnockerEntity.class, EntityDataSerializers.INT);

	private KnockerMode mode = KnockerMode.STALK;
	private int modeTicks;
	private int actionCooldown;
	private int giftCooldown = 900;
	private int threatCooldown;
	private int busyTicks;
	private int sleepTicks;
	private int guardianTicks;
	private int farTicks;
	private int cachedTier;
	private BlockPos taskPos;
	private final List<ItemStack> carriedLoot = new ArrayList<>();
	private long lastRepositionTick = -10000L;
	private boolean freshNaturalSpawn;
	private boolean dropLootOnDeath = true;
	private int visitTicksRemaining = -1;

	// stalker runtime state (not persisted; reset on mode changes / reloads)
	private BlockPos lurkAnchor;
	private Vec3 anchorFocusPos;
	private long lastRelocateTick = -100000L;
	private int stalkTeleportsThisVisit;
	private int anchorSearchCooldown;
	private ServerPlayer focusPlayer;
	private ServerPlayer watcher;
	private double closestObservedDist = Double.MAX_VALUE;
	private int watchedTicks;
	private int unseenTicks;
	private int spookedCount;
	private int expelCooldown;
	private boolean jumpscareDoneThisVisit;
	private int jumpscareLingerTicks;
	private int converseTicks;

	// daytime follower runtime state (not persisted)
	private boolean dayFollowing;
	private Vec3 dayLastPathTarget;
	private Vec3 dayProgressPos;
	private int dayLostTicks;
	private int dayStuckTicks;
	private int dayEscapes;
	private int dayCatchUpAttempts;

	// companion / mood / event runtime state (not persisted)
	private int followTicks;
	private UUID followPlayerId;
	private Vec3 followLastTarget;
	private Vec3 followProgressPos;
	private int followStuckTicks;
	private int followRepathCooldown;
	private int singTicks;
	private boolean singLong;
	private int jealousTicks;
	private int jealousStartTicks;
	private Entity jealousTarget;
	private UUID jealousPlayerId;
	private boolean jealousInterpose;
	private int jealousInterposeTicks;
	private boolean jealousPushMode;
	private int jealousPushCooldown;
	private int offendTicks;
	private int offendKnockTimer;
	private int offendKnockCount;
	private int offendPeekTimer;
	private int offendPhase;
	private UUID offendPlayerId;
	private BlockPos offendDoor;
	private BlockPos offendLastWindow;
	private boolean offendPeeked;
	private UUID offendWatchPlayerId;
	private int offendSeenTicks;
	private int offendIgnoreTicks;
	private boolean offendRolled;
	private int behindTicks;
	private UUID behindPlayerId;
	private Vec3 behindPlayerPos;
	private Vec3 behindStartPos;
	private int behindBreathTimer;
	private int sleepWatchTicks;
	private UUID sleepPlayerId;
	private Vec3 sleepStartPos;
	private boolean sleepPeeking;
	private int sleepSoundTimer;
	private int sleepWhisperTimer;
	private int territorialTicks;
	private UUID territorialPlayerId;
	private LivingEntity territorialTarget;
	private boolean territorialEngaged;
	private Vec3 territorialProgressPos;
	private int territorialStuckTicks;

	// physical contact / space-control runtime state (not persisted)
	private int blockingTicks;
	private UUID blockingPlayerId;
	private boolean blockingSteppingAside;
	private int blockingQuietTicks;
	private int blockingStartTicks;
	private Vec3 blockingSideTarget;
	private Vec3 blockingLastPlayerPos;
	private int shoveTicks;
	private UUID shovePlayerId;
	private boolean shoveApplied;
	private int shadeTicks;
	private UUID shadePlayerId;
	private float shadeLastYaw;
	private int shadeCaughtTicks;
	private int shadeStartTicks;
	private int creepTicks;
	private UUID creepPlayerId;
	private int offerTicks;
	private UUID offerPlayerId;
	private ItemStack offerSavedHand = ItemStack.EMPTY;
	private boolean offerResolved;
	private int politeTicks;
	private UUID politePlayerId;
	private int politeSoundTimer;
	private Vec3 politeWalkTarget;
	private int spiteTicks;
	private int spitePhase;
	private int spiteKnockTimer;
	private UUID spitePlayerId;
	private int spiteQuietTicks;
	private boolean spiteAppeared;
	private Vec3 spiteLastPlayerPos;
	private int sneakImitateTicks;
	private int headTiltTicks;
	private int sneakReactCooldown;
	private int headTiltCooldown;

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
				.add(Attributes.STEP_HEIGHT, 1.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(DATA_VARIANT, VARIANT_DEFAULT);
		builder.define(DATA_ANIM, ANIM_NONE);
		builder.define(DATA_ANIM_TICKS, 0);
		builder.define(DATA_FROZEN, false);
		builder.define(DATA_VISIT_KIND, 0);
		builder.define(DATA_HEAD_TILT, 0);
	}

	/** 0 = no natural visit / bypass, 1 = natural night visit, 2 = natural day visit (client-safe). */
	public int getVisitKind() {
		return this.entityData.get(DATA_VISIT_KIND);
	}

	/** Synced head-tilt amount (0..20), used by the client model when reacting to a jump. */
	public int getHeadTiltTicks() {
		return this.entityData.get(DATA_HEAD_TILT);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new KnockerGoals.KnockerMeleeGoal(this));
		this.goalSelector.addGoal(2, new KnockerGoals.KnockerOpenDoorGoal(this));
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

	/** Remaining ticks of the current natural visit (-1 when not set / bypass). */
	public int getVisitTicksRemaining() {
		return this.visitTicksRemaining;
	}

	public void setVisitTicksRemaining(int ticks) {
		this.visitTicksRemaining = ticks;
	}

	public boolean isSleepingDuringDay() {
		return mode == KnockerMode.SLEEP;
	}

	public boolean isAggressive() {
		return mode == KnockerMode.RUSH;
	}

	public boolean isProtectingPlayer() {
		return mode == KnockerMode.GUARDIAN;
	}

	public boolean canFight() {
		if (isFrozen()) {
			return false;
		}
		return mode == KnockerMode.RUSH || mode == KnockerMode.GUARDIAN
				|| (territorialTicks > 0 && territorialTarget != null && territorialTarget.isAlive());
	}

	public boolean canOpenDoorsNow() {
		return mode == KnockerMode.RUSH || mode == KnockerMode.GUARDIAN || territorialTicks > 0 || followTicks > 0;
	}

	// ---- tier accessors shared with the menu / mood manager ----

	private static int clampTier(int tier) {
		return Math.max(0, Math.min(3, tier));
	}

	public static double followChance(int tier) {
		return FOLLOW_CHANCE[clampTier(tier)];
	}

	public static int followTicks(int tier) {
		return FOLLOW_TICKS[clampTier(tier)];
	}

	public static double singRefuseChance(int tier) {
		return SING_REFUSE_CHANCE[clampTier(tier)];
	}

	public static int singTicksForTier(int tier) {
		return clampTier(tier) >= 2 ? SING_LONG_TICKS : SING_SHORT_TICKS;
	}

	public static boolean singIsLong(int tier) {
		return clampTier(tier) >= 2;
	}

	public static double jealousChance(int tier) {
		return JEALOUS_CHANCE[clampTier(tier)];
	}

	public static double sleepWatchChance(int tier) {
		return SLEEP_WATCH_CHANCE[clampTier(tier)];
	}

	public static double offendChance(int tier) {
		return OFFEND_CHANCE[clampTier(tier)];
	}

	public static double blockChance(int tier) {
		return BLOCK_CHANCE[clampTier(tier)];
	}

	public static double shoveChance(int tier) {
		return SHOVE_CHANCE[clampTier(tier)];
	}

	public static double shadeChance(int tier) {
		return SHADE_CHANCE[clampTier(tier)];
	}

	public static double creepChance(int tier) {
		return CREEP_CHANCE[clampTier(tier)];
	}

	public static double offerChance(int tier) {
		return OFFER_CHANCE[clampTier(tier)];
	}

	public static double swapChance(int tier) {
		return SWAP_CHANCE[clampTier(tier)];
	}

	public static double sneakImitateChance(int tier) {
		return SNEAK_IMITATE_CHANCE[clampTier(tier)];
	}

	/** True while any companion / mood / contact routine (singing, following, jealousy, blocking, ...) owns this Knocker. */
	public boolean hasActiveMood() {
		return followTicks > 0 || singTicks > 0 || jealousTicks > 0 || offendTicks > 0 || behindTicks > 0
				|| sleepWatchTicks > 0 || territorialTicks > 0 || blockingTicks > 0 || shoveTicks > 0
				|| shadeTicks > 0 || creepTicks > 0 || offerTicks > 0 || politeTicks > 0 || spiteTicks > 0;
	}

	/** True when this Knocker can accept a follow / sing order (following itself is allowed). */
	public boolean isCommandable() {
		if (this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)) {
			return false;
		}
		return this.singTicks <= 0 && this.offendTicks <= 0 && this.jealousTicks <= 0 && this.behindTicks <= 0
				&& this.sleepWatchTicks <= 0 && this.territorialTicks <= 0 && this.blockingTicks <= 0
				&& this.shoveTicks <= 0 && this.shadeTicks <= 0 && this.creepTicks <= 0 && this.offerTicks <= 0
				&& this.politeTicks <= 0 && this.spiteTicks <= 0;
	}

	public boolean isSinging() {
		return this.singTicks > 0;
	}

	public boolean isBlocking() {
		return this.blockingTicks > 0;
	}

	public boolean isBlockingSteppingAside() {
		return this.blockingTicks > 0 && this.blockingSteppingAside;
	}

	public boolean isShoving() {
		return this.shoveTicks > 0;
	}

	public boolean isShading() {
		return this.shadeTicks > 0;
	}

	public boolean isCreeping() {
		return this.creepTicks > 0;
	}

	public boolean isOffering() {
		return this.offerTicks > 0;
	}

	public boolean isPolite() {
		return this.politeTicks > 0;
	}

	public boolean isSpiteful() {
		return this.spiteTicks > 0;
	}

	public boolean isImitatingSneak() {
		return this.sneakImitateTicks > 0;
	}

	public boolean isTerritorial() {
		return this.territorialTicks > 0;
	}

	public boolean isWatchingSleep() {
		return this.sleepWatchTicks > 0;
	}

	public boolean isBehindMoment() {
		return this.behindTicks > 0;
	}

	public boolean isOffended() {
		return this.offendTicks > 0;
	}

	public boolean isJealous() {
		return this.jealousTicks > 0;
	}

	/** The Knocker no longer wanders around; kept for API compatibility. */
	public boolean canWander() {
		return false;
	}

	public boolean isPacifist(ServerPlayer player) {
		return player != null && player.entityTags().contains("k_pacifist");
	}

	public boolean isConversing() {
		return this.converseTicks > 0;
	}

	/**
	 * Starts (or extends) a conversation for non-natural (menu / bypass) Knockers:
	 * the Knocker stops, faces the player and ignores the stalk routine until the timer runs out.
	 * Natural-visit Knockers ignore this call.
	 */
	public void beginConversation(ServerPlayer player, int ticks) {
		if (KnockerVisitManager.isNaturalVisit(this)) {
			return;
		}
		this.converseTicks = Math.max(this.converseTicks, ticks);
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		this.setFrozen(false);
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
		this.watcher = null;
		this.closestObservedDist = Double.MAX_VALUE;
		if (player != null) {
			KnockerUtil.face(this, player.getEyePosition());
		}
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
		output.putInt("KnockerVisitTicks", this.visitTicksRemaining);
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
		this.visitTicksRemaining = input.getIntOr("KnockerVisitTicks", -1);
		// legacy PLAY / THIEF modes are obsolete, daytime sleep is re-evaluated on tick
		if (this.mode == KnockerMode.SLEEP || this.mode == KnockerMode.PLAY || this.mode == KnockerMode.THIEF) {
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
			case NATURAL -> this.freshNaturalSpawn = true;
			case LOAD, DIMENSION_TRAVEL -> {
				// loaded / travelling Knockers keep their saved state and tags untouched
			}
			default -> this.addTag("bypass");
		}
		return data;
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (hand == InteractionHand.MAIN_HAND && player instanceof ServerPlayer serverPlayer && !serverPlayer.isSpectator()) {
			// Clicking the Knocker while it is "offering" a gift springs the trap: no menu, it vanishes.
			if (this.offerTicks > 0 && this.level() instanceof ServerLevel serverLevel) {
				this.springOfferTrap(serverLevel, serverPlayer);
				return InteractionResult.SUCCESS;
			}
			if (!KnockerVisitManager.isNaturalVisit(this)) {
				this.beginConversation(serverPlayer, CONVERSATION_TICKS);
			}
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
		// Hitting the Knocker while it offers the fake gift also springs the trap (and cancels the hit).
		if (this.offerTicks > 0 && source.getEntity() instanceof ServerPlayer attacker) {
			this.springOfferTrap(level, attacker);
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

	/** Ambient breathing was moved to AmbientManager; the entity itself stays silent. */
	@Override
	protected SoundEvent getAmbientSound() {
		return null;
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
		this.farTicks = 0;
		this.getNavigation().stop();
		// reset lurking state: STALK picks a fresh hidden anchor
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.anchorSearchCooldown = 0;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.jumpscareLingerTicks = 0;
		this.expelCooldown = 0;
		this.watcher = null;
		this.closestObservedDist = Double.MAX_VALUE;
		this.converseTicks = 0;
		// daytime follower transient state (dayEscapes / dayCatchUpAttempts survive RUSH / calmDown)
		this.dayFollowing = false;
		this.dayLastPathTarget = null;
		this.dayProgressPos = null;
		this.dayLostTicks = 0;
		this.dayStuckTicks = 0;
		this.clearMoodState();
		this.sneakImitateTicks = 0;
		this.setPose(Pose.STANDING);
		this.setFrozen(false);
		this.setTarget(null);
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

	/** Clears every transient companion / mood routine (not persisted; called on mode changes). */
	private void clearMoodState() {
		this.followTicks = 0;
		this.followPlayerId = null;
		this.followLastTarget = null;
		this.followProgressPos = null;
		this.followStuckTicks = 0;
		this.followRepathCooldown = 0;
		this.singTicks = 0;
		this.singLong = false;
		this.jealousTicks = 0;
		this.jealousStartTicks = 0;
		this.jealousTarget = null;
		this.jealousPlayerId = null;
		this.jealousInterpose = false;
		this.jealousInterposeTicks = 0;
		this.jealousPushMode = false;
		this.jealousPushCooldown = 0;
		this.offendTicks = 0;
		this.offendKnockTimer = 0;
		this.offendKnockCount = 0;
		this.offendPeekTimer = 0;
		this.offendPhase = 0;
		this.offendPlayerId = null;
		this.offendDoor = null;
		this.offendPeeked = false;
		this.offendWatchPlayerId = null;
		this.offendSeenTicks = 0;
		this.offendIgnoreTicks = 0;
		this.offendRolled = false;
		this.behindTicks = 0;
		this.behindPlayerId = null;
		this.behindPlayerPos = null;
		this.behindStartPos = null;
		this.behindBreathTimer = 0;
		this.sleepWatchTicks = 0;
		this.sleepPlayerId = null;
		this.sleepStartPos = null;
		this.sleepPeeking = false;
		this.sleepSoundTimer = 0;
		this.sleepWhisperTimer = 0;
		this.territorialTicks = 0;
		this.territorialPlayerId = null;
		this.territorialTarget = null;
		this.territorialEngaged = false;
		this.territorialProgressPos = null;
		this.territorialStuckTicks = 0;
		// If an "offer" was active, give back whatever it held before the fake gift.
		if (this.offerTicks > 0 || !this.offerSavedHand.isEmpty()) {
			this.setItemSlot(EquipmentSlot.MAINHAND, this.offerSavedHand.copy());
		}
		this.offerSavedHand = ItemStack.EMPTY;
		this.offerTicks = 0;
		this.offerPlayerId = null;
		this.offerResolved = false;
		this.blockingTicks = 0;
		this.blockingPlayerId = null;
		this.blockingSteppingAside = false;
		this.blockingQuietTicks = 0;
		this.blockingStartTicks = 0;
		this.blockingSideTarget = null;
		this.blockingLastPlayerPos = null;
		this.shoveTicks = 0;
		this.shovePlayerId = null;
		this.shoveApplied = false;
		this.shadeTicks = 0;
		this.shadePlayerId = null;
		this.shadeCaughtTicks = 0;
		this.shadeStartTicks = 0;
		this.creepTicks = 0;
		this.creepPlayerId = null;
		this.politeTicks = 0;
		this.politePlayerId = null;
		this.politeSoundTimer = 0;
		this.politeWalkTarget = null;
		this.spiteTicks = 0;
		this.spitePhase = 0;
		this.spiteKnockTimer = 0;
		this.spitePlayerId = null;
		this.spiteQuietTicks = 0;
		this.spiteAppeared = false;
		this.spiteLastPlayerPos = null;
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
			if (KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition())) {
				this.setDeltaMovement(Vec3.ZERO);
				this.resetFallDistance();
			}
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

		// synced visit kind (drives the client ambient music while a natural visit is active)
		int visitKind = KnockerVisitManager.isNaturalVisit(this)
				? (KnockerVisitManager.isDayVisit(this) ? 2 : 1) : 0;
		if (this.getVisitKind() != visitKind) {
			this.entityData.set(DATA_VISIT_KIND, visitKind);
		}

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
			// natural spawn is silent: no KNOCKER_SPAWN sound
		}

		if (KnockerVisitManager.tickVisit(this, level)) {
			return;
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
		this.tickVisualReactions(level);

		// legacy PLAY / THIEF modes are no longer used
		if (mode == KnockerMode.PLAY || mode == KnockerMode.THIEF) {
			enterMode(KnockerMode.STALK);
		}

		// cache nearest player's bond tier (used by goals)
		if (modeTicks % 10 == 0 || mode == KnockerMode.STALK) {
			ServerPlayer nearest = getNearestPlayer(48.0);
			cachedTier = nearest != null ? BondManager.getTier(nearest) : 0;
		}

		// daytime: bypass Knockers vanish until night (natural visits end in tickVisit at dawn)
		if (KnockerUtil.isDaytime(level) && mode != KnockerMode.SLEEP && mode != KnockerMode.RUSH && mode != KnockerMode.GUARDIAN
				&& !KnockerVisitManager.isNaturalVisit(this) && this.converseTicks <= 0 && !this.hasActiveMood()) {
			enterMode(KnockerMode.SLEEP);
		}

		modeTicks++;
		switch (mode) {
			case SLEEP -> tickSleep(level);
			case STALK -> tickStalk(level);
			case PLAY, THIEF -> enterMode(KnockerMode.STALK);
			case RUSH -> tickRush(level);
			case GUARDIAN -> tickGuardian(level);
		}
	}

	/** Removes the Knocker without loot or death effects (silent despawn / visit end). */
	public void discardSilently() {
		this.dropLootOnDeath = false;
		this.discard();
	}

	private void tickSleep(ServerLevel level) {
		if (!KnockerUtil.isDaytime(level)) {
			// night came back before the timer ran out: wake up
			setInvisible(false);
			setSilent(false);
			enterMode(KnockerMode.STALK);
			return;
		}
		sleepTicks++;
		if (sleepTicks >= 300) {
			// bypass Knocker is gone for the day
			discardSilently();
		}
	}

	// ------------------------------------------------------------------ stalker AI

	private static double bandMin(int tier) {
		return BAND_MIN[clampTier(tier)];
	}

	private static double bandMax(int tier) {
		return BAND_MAX[clampTier(tier)];
	}

	private static double fleeDistance(int tier) {
		return FLEE_DIST[clampTier(tier)];
	}

	private static int freezeLimitTicks(int tier) {
		return FREEZE_LIMIT_TICKS[clampTier(tier)];
	}

	private static int relocateCooldownTicks(int tier) {
		return RELOCATE_COOLDOWN_TICKS[clampTier(tier)];
	}

	private ServerPlayer findFocusPlayer(ServerLevel level, double radius) {
		ServerPlayer best = null;
		double bestDist = radius * radius;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
				continue;
			}
			double dist = player.distanceToSqr(this);
			if (dist <= bestDist) {
				bestDist = dist;
				best = player;
			}
		}
		return best;
	}

	/** Players that count as "alone in the dimension" for the rare jumpscare. */
	private static int countActivePlayers(ServerLevel level) {
		int count = 0;
		for (ServerPlayer player : level.players()) {
			if (player.isAlive() && !player.isSpectator()) {
				count++;
			}
		}
		return count;
	}

	private void tickStalk(ServerLevel level) {
		// Companion / mood / contact routines take priority over the normal stalking behaviour.
		if (this.singTicks > 0) {
			tickSinging(level);
			return;
		}
		if (this.shoveTicks > 0) {
			tickShoulderShove(level);
			return;
		}
		if (this.blockingTicks > 0) {
			tickBlocking(level);
			return;
		}
		if (this.politeTicks > 0) {
			tickPolite(level);
			return;
		}
		if (this.spiteTicks > 0) {
			tickSpite(level);
			return;
		}
		if (this.offerTicks > 0) {
			tickOffer(level);
			return;
		}
		if (this.shadeTicks > 0) {
			tickShade(level);
			return;
		}
		if (this.creepTicks > 0) {
			tickCreeping(level);
			return;
		}
		// Non-natural (menu / bypass) Knockers that were talked to stay put and listen.
		if (this.converseTicks > 0 && !KnockerVisitManager.isNaturalVisit(this)) {
			tickConversation(level);
			return;
		}
		if (this.followTicks > 0) {
			tickFollowing(level);
			return;
		}
		if (this.offendTicks > 0) {
			tickOffend(level);
			return;
		}
		if (this.jealousTicks > 0) {
			tickJealousy(level);
			return;
		}
		if (this.behindTicks > 0) {
			tickBehind(level);
			return;
		}
		if (this.sleepWatchTicks > 0) {
			tickSleepWatch(level);
			return;
		}
		if (this.territorialTicks > 0) {
			tickTerritorial(level);
			return;
		}
		// Natural daytime visits use their own follower routine; no night logic runs for them.
		if (KnockerVisitManager.isDayVisit(this)) {
			tickDayStalk(level);
			return;
		}
		if (this.expelCooldown > 0) {
			this.expelCooldown--;
		}
		// Jump scare aftermath: stay frozen, stare at the victim, then leave.
		if (this.jumpscareLingerTicks > 0) {
			tickJumpscareLinger(level);
			return;
		}

		ServerPlayer focus = findFocusPlayer(level, FOCUS_RADIUS);
		this.focusPlayer = focus;
		if (focus == null) {
			// nobody to stalk: wait (natural visits end by time budget or dawn)
			this.watcher = null;
			this.closestObservedDist = Double.MAX_VALUE;
			this.watchedTicks = 0;
			this.setFrozen(false);
			return;
		}

		int tier = clampTier(BondManager.getTier(focus));
		this.cachedTier = tier;
		double fleeDist = fleeDistance(tier);

		// Observation scan: only survival/adventure players count (no creative, no spectators).
		ServerPlayer nearestWatcher = null;
		double nearestWatcherDist = Double.MAX_VALUE;
		boolean someoneTooClose = false;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
				continue;
			}
			double dist = Math.sqrt(player.distanceToSqr(this));
			if (dist <= fleeDist) {
				someoneTooClose = true;
			}
			boolean isWatcher = false;
			if (dist <= OBSERVATION_RANGE && isLookingAtMe(player)) {
				isWatcher = true;
			} else if (dist <= CLOSE_OBSERVATION_RANGE && player.hasLineOfSight(this)) {
				isWatcher = true;
			}
			if (isWatcher && dist < nearestWatcherDist) {
				nearestWatcherDist = dist;
				nearestWatcher = player;
			}
		}
		this.watcher = nearestWatcher;
		this.closestObservedDist = nearestWatcher != null ? nearestWatcherDist : Double.MAX_VALUE;

		if (nearestWatcher != null) {
			// Observed: freeze in place and stare straight back at the watcher.
			this.setFrozen(true);
			this.getNavigation().stop();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			KnockerUtil.face(this, nearestWatcher.getEyePosition());
			this.watchedTicks++;
			this.unseenTicks = 0;
			// Remember who just saw us: if they turn away and ignore us, he may get offended.
			UUID watcherId = nearestWatcher.getUUID();
			if (!watcherId.equals(this.offendWatchPlayerId)) {
				this.offendWatchPlayerId = watcherId;
				this.offendSeenTicks = 0;
				this.offendIgnoreTicks = 0;
				this.offendRolled = false;
			}
			this.offendSeenTicks++;
			if (someoneTooClose) {
				if (this.expelCooldown <= 0) {
					expel(level, nearestWatcher, true);
				}
				return;
			}
			if (this.watchedTicks >= freezeLimitTicks(tier) && this.expelCooldown <= 0) {
				expel(level, nearestWatcher, false);
			}
			return;
		}

		// Unseen: resume lurking.
		this.setFrozen(false);
		this.watchedTicks = 0;
		this.unseenTicks++;

		// Seen and then ignored (e.g. the player turned around to sort chests): get offended.
		if (this.offendWatchPlayerId != null && !this.offendRolled) {
			ServerPlayer ignored = findPlayerById(level, this.offendWatchPlayerId);
			if (ignored == null || ignored.isSpectator() || ignored.isCreative() || ignored.distanceToSqr(this) > 28.0 * 28.0) {
				this.offendWatchPlayerId = null;
				this.offendIgnoreTicks = 0;
				this.offendSeenTicks = 0;
			} else {
				this.offendIgnoreTicks++;
				if (this.offendIgnoreTicks >= OFFEND_WATCH_TICKS) {
					this.offendRolled = true;
					boolean offended = this.offendSeenTicks >= 5
							&& this.random.nextDouble() < offendChance(BondManager.getTier(ignored));
					this.offendWatchPlayerId = null;
					this.offendIgnoreTicks = 0;
					this.offendSeenTicks = 0;
					if (offended) {
						startOffend(level, ignored);
						tickOffend(level);
						return;
					}
				}
			}
		}
		boolean pendingOffense = this.offendWatchPlayerId != null && !this.offendRolled;

		long now = KnockerUtil.absoluteTime(level);

		// Ultra-rare jumpscare: Familiar/Obsessed, alone in the dimension, after 60 s of visit.
		if (tier >= 2
				&& !this.jumpscareDoneThisVisit
				&& this.modeTicks > JUMPSCARE_MIN_MODE_TICKS
				&& this.modeTicks % 20 == 0
				&& !this.isPacifist(focus)
				&& KnockerConfig.jumpscareEnabled()
				&& countActivePlayers(level) == 1
				&& StalkManager.canJumpscare(focus, now)
				&& this.random.nextDouble() < JUMPSCARE_CHANCE) {
			triggerJumpscare(level, focus, tier, now);
			return;
		}

		// Watch the victim from afar with a smooth head turn (no snap unless observed).
		if (this.modeTicks % 10 == 0) {
			this.getLookControl().setLookAt(focus.getX(), focus.getEyeY(), focus.getZ(), 30.0F, 30.0F);
		}

		if (this.anchorSearchCooldown > 0) {
			this.anchorSearchCooldown--;
		}
		if (this.stalkTeleportsThisVisit >= MAX_STALK_TELEPORTS_PER_VISIT) {
			return;
		}

		boolean needAnchor;
		if (this.lurkAnchor == null) {
			needAnchor = true;
		} else {
			Vec3 anchorCenter = new Vec3(this.lurkAnchor.getX() + 0.5, this.lurkAnchor.getY(), this.lurkAnchor.getZ() + 0.5);
			boolean offAnchor = this.position().distanceToSqr(anchorCenter) > 36.0;
			boolean focusMovedAway = this.anchorFocusPos == null
					|| focus.position().distanceToSqr(this.anchorFocusPos) > FOCUS_DRIFT_LIMIT * FOCUS_DRIFT_LIMIT;
			boolean cooldownElapsed = (now - this.lastRelocateTick) >= relocateCooldownTicks(tier)
					&& this.unseenTicks > RELOCATE_MIN_UNSEEN_TICKS;
			needAnchor = offAnchor || focusMovedAway || cooldownElapsed;
		}
		if (!pendingOffense && needAnchor && this.anchorSearchCooldown <= 0) {
			this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
			BlockPos anchor = findHiddenAnchor(level, focus, bandMin(tier), bandMax(tier));
			if (anchor != null && silentTeleportToAnchor(level, anchor, focus)) {
				this.lurkAnchor = anchor;
				this.anchorFocusPos = focus.position();
				this.lastRelocateTick = now;
				this.stalkTeleportsThisVisit++;
			}
		}
	}

	/** Conversation tick: hold still, keep facing the nearest survival player within 16 blocks. */
	private void tickConversation(ServerLevel level) {
		this.converseTicks--;
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		this.setFrozen(false);
		ServerPlayer nearest = findFocusPlayer(level, 16.0);
		if (nearest != null) {
			KnockerUtil.face(this, nearest.getEyePosition());
		}
	}

	// ------------------------------------------------------------------ companion / mood / event routines

	private ServerPlayer findPlayerById(ServerLevel level, UUID id) {
		if (id == null || level == null || level.getServer() == null) {
			return null;
		}
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(id);
		if (player == null || !player.isAlive() || player.isSpectator() || player.level() != level) {
			return null;
		}
		return player;
	}

	private ServerPlayer findNearestPlayerIncludingCreative(ServerLevel level, double radius) {
		ServerPlayer best = null;
		double bestDist = radius * radius;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			double d = player.distanceToSqr(this);
			if (d <= bestDist) {
				bestDist = d;
				best = player;
			}
		}
		return best;
	}

	private static double horizontalDistance(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return Math.sqrt(dx * dx + dz * dz);
	}

	// ---- "follow me" order ----

	/** Starts (or renews) following the given player. Clears the conversation hold so it really walks. */
	public void startFollowing(ServerPlayer player, int ticks) {
		if (player == null || ticks <= 0) {
			return;
		}
		this.followTicks = ticks;
		this.followPlayerId = player.getUUID();
		this.followLastTarget = null;
		this.followProgressPos = this.position();
		this.followStuckTicks = 0;
		this.followRepathCooldown = 0;
		this.converseTicks = 0;
		this.singTicks = 0;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.expelCooldown = 0;
		this.watcher = null;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		KnockerUtil.face(this, player.getEyePosition());
	}

	public boolean isFollowingPlayer(ServerPlayer player) {
		return this.followTicks > 0 && player != null && player.getUUID().equals(this.followPlayerId);
	}

	public void stopFollowing(ServerPlayer player) {
		if (this.followTicks <= 0) {
			return;
		}
		endFollowing();
		if (!KnockerVisitManager.isNaturalVisit(this) && player != null && player.level() == this.level()) {
			this.converseTicks = Math.max(this.converseTicks, 60);
			KnockerUtil.face(this, player.getEyePosition());
		}
	}

	private void endFollowing() {
		this.followTicks = 0;
		this.followPlayerId = null;
		this.followLastTarget = null;
		this.followProgressPos = null;
		this.followStuckTicks = 0;
		this.followRepathCooldown = 0;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
	}

	private void tickFollowing(ServerLevel level) {
		this.followTicks--;
		ServerPlayer player = findPlayerById(level, this.followPlayerId);
		if (player == null) {
			endFollowing();
			return;
		}
		this.setFrozen(false);
		int tier = clampTier(BondManager.getTier(player));
		double stopDist = FOLLOW_STOP_DIST[tier];
		double dist = this.distanceTo(player);
		if (this.modeTicks % 5 == 0) {
			this.getLookControl().setLookAt(player.getX(), player.getEyeY(), player.getZ(), 25.0F, 25.0F);
		}
		if (dist > 40.0) {
			// Left far behind: catch up silently beside the player.
			this.getNavigation().stop();
			teleportNearPlayer(level, player, 2.6);
			this.followLastTarget = null;
			this.followProgressPos = this.position();
			this.followStuckTicks = 0;
		} else if (dist > stopDist) {
			if (this.followRepathCooldown > 0) {
				this.followRepathCooldown--;
			}
			boolean needPath = this.followLastTarget == null || this.getNavigation().isDone()
					|| this.followRepathCooldown <= 0
					|| player.position().distanceToSqr(this.followLastTarget) > 4.0;
			if (needPath) {
				this.getNavigation().moveTo(player, FOLLOW_SPEED);
				this.followLastTarget = player.position();
				this.followRepathCooldown = 10;
			}
			// Stuck fallback (walls, fences, closed doors, unloaded chunks): blink closer.
			if (this.modeTicks % 10 == 0) {
				if (this.followProgressPos == null) {
					this.followProgressPos = this.position();
				} else {
					double moved = this.position().distanceTo(this.followProgressPos);
					if (dist > 6.0 && moved < 0.6) {
						this.followStuckTicks += 10;
					} else {
						this.followStuckTicks = 0;
					}
					this.followProgressPos = this.position();
					if (this.followStuckTicks >= 50) {
						teleportNearPlayer(level, player, 2.6);
						this.followStuckTicks = 0;
						this.followLastTarget = null;
						this.followProgressPos = this.position();
						this.getNavigation().stop();
					}
				}
			}
		} else {
			this.getNavigation().stop();
			this.followLastTarget = null;
			this.followStuckTicks = 0;
			this.followProgressPos = this.position();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			if (this.modeTicks % 5 == 0) {
				KnockerUtil.face(this, player.getEyePosition());
			}
		}
		if (this.followTicks <= 0) {
			endFollowing();
		}
	}

	/** Silent catch-up next to the player: slightly behind and to the side, never on top of them. */
	private void teleportNearPlayer(ServerLevel level, ServerPlayer player, double dist) {
		Vec3 view = player.getViewVector(1.0F);
		double flat = Math.sqrt(view.x * view.x + view.z * view.z);
		if (flat < 1.0E-4) {
			flat = 1.0;
		}
		double side = (this.random.nextBoolean() ? 1.0 : -1.0) * 0.9;
		double x = player.getX() - (view.x / flat) * dist - (view.z / flat) * side;
		double z = player.getZ() - (view.z / flat) * dist + (view.x / flat) * side;
		Vec3 spot = KnockerUtil.findSafeSpot(level, x, player.getY(), z);
		if (KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition())) {
			this.setDeltaMovement(Vec3.ZERO);
			this.resetFallDistance();
			KnockerUtil.face(this, player.getEyePosition());
		}
	}

	// ---- "sing for me" order ----

	/** Starts a short or long creepy music-box melody at the Knocker's position. */
	public void startSinging(int ticks, boolean longMelody) {
		if (ticks <= 0) {
			return;
		}
		this.singTicks = ticks;
		this.singLong = longMelody;
		this.setFrozen(false);
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		if (this.level() instanceof ServerLevel level) {
			KnockerUtil.playSound(level, this, longMelody ? ModSounds.KNOCKER_SING_LONG : ModSounds.KNOCKER_SING_SHORT,
					SoundSource.NEUTRAL, 1.0F, 1.0F, 32.0);
			ServerPlayer player = findNearestPlayerIncludingCreative(level, 24.0);
			if (player != null) {
				KnockerUtil.face(this, player.getEyePosition());
			}
		}
	}

	private void tickSinging(ServerLevel level) {
		this.singTicks--;
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		this.setFrozen(false);
		ServerPlayer player = findNearestPlayerIncludingCreative(level, 24.0);
		if (player != null) {
			KnockerUtil.face(this, player.getEyePosition());
		}
		if (this.singTicks <= 0) {
			this.singTicks = 0;
			this.singLong = false;
			this.lurkAnchor = null;
			this.anchorFocusPos = null;
			this.watchedTicks = 0;
			this.unseenTicks = 0;
			this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		}
	}

	// ---- "behind you" moment (closing a chest / furnace) ----

	public void startBehindMoment(ServerPlayer player) {
		if (player == null || player.level() != this.level()) {
			return;
		}
		this.behindTicks = BEHIND_TICKS;
		this.behindPlayerId = player.getUUID();
		this.behindPlayerPos = player.position();
		this.behindBreathTimer = 16;
		this.converseTicks = 0;
		this.singTicks = 0;
		this.setFrozen(false);
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		repositionBehind(player, 1.35);
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		this.behindStartPos = this.position();
		KnockerUtil.face(this, player.getEyePosition());
		this.getNavigation().stop();
	}

	private void tickBehind(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.behindPlayerId);
		if (player == null) {
			endBehind(level, null, false);
			return;
		}
		this.behindTicks--;
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		this.setFrozen(false);
		if (this.modeTicks % 4 == 0) {
			KnockerUtil.face(this, player.getEyePosition());
		}
		if (this.behindBreathTimer > 0) {
			this.behindBreathTimer--;
		}
		if (this.behindBreathTimer <= 0) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_BREATH, SoundSource.AMBIENT, 0.55F, 0.95F, 10.0);
			this.behindBreathTimer = 42 + this.random.nextInt(28);
		}
		boolean noticed = this.isLookingAtMe(player) || playerHasTurnedToward(player)
				|| playerMovedFrom(player, this.behindPlayerPos, 1.1);
		if (noticed || this.behindTicks <= 0) {
			endBehind(level, player, true);
		}
	}

	private boolean playerHasTurnedToward(ServerPlayer player) {
		Vec3 toMe = this.position().add(0.0, this.getBbHeight() * 0.6, 0.0).subtract(player.getEyePosition());
		double len = toMe.length();
		if (len < 0.1) {
			return true;
		}
		Vec3 view = player.getViewVector(1.0F);
		double dot = (view.x * toMe.x + view.y * toMe.y + view.z * toMe.z) / len;
		return dot > 0.55;
	}

	private static boolean playerMovedFrom(ServerPlayer player, Vec3 origin, double horizontalLimit) {
		if (origin == null) {
			return false;
		}
		double dx = player.getX() - origin.x;
		double dz = player.getZ() - origin.z;
		return dx * dx + dz * dz > horizontalLimit * horizontalLimit;
	}

	private void endBehind(ServerLevel level, ServerPlayer player, boolean gift) {
		this.behindTicks = 0;
		this.behindPlayerId = null;
		this.behindPlayerPos = null;
		this.behindStartPos = null;
		this.behindBreathTimer = 0;
		if (gift && player != null && player.level() == level) {
			int tier = clampTier(BondManager.getTier(player));
			ItemStack stack = KnockerMoodManager.rollShyGift(this.random, tier);
			dropGift(level, stack);
			playVanishWhistle(level, this.distanceTo(player) <= VANISH_WHISTLE_RANGE);
			BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.behind"), tier, 8);
			this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
			repositionBehind(player, 22.0);
		}
		this.setFrozen(false);
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	private void dropGift(ServerLevel level, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		ItemEntity item = new ItemEntity(level, this.getX(), this.getY() + 0.25, this.getZ(), stack);
		item.setPickUpDelay(10);
		item.setDeltaMovement(0.0, 0.12, 0.0);
		level.addFreshEntity(item);
	}

	// ---- watching the player sleep ----

	/** Teleports the Knocker to the spot found by KnockerMoodManager and starts the sleep-watch routine. */
	public boolean startSleepWatch(ServerPlayer player, Vec3 spot, boolean peeking) {
		if (player == null || spot == null || player.level() != this.level()) {
			return false;
		}
		if (!KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition())) {
			return false;
		}
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		this.sleepWatchTicks = SLEEP_WATCH_TICKS;
		this.sleepPlayerId = player.getUUID();
		this.sleepStartPos = this.position();
		this.sleepPeeking = peeking;
		this.sleepSoundTimer = 25;
		this.sleepWhisperTimer = 65 + this.random.nextInt(30);
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.converseTicks = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		return true;
	}

	private void tickSleepWatch(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.sleepPlayerId);
		if (player == null || !player.isSleeping() || this.distanceTo(player) > 18.0) {
			endSleepWatch(level, player);
			return;
		}
		this.sleepWatchTicks--;
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		this.setFrozen(false);
		if (this.modeTicks % 5 == 0) {
			KnockerUtil.face(this, player.getEyePosition());
		}
		if (this.sleepSoundTimer > 0) {
			this.sleepSoundTimer--;
		}
		if (this.sleepSoundTimer <= 0) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_BREATH, SoundSource.AMBIENT, 0.5F, 0.9F, 10.0);
			this.sleepSoundTimer = 45 + this.random.nextInt(25);
		}
		if (this.sleepWhisperTimer > 0) {
			this.sleepWhisperTimer--;
		}
		if (this.sleepWhisperTimer <= 0) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_IDLE, SoundSource.AMBIENT, 0.4F, 0.8F, 10.0);
			ModLanguage language = KnockerLang.of(player);
			player.sendSystemMessage(Component.literal(Translations.pick(language, "mood.sleep")), true);
			this.sleepWhisperTimer = 90 + this.random.nextInt(50);
		}
		if (this.sleepWatchTicks <= 0) {
			endSleepWatch(level, player);
		}
	}

	private void endSleepWatch(ServerLevel level, ServerPlayer player) {
		this.sleepWatchTicks = 0;
		this.sleepPlayerId = null;
		this.sleepStartPos = null;
		this.sleepPeeking = false;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- jealousy towards pets / villagers ----

	public void startJealousy(ServerPlayer player, Entity target) {
		if (player == null || target == null || !target.isAlive() || this.hasActiveMood()) {
			return;
		}
		int tier = clampTier(BondManager.getTier(player));
		this.jealousStartTicks = JEALOUS_TICKS[tier];
		this.jealousTicks = this.jealousStartTicks;
		this.jealousTarget = target;
		this.jealousPlayerId = player.getUUID();
		this.jealousInterpose = false;
		this.jealousInterposeTicks = 0;
		this.jealousPushMode = false;
		this.jealousPushCooldown = 15;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		KnockerUtil.face(this, target.getEyePosition());
		if (this.level() instanceof ServerLevel level) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.0F, 1.05F, 14.0);
		}
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.jealous"), tier, 4);
	}

	public boolean isJealousOf(ServerPlayer player, Entity target) {
		return this.jealousTicks > 0 && this.jealousTarget == target && player != null
				&& player.getUUID().equals(this.jealousPlayerId);
	}

	/** Steps between the player and the pet/villager when they talk to it again during a jealousy episode. */
	public void interposeJealousy(ServerPlayer player, Entity target) {
		if (!isJealousOf(player, target) || this.level() != player.level()) {
			return;
		}
		Vec3 from = player.position();
		Vec3 to = target.position();
		double dx = to.x - from.x;
		double dz = to.z - from.z;
		double len = Math.sqrt(dx * dx + dz * dz);
		if (len < 1.0E-3) {
			dx = 0.0;
			dz = 1.0;
			len = 1.0;
		}
		double dist = Math.min(1.35, Math.max(0.7, len * 0.5));
		double x = from.x + dx / len * dist;
		double z = from.z + dz / len * dist;
		if (this.level() instanceof ServerLevel level) {
			Vec3 spot = KnockerUtil.findSafeSpot(level, x, player.getY(), z);
			KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, target.getEyePosition());
			this.setDeltaMovement(Vec3.ZERO);
			this.resetFallDistance();
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.85F, 1.15F, 12.0);
		}
		this.jealousInterpose = true;
		this.jealousInterposeTicks = INTERPOSE_TICKS;
		this.jealousPushMode = false;
		this.jealousTicks = Math.max(this.jealousTicks, INTERPOSE_TICKS + 20);
		this.jealousStartTicks = Math.max(this.jealousStartTicks, this.jealousTicks);
		this.getNavigation().stop();
		KnockerUtil.face(this, target.getEyePosition());
	}

	private void tickJealousy(ServerLevel level) {
		this.jealousTicks--;
		if (this.jealousPushCooldown > 0) {
			this.jealousPushCooldown--;
		}
		ServerPlayer player = findPlayerById(level, this.jealousPlayerId);
		Entity target = this.jealousTarget;
		if (player == null || target == null || !target.isAlive() || target.isRemoved() || target.level() != level
				|| this.distanceTo(player) > 32.0 || this.distanceTo(target) > 32.0) {
			endJealousy();
			return;
		}
		this.setFrozen(false);
		if (this.jealousInterposeTicks > 0) {
			this.jealousInterposeTicks--;
			this.getNavigation().stop();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			KnockerUtil.face(this, target.getEyePosition());
			if (this.jealousInterposeTicks <= 0) {
				this.jealousInterpose = false;
				this.jealousPushCooldown = 10;
			}
			if (this.jealousTicks <= 0) {
				endJealousy();
			}
			return;
		}
		if (!this.jealousPushMode && this.jealousTicks <= (int) (this.jealousStartTicks * 0.62F)) {
			this.jealousPushMode = true;
		}
		double dist = this.distanceTo(target);
		if (!this.jealousPushMode) {
			// Stare from a distance: drift closer until ~7 blocks away, then hold still.
			if (dist > 7.5) {
				if (this.modeTicks % 10 == 0 || this.getNavigation().isDone()) {
					this.getNavigation().moveTo(target, 1.1);
				}
			} else {
				this.getNavigation().stop();
			}
			KnockerUtil.face(this, target.getEyePosition());
		} else {
			// Push the pet / villager / mob / other player away from the player. It is never hurt.
			KnockerUtil.face(this, target.getEyePosition());
			if (dist > 1.9) {
				if (this.modeTicks % 10 == 0 || this.getNavigation().isDone()) {
					this.getNavigation().moveTo(target, 1.3);
				}
			} else {
				this.getNavigation().stop();
				if (this.jealousPushCooldown <= 0) {
					double dx = target.getX() - player.getX();
					double dz = target.getZ() - player.getZ();
					double flat = Math.sqrt(dx * dx + dz * dz);
					if (flat < 0.15) {
						double angle = this.random.nextDouble() * Math.PI * 2.0;
						dx = Math.cos(angle);
						dz = Math.sin(angle);
						flat = 1.0;
					}
					target.push(dx / flat * 0.45, 0.18, dz / flat * 0.45);
					if (target instanceof ServerPlayer pushedPlayer && pushedPlayer.connection != null) {
						pushedPlayer.connection.send(new ClientboundSetEntityMotionPacket(pushedPlayer));
					}
					KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.8F, 1.12F, 10.0);
					this.jealousPushCooldown = 24;
				}
			}
		}
		if (this.jealousTicks <= 0) {
			endJealousy();
		}
	}

	private void endJealousy() {
		this.jealousTicks = 0;
		this.jealousStartTicks = 0;
		this.jealousTarget = null;
		this.jealousPlayerId = null;
		this.jealousInterpose = false;
		this.jealousInterposeTicks = 0;
		this.jealousPushMode = false;
		this.jealousPushCooldown = 0;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- offended: fast hard knocking + peeking through another window ----

	private void startOffend(ServerLevel level, ServerPlayer player) {
		if (player == null) {
			return;
		}
		this.offendTicks = 150;
		this.offendPlayerId = player.getUUID();
		this.offendKnockCount = 0;
		this.offendKnockTimer = 0;
		this.offendPeekTimer = 68;
		this.offendPhase = 0;
		this.offendPeeked = false;
		this.offendDoor = null;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.converseTicks = 0;
		this.singTicks = 0;
		int tier = clampTier(BondManager.getTier(player));
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.offended"), tier, 5);
		BlockPos door = KnockerActions.findNearbyDoor(level, player.blockPosition(), 10);
		if (door != null) {
			if (level.getBlockState(door).getBlock() instanceof DoorBlock
					&& level.getBlockState(door).getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
				door = door.below();
			}
			Vec3 spot = findKnockSpot(level, door, player);
			if (spot != null) {
				this.offendDoor = door.immutable();
				KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, KnockerActions.center(door));
				this.setDeltaMovement(Vec3.ZERO);
				this.resetFallDistance();
				this.getNavigation().stop();
				KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.15F, 0.95F, 16.0);
				return;
			}
		}
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.15F, 0.95F, 16.0);
		this.offendKnockCount = OFFEND_KNOCKS;
	}

	/** Free spot around a door to knock from, preferring the side away from the player (outside). */
	private Vec3 findKnockSpot(ServerLevel level, BlockPos door, ServerPlayer player) {
		Vec3 doorCenter = KnockerActions.center(door);
		Vec3 best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				int steps = Math.abs(dx) + Math.abs(dz);
				if (dx == 0 && dz == 0 || steps > 2) {
					continue;
				}
				BlockPos feet = door.offset(dx, 0, dz);
				if (!KnockerUtil.isFree(level, feet)) {
					continue;
				}
				BlockPos below = feet.below();
				if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
					continue;
				}
				Vec3 center = new Vec3(feet.getX() + 0.5, feet.getY(), feet.getZ() + 0.5);
				double dDoor = center.distanceTo(doorCenter);
				if (dDoor > 2.4) {
					continue;
				}
				double dPlayer = center.distanceTo(player.position());
				double score = dPlayer - dDoor * 0.8 - (steps == 2 ? 0.6 : 0.0);
				if (score > bestScore) {
					bestScore = score;
					best = center;
				}
			}
		}
		return best;
	}

	private void tickOffend(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.offendPlayerId);
		if (player == null) {
			endOffend();
			return;
		}
		this.offendTicks--;
		this.setFrozen(false);
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		if (this.offendPhase == 0) {
			if (this.offendDoor != null && this.offendKnockCount < OFFEND_KNOCKS) {
				KnockerUtil.face(this, KnockerActions.center(this.offendDoor));
				if (this.offendKnockTimer > 0) {
					this.offendKnockTimer--;
				}
				if (this.offendKnockTimer <= 0) {
					this.playAnim(ANIM_KNOCK);
					BlockPos d = this.offendDoor;
					KnockerUtil.playSound(level, d.getX() + 0.5, d.getY() + 0.5, d.getZ() + 0.5,
							ModSounds.KNOCKER_SOUNDDOOR, SoundSource.HOSTILE, 2.0F, 1.12F, 24.0);
					this.offendKnockCount++;
					this.offendKnockTimer = OFFEND_KNOCK_INTERVAL;
				}
			} else {
				this.offendKnockCount = OFFEND_KNOCKS;
				KnockerUtil.face(this, player.getEyePosition());
			}
			if (this.offendPeekTimer > 0) {
				this.offendPeekTimer--;
			}
			if (this.offendPeekTimer <= 0) {
				performPeek(level, player);
				this.offendPhase = 1;
				this.offendTicks = 55;
			}
		} else {
			KnockerUtil.face(this, player.getEyePosition());
		}
		if (this.offendTicks <= 0) {
			endOffend();
		}
	}

	/** Appears at a different window of the house a couple of seconds after knocking. */
	private void performPeek(ServerLevel level, ServerPlayer player) {
		BlockPos glass = findPeekGlass(level, player, this.offendLastWindow);
		if (glass == null) {
			KnockerUtil.face(this, player.getEyePosition());
			return;
		}
		Vec3 glassCenter = KnockerActions.center(glass);
		double dx = glassCenter.x - player.getX();
		double dz = glassCenter.z - player.getZ();
		double flat = Math.sqrt(dx * dx + dz * dz);
		if (flat < 0.2) {
			dx = 1.0;
			dz = 0.0;
			flat = 1.0;
		}
		double nx = dx / flat;
		double nz = dz / flat;
		double[] offsets = {1.45, 2.1, 1.0, 2.7};
		Vec3 spot = null;
		// Outside the window first (away from the player's side of the wall).
		for (double off : offsets) {
			Vec3 candidate = KnockerUtil.findSafeSpot(level, glassCenter.x + nx * off, glass.getY() - 1.0, glassCenter.z + nz * off);
			if (horizontalDistance(candidate, glassCenter) <= 3.2 && Math.abs(candidate.y - (glass.getY() - 1.0)) <= 1.6) {
				spot = candidate;
				break;
			}
		}
		if (spot == null) {
			for (double off : offsets) {
				Vec3 candidate = KnockerUtil.findSafeSpot(level, glassCenter.x - nx * off, glass.getY() - 1.0, glassCenter.z - nz * off);
				if (horizontalDistance(candidate, glassCenter) <= 3.2 && Math.abs(candidate.y - (glass.getY() - 1.0)) <= 1.6) {
					spot = candidate;
					break;
				}
			}
		}
		if (spot == null) {
			spot = KnockerUtil.findSafeSpot(level, glassCenter.x, glass.getY() - 1.0, glassCenter.z);
		}
		KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition());
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		this.getNavigation().stop();
		this.offendLastWindow = glass.immutable();
		this.offendPeeked = true;
		KnockerUtil.playSound(level, glassCenter.x, glassCenter.y, glassCenter.z,
				ModSounds.KNOCKER_SOUNDWINDOW, SoundSource.HOSTILE, 0.9F, 0.9F, 16.0);
		KnockerUtil.face(this, player.getEyePosition());
	}

	/** Nearest glass within 14 blocks of the player, preferring one that is not the previous window. */
	private BlockPos findPeekGlass(ServerLevel level, ServerPlayer player, BlockPos avoid) {
		BlockPos center = player.blockPosition();
		BlockPos bestOther = null;
		double bestOtherDist = Double.MAX_VALUE;
		BlockPos bestAny = null;
		double bestAnyDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-14, -3, -14), center.offset(14, 3, 14))) {
			if (!KnockerActions.isGlass(level.getBlockState(pos))) {
				continue;
			}
			double d = pos.distSqr(center);
			if (d > 14.0 * 14.0) {
				continue;
			}
			boolean sameCluster = avoid != null && Math.abs(pos.getX() - avoid.getX()) <= 1
					&& Math.abs(pos.getY() - avoid.getY()) <= 1 && Math.abs(pos.getZ() - avoid.getZ()) <= 1;
			if (!sameCluster && d < bestOtherDist) {
				bestOtherDist = d;
				bestOther = pos.immutable();
			}
			if (d < bestAnyDist) {
				bestAnyDist = d;
				bestAny = pos.immutable();
			}
		}
		return bestOther != null ? bestOther : bestAny;
	}

	private void endOffend() {
		this.offendTicks = 0;
		this.offendPlayerId = null;
		this.offendDoor = null;
		this.offendKnockCount = 0;
		this.offendKnockTimer = 0;
		this.offendPeekTimer = 0;
		this.offendPhase = 0;
		this.offendPeeked = false;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- territorial defense: kills hostile intruders near the house by himself ----

	public void startTerritorial(ServerPlayer owner, LivingEntity target) {
		if (owner == null || target == null || !target.isAlive() || this.mode != KnockerMode.STALK
				|| this.hasActiveMood() || target.level() != this.level()) {
			return;
		}
		this.territorialTicks = TERRITORIAL_TICKS;
		this.territorialPlayerId = owner.getUUID();
		this.territorialTarget = target;
		this.territorialEngaged = true;
		this.territorialProgressPos = this.position();
		this.territorialStuckTicks = 0;
		this.setFrozen(false);
		this.converseTicks = 0;
		this.setTarget(target);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		KnockerUtil.face(this, target.getEyePosition());
		if (this.level() instanceof ServerLevel level) {
			this.getNavigation().moveTo(target, 1.45);
		}
	}

	private void tickTerritorial(ServerLevel level) {
		this.territorialTicks--;
		this.setFrozen(false);
		ServerPlayer owner = findPlayerById(level, this.territorialPlayerId);
		LivingEntity target = this.territorialTarget;
		if (target == null || !target.isAlive() || target.isRemoved() || target.level() != level) {
			if (this.getTarget() != null) {
				this.setTarget(null);
			}
			this.getNavigation().stop();
			if (this.territorialEngaged) {
				this.territorialEngaged = false;
				if (owner != null) {
					int tier = clampTier(BondManager.getTier(owner));
					BondManager.sayPrivate(owner, Translations.pick(KnockerLang.of(owner), "mood.territorial"), tier, 2);
				}
				this.territorialTicks = Math.min(this.territorialTicks, 35);
				this.territorialProgressPos = null;
				this.territorialStuckTicks = 0;
			}
			if (this.territorialTicks <= 0) {
				endTerritorial();
				return;
			}
			if (owner != null && this.modeTicks % 5 == 0) {
				KnockerUtil.face(this, owner.getEyePosition());
			}
			return;
		}
		this.territorialEngaged = true;
		if (this.getTarget() != target) {
			this.setTarget(target);
		}
		double dist = this.distanceTo(target);
		if (dist > 40.0) {
			endTerritorial();
			return;
		}
		if (this.modeTicks % 5 == 0) {
			this.getLookControl().setLookAt(target.getX(), target.getEyeY(), target.getZ(), 30.0F, 30.0F);
		}
		if (this.modeTicks % 10 == 0 && dist > 1.8 && this.getNavigation().isDone()) {
			this.getNavigation().moveTo(target, 1.45);
		}
		if (this.modeTicks % 20 == 0) {
			if (this.territorialProgressPos == null) {
				this.territorialProgressPos = this.position();
			} else {
				double moved = this.position().distanceTo(this.territorialProgressPos);
				if (dist > 4.0 && moved < 0.8) {
					this.territorialStuckTicks += 20;
				} else {
					this.territorialStuckTicks = 0;
				}
				this.territorialProgressPos = this.position();
			}
			if (this.territorialStuckTicks >= 60) {
				// Blocked by walls or fences: silently close the distance to the intruder.
				Vec3 spot = KnockerUtil.findSafeSpot(level, target.getX() + (this.random.nextDouble() - 0.5) * 2.0,
						target.getY(), target.getZ() + (this.random.nextDouble() - 0.5) * 2.0);
				KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, target.getEyePosition());
				this.setDeltaMovement(Vec3.ZERO);
				this.resetFallDistance();
				this.territorialStuckTicks = 0;
				this.territorialProgressPos = this.position();
				this.getNavigation().moveTo(target, 1.45);
			}
		}
		if (this.territorialTicks <= 0) {
			endTerritorial();
		}
	}

	private void endTerritorial() {
		this.territorialTicks = 0;
		this.territorialPlayerId = null;
		this.territorialTarget = null;
		this.territorialEngaged = false;
		this.territorialProgressPos = null;
		this.territorialStuckTicks = 0;
		this.setTarget(null);
		this.getNavigation().stop();
		this.setFrozen(false);
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ------------------------------------------------------------------ daytime follower AI

	private void tickDayStalk(ServerLevel level) {
		if (this.expelCooldown > 0) {
			this.expelCooldown--;
		}
		ServerPlayer focus = findFocusPlayer(level, FOCUS_RADIUS);
		if (focus == null) {
			// Even when the player got far away (teleport, elytra, boat) the day stalker must
			// keep tracking it so the lost/ catch-up logic can bring it back.
			focus = findFocusPlayer(level, 4096.0);
		}
		this.focusPlayer = focus;
		if (focus == null) {
			this.getNavigation().stop();
			return;
		}

		int tier = clampTier(BondManager.getTier(focus));
		this.cachedTier = tier;
		double fleeDist = DAY_FLEE_DIST[tier];

		ServerPlayer nearestWatcher = null;
		double nearestWatcherDist = Double.MAX_VALUE;
		boolean someoneTooClose = false;
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
				continue;
			}
			double dist = Math.sqrt(player.distanceToSqr(this));
			if (dist <= fleeDist) {
				someoneTooClose = true;
			}
			boolean isWatcher = false;
			if (dist <= OBSERVATION_RANGE && isLookingAtMe(player)) {
				isWatcher = true;
			} else if (dist <= CLOSE_OBSERVATION_RANGE && player.hasLineOfSight(this)) {
				isWatcher = true;
			}
			if (isWatcher && dist < nearestWatcherDist) {
				nearestWatcherDist = dist;
				nearestWatcher = player;
			}
		}
		this.watcher = nearestWatcher;
		this.closestObservedDist = nearestWatcher != null ? nearestWatcherDist : Double.MAX_VALUE;

		if (nearestWatcher != null) {
			this.setFrozen(true);
			this.getNavigation().stop();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			KnockerUtil.face(this, nearestWatcher.getEyePosition());
			this.watchedTicks++;
			this.unseenTicks = 0;
			this.dayFollowing = false;
			this.dayLastPathTarget = null;
			this.dayLostTicks = 0;
			this.dayStuckTicks = 0;
			this.dayProgressPos = null;
			if (someoneTooClose && this.expelCooldown <= 0) {
				dayExpel(level, nearestWatcher, true);
				return;
			}
			if (this.watchedTicks >= DAY_FREEZE_LIMIT_TICKS[tier] && this.expelCooldown <= 0) {
				dayExpel(level, nearestWatcher, false);
			}
			return;
		}

		this.setFrozen(false);
		this.watchedTicks = 0;
		this.unseenTicks++;
		if (this.modeTicks % 5 == 0) {
			this.getLookControl().setLookAt(focus.getX(), focus.getEyeY(), focus.getZ(), 20.0F, 20.0F);
		}
		if (someoneTooClose && this.expelCooldown <= 0) {
			dayExpel(level, focus, true);
			return;
		}

		double dist = distanceTo(focus);
		if (!this.dayFollowing && dist > DAY_FOLLOW_START) {
			this.dayFollowing = true;
		}
		if (this.dayFollowing && dist <= DAY_FOLLOW_STOP) {
			this.dayFollowing = false;
			this.getNavigation().stop();
		}
		if (this.dayFollowing) {
			if (this.modeTicks % 10 == 0 || this.getNavigation().isDone()) {
				if (this.dayLastPathTarget == null || this.getNavigation().isDone()
						|| focus.position().distanceToSqr(this.dayLastPathTarget) > 9.0) {
					this.getNavigation().moveTo(focus, DAY_FOLLOW_SPEED);
					this.dayLastPathTarget = focus.position();
				}
			}
		} else {
			this.getNavigation().stop();
		}

		// Lost the player (too far away for too long): try a hidden catch-up teleport.
		if (dist > DAY_LOST_DISTANCE) {
			this.dayLostTicks++;
			if (this.dayLostTicks >= DAY_LOST_TICKS) {
				if (!dayCatchUp(level, focus)) {
					return;
				}
			}
		} else if (dist <= 40.0) {
			this.dayLostTicks = 0;
		}

		// Stuck while following at long range: no progress for 5 s triggers a catch-up.
		if (this.modeTicks % 20 == 0) {
			if (this.dayProgressPos == null) {
				this.dayProgressPos = this.position();
			} else {
				double moved = this.position().distanceTo(this.dayProgressPos);
				if (this.dayFollowing && dist > 28.0 && moved < 1.2) {
					this.dayStuckTicks += 20;
				} else {
					this.dayStuckTicks = 0;
				}
				this.dayProgressPos = this.position();
			}
			if (this.dayStuckTicks >= DAY_STUCK_TICKS) {
				if (!dayCatchUp(level, focus)) {
					return;
				}
				this.dayStuckTicks = 0;
				this.dayProgressPos = null;
			}
		}
	}

	/** Daytime catch-up attempt; increments the attempt counter and returns false when the visit ends. */
	private boolean dayCatchUp(ServerLevel level, ServerPlayer focus) {
		boolean ok = dayRelocate(level, focus, DAY_CATCHUP_MIN, DAY_CATCHUP_MAX);
		this.dayCatchUpAttempts++;
		this.dayLostTicks = 0;
		this.dayStuckTicks = 0;
		this.dayProgressPos = null;
		if (ok) {
			ObsessedKnocker.LOGGER.info("Day stalk: Knocker caught up with {}", focus.getName().getString());
			return true;
		}
		if (this.dayCatchUpAttempts >= DAY_MAX_CATCHUPS) {
			KnockerVisitManager.onVisitEnded(this, KnockerVisitManager.VisitEndReason.AI_FINISHED);
			return false;
		}
		return true;
	}

	/**
	 * Daytime escape: watched too long or approached. Up to MAX_DAY_ESCAPES silent hidden relocations;
	 * on the 4th attempt (or if no hidden spot exists) the visit ends silently.
	 */
	private void dayExpel(ServerLevel level, ServerPlayer player, boolean byApproach) {
		this.dayEscapes++;
		this.expelCooldown = 10;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.dayFollowing = false;
		if (this.dayEscapes <= MAX_DAY_ESCAPES) {
			ServerPlayer center = this.focusPlayer != null && this.focusPlayer.isAlive() && this.focusPlayer.level() == level
					? this.focusPlayer : player;
			if (dayRelocate(level, center, DAY_RELOCATE_MIN, DAY_RELOCATE_MAX)) {
				ObsessedKnocker.LOGGER.info("Day stalk: Knocker escaped ({}/{})", this.dayEscapes, MAX_DAY_ESCAPES);
				return;
			}
		}
		KnockerVisitManager.onScaredAway(this);
	}

	private boolean dayRelocate(ServerLevel level, ServerPlayer focus, double minDist, double maxDist) {
		BlockPos anchor = findHiddenAnchor(level, focus, minDist, maxDist);
		if (anchor == null) {
			// Open terrain fallback (e.g. plains/desert with no cover): still land outside the view cone.
			anchor = findOutOfViewAnchor(level, focus, minDist, maxDist);
		}
		if (anchor == null) {
			return false;
		}
		if (!silentTeleportToAnchor(level, anchor, focus)) {
			return false;
		}
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.dayFollowing = false;
		this.dayLostTicks = 0;
		this.dayStuckTicks = 0;
		this.dayLastPathTarget = null;
		this.dayProgressPos = null;
		this.getNavigation().stop();
		return true;
	}

	private void triggerJumpscare(ServerLevel level, ServerPlayer focus, int tier, long now) {
		Vec3 view = focus.getViewVector(1.0F);
		double flat = Math.sqrt(view.x * view.x + view.z * view.z);
		if (flat < 1.0E-4) {
			flat = 1.0;
		}
		double dirX = view.x / flat;
		double dirZ = view.z / flat;
		Vec3 spot = KnockerUtil.findSafeSpot(level, focus.getX() + dirX * JUMPSCARE_DISTANCE, focus.getY(),
				focus.getZ() + dirZ * JUMPSCARE_DISTANCE);
		KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, focus.getEyePosition());
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_SCARE, SoundSource.HOSTILE, 1.0F, 1.0F, 12.0);
		BondManager.say(focus, Translations.pick(KnockerLang.of(focus), "lines.jumpscare"), tier);
		StalkManager.markJumpscare(focus, now);
		this.jumpscareDoneThisVisit = true;
		this.jumpscareLingerTicks = JUMPSCARE_LINGER_TICKS;
		this.setFrozen(true);
		this.getNavigation().stop();
		KnockerUtil.face(this, focus.getEyePosition());
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
	}

	private void tickJumpscareLinger(ServerLevel level) {
		this.jumpscareLingerTicks--;
		this.setFrozen(true);
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		ServerPlayer target = this.focusPlayer;
		if (target == null || !target.isAlive() || target.level() != level) {
			target = findFocusPlayer(level, FOCUS_RADIUS);
			this.focusPlayer = target;
		}
		if (target != null) {
			KnockerUtil.face(this, target.getEyePosition());
		}
		if (this.jumpscareLingerTicks > 0) {
			return;
		}
		if (KnockerVisitManager.isNaturalVisit(this)) {
			KnockerVisitManager.onVisitEnded(this, KnockerVisitManager.VisitEndReason.AI_FINISHED);
			return;
		}
		// Bypass (menu) Knockers: turn invisible and reappear far behind the player.
		this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false));
		if (target != null) {
			repositionBehind(target, 24.0);
		}
		this.setFrozen(false);
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.lastRelocateTick = KnockerUtil.absoluteTime(level);
	}

	/**
	 * Called when a player watches the Knocker for too long (byApproach = false) or walks
	 * too close while watching it (byApproach = true).
	 */
	private void expel(ServerLevel level, ServerPlayer watcher, boolean byApproach) {
		this.spookedCount++;
		this.expelCooldown = 10;
		boolean nearWatcher = watcher != null && this.distanceTo(watcher) <= VANISH_WHISTLE_RANGE;
		ServerPlayer center = this.focusPlayer != null && this.focusPlayer.isAlive() && this.focusPlayer.level() == level
				? this.focusPlayer : watcher;

		if (KnockerVisitManager.isNaturalVisit(this)) {
			int tier = center != null ? clampTier(BondManager.getTier(center)) : 0;
			if (!byApproach && tier >= 2 && this.spookedCount == 1 && this.random.nextDouble() < REENGAGE_CHANCE) {
				// One-time re-engagement: blink silently to a far hidden spot instead of ending the visit.
				BlockPos far = center != null ? findHiddenAnchor(level, center, REENGAGE_MIN_DIST, REENGAGE_MAX_DIST) : null;
				if (far != null && silentTeleportToAnchor(level, far, center)) {
					this.lurkAnchor = far;
					this.anchorFocusPos = center.position();
					this.lastRelocateTick = KnockerUtil.absoluteTime(level);
					this.watchedTicks = 0;
					this.unseenTicks = 0;
					this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
					this.setFrozen(false);
					this.watcher = null;
					return;
				}
			}
			// Silent disappearance: the natural visit ends here.
			playVanishWhistle(level, nearWatcher);
			KnockerVisitManager.onScaredAway(this);
			return;
		}

		// Bypass Knockers do not end their visit: blink to a far hidden spot if one exists, else stay put.
		if (center == null) {
			return;
		}
		BlockPos far = findHiddenAnchor(level, center, REENGAGE_MIN_DIST, REENGAGE_MAX_DIST);
		if (far != null) {
			playVanishWhistle(level, nearWatcher);
			if (silentTeleportToAnchor(level, far, center)) {
				this.lurkAnchor = far;
				this.anchorFocusPos = center.position();
				this.lastRelocateTick = KnockerUtil.absoluteTime(level);
				this.watchedTicks = 0;
				this.unseenTicks = 0;
				this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
				this.setFrozen(false);
				this.watcher = null;
			}
		}
	}

	private void playVanishWhistle(ServerLevel level, boolean nearWatcher) {
		if (nearWatcher) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_WHISTLE, SoundSource.AMBIENT, 0.2F, 1.4F, 6.0);
		}
	}

	/**
	 * Silent (no sound, no particles) teleport to a lurk anchor, arriving while facing the focus.
	 */
	private boolean silentTeleportToAnchor(ServerLevel level, BlockPos anchor, ServerPlayer focus) {
		double x = anchor.getX() + 0.5;
		double y = anchor.getY();
		double z = anchor.getZ() + 0.5;
		Vec3 lookAt = focus != null ? focus.getEyePosition() : new Vec3(x, y + this.getEyeHeight(), z + 1.0);
		this.getNavigation().stop();
		boolean ok = KnockerUtil.teleportAndFace(this, x, y, z, lookAt);
		if (ok) {
			this.setDeltaMovement(Vec3.ZERO);
			this.resetFallDistance();
		}
		return ok;
	}

	/**
	 * Samples hidden destinations in the distance band around the focus player.
	 * A valid destination must be hidden from every survival player (no clear line of sight),
	 * behind or beside the focus view, on free ground and within player Y +- 10.
	 * Returns null when no candidate satisfies the rules.
	 */
	private BlockPos findHiddenAnchor(ServerLevel level, ServerPlayer focus, double minDist, double maxDist) {
		return findAnchor(level, focus, minDist, maxDist, true);
	}

	/**
	 * Same sampling as {@link #findHiddenAnchor} but without the line-of-sight requirement:
	 * used as a daytime fallback so escapes/catch-ups also work in open terrain. The candidate
	 * is still outside the player's view cone, so the teleport is never seen on screen.
	 */
	private BlockPos findOutOfViewAnchor(ServerLevel level, ServerPlayer focus, double minDist, double maxDist) {
		return findAnchor(level, focus, minDist, maxDist, false);
	}

	private BlockPos findAnchor(ServerLevel level, ServerPlayer focus, double minDist, double maxDist, boolean requireHidden) {
		if (focus == null || focus.level() != level) {
			return null;
		}
		Vec3 view = focus.getViewVector(1.0F);
		double viewLength = Math.sqrt(view.x * view.x + view.z * view.z);
		double viewX = viewLength > 1.0E-4 ? view.x / viewLength : 0.0;
		double viewZ = viewLength > 1.0E-4 ? view.z / viewLength : 1.0;
		double focusY = focus.getY();

		BlockPos best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (int i = 0; i < ANCHOR_SAMPLES; i++) {
			double angle = this.random.nextDouble() * Math.PI * 2.0;
			double dist = minDist + this.random.nextDouble() * Math.max(0.0, maxDist - minDist);
			int x = Mth.floor(focus.getX() + Math.cos(angle) * dist);
			int z = Mth.floor(focus.getZ() + Math.sin(angle) * dist);
			if (!level.isLoaded(new BlockPos(x, focus.getBlockY(), z))) {
				continue;
			}

			Vec3 spot = KnockerUtil.findSurfaceSpot(level, x, z);
			if (spot == null || Math.abs(spot.y - focusY) > 10.0) {
				int targetY = Mth.floor(focusY) + this.random.nextInt(21) - 10;
				spot = KnockerUtil.findSafeSpot(level, x + 0.5, targetY, z + 0.5);
			}
			if (spot == null || Math.abs(spot.y - focusY) > 10.5) {
				continue;
			}
			BlockPos feet = BlockPos.containing(spot.x, spot.y, spot.z);
			if (!KnockerUtil.isFree(level, feet) || !level.getFluidState(feet).isEmpty()) {
				continue;
			}
			BlockPos below = feet.below();
			if (level.getBlockState(below).getCollisionShape(level, below).isEmpty()) {
				continue;
			}
			double dx = spot.x - focus.getX();
			double dz = spot.z - focus.getZ();
			double horizontal = Math.sqrt(dx * dx + dz * dz);
			if (horizontal < 1.0E-3 || horizontal < minDist - 1.5 || horizontal > maxDist + 1.5) {
				continue;
			}
			double dot = (viewX * dx + viewZ * dz) / horizontal;
			double dotLimit = horizontal < 16.0 ? -0.15 : 0.10;
			if (dot >= dotLimit) {
				continue;
			}
			if (requireHidden && !isHiddenFromAllPlayers(level, feet)) {
				continue;
			}
			// Prefer spots well behind the player's view and in the dark.
			int light = level.getMaxLocalRawBrightness(feet);
			double score = -dot * 1.2 - light * 0.04 + (horizontal / Math.max(1.0, maxDist)) * 0.25 + this.random.nextDouble() * 0.15;
			if (score > bestScore) {
				bestScore = score;
				best = feet;
			}
		}
		return best;
	}

	private boolean isHiddenFromAllPlayers(ServerLevel level, BlockPos feet) {
		Vec3 toEye = new Vec3(feet.getX() + 0.5, feet.getY() + this.getEyeHeight(), feet.getZ() + 0.5);
		for (ServerPlayer player : level.players()) {
			if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
				continue;
			}
			if (hasClearLineOfSight(level, player.getEyePosition(), toEye)) {
				return false;
			}
		}
		return true;
	}

	private boolean hasClearLineOfSight(ServerLevel level, Vec3 fromEye, Vec3 toEye) {
		BlockHitResult hit = level.clip(new ClipContext(fromEye, toEye, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
		return hit.getType() == HitResult.Type.MISS;
	}

	// ------------------------------------------------------------------ physical contact / space control / gestures

	/** Visual overlay reactions that do not replace the current routine: head tilt on jumps, crouch imitation. */
	private void tickVisualReactions(ServerLevel level) {
		if (this.sneakReactCooldown > 0) {
			this.sneakReactCooldown--;
		}
		if (this.headTiltCooldown > 0) {
			this.headTiltCooldown--;
		}
		if (this.headTiltTicks > 0) {
			this.headTiltTicks--;
		}
		int syncedTilt = Math.max(0, Math.min(20, this.headTiltTicks));
		if (this.getHeadTiltTicks() != syncedTilt) {
			this.entityData.set(DATA_HEAD_TILT, syncedTilt);
		}
		boolean canImitate = this.mode == KnockerMode.STALK && !this.hasActiveMood() && this.converseTicks <= 0 && !this.isInvisible();
		if (this.sneakImitateTicks > 0) {
			this.sneakImitateTicks--;
			boolean someoneCrouching = false;
			if (canImitate) {
				for (ServerPlayer p : level.players()) {
					if (p.isAlive() && !p.isSpectator() && !p.isCreative() && p.isCrouching()
							&& p.distanceToSqr(this) <= 24.0 * 24.0) {
						someoneCrouching = true;
						break;
					}
				}
			}
			if (someoneCrouching) {
				if (this.sneakImitateTicks < 8) {
					this.sneakImitateTicks = 8;
				}
				if (this.getPose() != Pose.CROUCHING) {
					this.setPose(Pose.CROUCHING);
				}
			} else {
				this.sneakImitateTicks = Math.min(this.sneakImitateTicks, 6);
			}
			if (this.sneakImitateTicks <= 0) {
				this.sneakImitateTicks = 0;
				if (this.getPose() == Pose.CROUCHING) {
					this.setPose(Pose.STANDING);
				}
			}
		} else if (this.getPose() == Pose.CROUCHING) {
			this.setPose(Pose.STANDING);
		}
	}

	/** Gesture reaction: imitates the player crouching; stays crouched while the player keeps sneaking. */
	public void startSneakImitation() {
		if (this.mode != KnockerMode.STALK || this.hasActiveMood() || this.converseTicks > 0 || this.isInvisible()) {
			return;
		}
		if (this.sneakReactCooldown > 0) {
			return;
		}
		this.sneakReactCooldown = 40;
		this.sneakImitateTicks = SNEAK_IMITATE_TICKS;
		this.setPose(Pose.CROUCHING);
	}

	/** Gesture reaction: tilts its head to one side when the player jumps nearby. */
	public void startHeadTilt() {
		if (this.mode != KnockerMode.STALK || this.headTiltCooldown > 0) {
			return;
		}
		this.headTiltCooldown = 15;
		this.headTiltTicks = HEAD_TILT_TICKS;
	}

	/** Dot product between the player's view and the direction from their eyes to this Knocker. */
	public double playerLookingDot(ServerPlayer player) {
		Vec3 eye = player.getEyePosition();
		Vec3 toMe = this.position().add(0.0, this.getBbHeight() * 0.55, 0.0).subtract(eye);
		double len = toMe.length();
		if (len < 0.05) {
			return 1.0;
		}
		Vec3 view = player.getViewVector(1.0F);
		return (view.x * toMe.x + view.y * toMe.y + view.z * toMe.z) / len;
	}

	/** True when the Knocker's gaze points roughly at the player (face-to-face checks). */
	public boolean isFacingPlayer(ServerPlayer player) {
		Vec3 toPlayer = player.getEyePosition().subtract(this.getEyePosition());
		double len = toPlayer.length();
		if (len < 0.05) {
			return true;
		}
		Vec3 view = this.getViewVector(1.0F);
		return (view.x * toPlayer.x + view.y * toPlayer.y + view.z * toPlayer.z) / len > 0.5;
	}

	public static boolean holdsWeapon(ServerPlayer player) {
		ItemStack main = player.getMainHandItem();
		return main.is(net.minecraft.tags.ItemTags.SWORDS) || main.is(net.minecraft.tags.ItemTags.AXES);
	}

	public static boolean isSheathed(ServerPlayer player) {
		return !holdsWeapon(player);
	}

	// ---- blocking a doorway / narrow passage ----

	public void startBlocking(ServerPlayer player, Vec3 spot) {
		if (player == null || spot == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)
				|| this.hasActiveMood() || this.converseTicks > 0) {
			return;
		}
		this.blockingTicks = BLOCK_TICKS;
		this.blockingStartTicks = BLOCK_TICKS;
		this.blockingPlayerId = player.getUUID();
		this.blockingSteppingAside = false;
		this.blockingQuietTicks = 0;
		this.blockingSideTarget = null;
		this.blockingLastPlayerPos = player.position();
		this.setFrozen(false);
		this.setPose(Pose.STANDING);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.converseTicks = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition());
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		KnockerUtil.face(this, player.getEyePosition());
		int tier = clampTier(BondManager.getTier(player));
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.block"), tier, 5);
	}

	private void tickBlocking(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.blockingPlayerId);
		if (player == null) {
			endBlocking();
			return;
		}
		this.blockingTicks--;
		this.setFrozen(false);
		if (!this.blockingSteppingAside) {
			this.getNavigation().stop();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			if (this.modeTicks % 3 == 0) {
				KnockerUtil.face(this, player.getEyePosition());
			}
			double dist = this.distanceTo(player);
			Vec3 last = this.blockingLastPlayerPos;
			double moved = last == null ? 0.0 : Math.sqrt(player.distanceToSqr(last));
			this.blockingLastPlayerPos = player.position();
			// Cheap facing dot first: when it already proves the player is looking, skip the raycasts.
			boolean looking = this.playerLookingDot(player) > 0.72 || this.isLookingAtMe(player);
			boolean still = moved < 0.035;
			if (dist <= 4.6 && looking && still) {
				this.blockingQuietTicks++;
			} else {
				this.blockingQuietTicks = Math.max(0, this.blockingQuietTicks - 2);
			}
			int tier = clampTier(BondManager.getTier(player));
			if (this.blockingQuietTicks >= BLOCK_QUIET_TICKS[tier]) {
				beginStepAside(level, player);
				return;
			}
			if (dist > 3.6 || this.blockingTicks <= 0) {
				endBlocking();
			}
		} else {
			// Slides sideways slowly (direct, smooth and reliable even in tight door frames).
			Vec3 target = this.blockingSideTarget;
			if (target == null || this.blockingTicks <= 0) {
				endBlocking();
				return;
			}
			double dx = target.x - this.getX();
			double dz = target.z - this.getZ();
			double rem = Math.sqrt(dx * dx + dz * dz);
			if (rem <= 0.08) {
				endBlocking();
				return;
			}
			double step = Math.min(0.05, rem);
			double nx = this.getX() + dx / rem * step;
			double nz = this.getZ() + dz / rem * step;
			BlockPos dest = BlockPos.containing(nx, this.getY(), nz);
			if (KnockerUtil.isFree(level, dest)) {
				this.teleportTo(level, nx, this.getY(), nz, Collections.emptySet(), this.getYRot(), 0.0F, true);
				this.setDeltaMovement(Vec3.ZERO);
			}
			KnockerUtil.face(this, player.getEyePosition());
		}
	}

	private void beginStepAside(ServerLevel level, ServerPlayer player) {
		this.blockingSteppingAside = true;
		this.blockingTicks = 90;
		this.blockingQuietTicks = 0;
		Vec3 fromPlayer = this.position().subtract(player.position());
		double dx = fromPlayer.x;
		double dz = fromPlayer.z;
		double flat = Math.sqrt(dx * dx + dz * dz);
		if (flat < 0.1) {
			dx = 1.0;
			dz = 0.0;
			flat = 1.0;
		}
		// Perpendicular to the player -> Knocker line: steps sideways, out of the passage.
		double perpX = -dz / flat;
		double perpZ = dx / flat;
		Vec3 spot = null;
		for (int sign : new int[]{1, -1}) {
			for (double step : new double[]{1.7, 2.2}) {
				Vec3 candidate = KnockerUtil.findSafeSpot(level, this.getX() + perpX * sign * step, this.getY(),
						this.getZ() + perpZ * sign * step);
				if (horizontalDistance(candidate, this.position()) >= 1.2) {
					spot = candidate;
					break;
				}
			}
			if (spot != null) {
				break;
			}
		}
		this.blockingSideTarget = spot != null ? spot : this.position();
		this.getNavigation().stop();
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.6F, 1.1F, 8.0);
	}

	private void endBlocking() {
		this.blockingTicks = 0;
		this.blockingPlayerId = null;
		this.blockingSteppingAside = false;
		this.blockingQuietTicks = 0;
		this.blockingStartTicks = 0;
		this.blockingSideTarget = null;
		this.blockingLastPlayerPos = null;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- shoulder shove + forced camera turn ----

	public void startShoulderShove(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)) {
			return;
		}
		this.clearMoodState();
		this.setPose(Pose.STANDING);
		this.shoveTicks = SHOVE_TICKS;
		this.shovePlayerId = player.getUUID();
		this.shoveApplied = false;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.converseTicks = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		repositionBehind(player, 1.15);
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		KnockerUtil.face(this, player.getEyePosition());
		this.getNavigation().stop();
		if (this.level() instanceof ServerLevel level) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_BREATH, SoundSource.AMBIENT, 0.35F, 0.9F, 8.0);
		}
	}

	private void tickShoulderShove(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.shovePlayerId);
		if (player == null) {
			clearShove();
			return;
		}
		this.shoveTicks--;
		this.setFrozen(false);
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		KnockerUtil.face(this, player.getEyePosition());
		if (!this.shoveApplied && this.shoveTicks <= 8) {
			this.shoveApplied = true;
			applyShoulderShove(level, player);
		}
		if (this.shoveTicks <= 0) {
			this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
			repositionBehind(player, 22.0);
			clearShove();
		}
	}

	private void applyShoulderShove(ServerLevel level, ServerPlayer player) {
		int tier = clampTier(BondManager.getTier(player));
		// 1) Slight forced camera turn towards the Knocker.
		float[] look = KnockerUtil.rotationTowards(player.getEyePosition(), this.getEyePosition());
		float yawDelta = Mth.wrapDegrees(look[0] - player.getYRot());
		float turn = Math.max(-75.0F, Math.min(75.0F, yawDelta * 0.55F));
		float newYaw = player.getYRot() + turn;
		float newPitch = Mth.lerp(0.35F, player.getXRot(), look[1]);
		player.teleportTo(level, player.getX(), player.getY(), player.getZ(), Collections.emptySet(), newYaw, newPitch, true);
		// 2) Small dry shove on the shoulder away from the Knocker.
		Vec3 away = player.position().subtract(this.position());
		double flat = Math.sqrt(away.x * away.x + away.z * away.z);
		double nx = flat > 0.05 ? away.x / flat : 0.0;
		double nz = flat > 0.05 ? away.z / flat : 1.0;
		player.push(nx * 0.5, 0.16, nz * 0.5);
		if (player.connection != null) {
			player.connection.send(new ClientboundSetEntityMotionPacket(player));
		}
		// 3) Dull thud + whisper: "look at me when I'm talking to you".
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.0F, 0.82F, 14.0);
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_IDLE, SoundSource.AMBIENT, 0.45F, 0.8F, 10.0);
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.lookAtMe"), tier, 0);
	}

	private void clearShove() {
		this.shoveTicks = 0;
		this.shovePlayerId = null;
		this.shoveApplied = false;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- "glued to your back" close shadowing ----

	public void startShade(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)
				|| this.hasActiveMood() || this.converseTicks > 0) {
			return;
		}
		this.shadeTicks = SHADE_TICKS;
		this.shadeStartTicks = SHADE_TICKS;
		this.shadePlayerId = player.getUUID();
		this.shadeCaughtTicks = 0;
		this.shadeLastYaw = player.getYRot();
		this.setFrozen(false);
		this.setPose(Pose.STANDING);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		if (!snapBehindForShade((ServerLevel) this.level(), player)) {
			endShade((ServerLevel) this.level(), player, false);
		}
	}

	private boolean snapBehindForShade(ServerLevel level, ServerPlayer player) {
		Vec3 view = player.getViewVector(1.0F);
		double flat = Math.sqrt(view.x * view.x + view.z * view.z);
		if (flat < 1.0E-4) {
			flat = 1.0;
		}
		double bx = player.getX() - (view.x / flat) * 1.05;
		double bz = player.getZ() - (view.z / flat) * 1.05;
		Vec3 raw = new Vec3(bx, player.getY(), bz);
		BlockPos rawBlock = BlockPos.containing(bx, player.getY(), bz);
		BlockPos rawBelow = rawBlock.below();
		Vec3 spot;
		if (KnockerUtil.isFree(level, rawBlock) && !level.getBlockState(rawBelow).getCollisionShape(level, rawBelow).isEmpty()) {
			spot = raw;
		} else {
			spot = KnockerUtil.findSafeSpot(level, bx, player.getY(), bz);
			if (horizontalDistance(spot, raw) > 2.4) {
				return false;
			}
		}
		if (!this.teleportTo(level, spot.x, spot.y, spot.z, Collections.emptySet(), player.getYRot(), 0.0F, true)) {
			return false;
		}
		this.setYHeadRot(player.getYRot());
		this.setYBodyRot(player.getYRot());
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		return true;
	}

	private void tickShade(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.shadePlayerId);
		if (player == null) {
			endShade(level, null, false);
			return;
		}
		this.shadeTicks--;
		this.setFrozen(false);
		this.getNavigation().stop();
		if (this.shadeCaughtTicks > 0) {
			this.shadeCaughtTicks--;
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			KnockerUtil.face(this, player.getEyePosition());
			if (this.shadeCaughtTicks <= 0) {
				stepBackAfterShade(level, player);
			}
			return;
		}
		float yawNow = player.getYRot();
		float yawDelta = Math.abs(Mth.wrapDegrees(yawNow - this.shadeLastYaw));
		this.shadeLastYaw = yawNow;
		double dot = this.playerLookingDot(player);
		// Cheap dot/yaw conditions first; only if none already catches him do we run the aim check.
		boolean caught = (yawDelta > 12.0F && dot > -0.15)
				|| (dot > 0.30 && this.distanceTo(player) <= 5.5 && player.hasLineOfSight(this))
				|| this.isLookingAtMe(player);
		if (caught) {
			// Spotted: for a fraction of a second he stays put... then takes a step back.
			this.shadeCaughtTicks = 5 + this.random.nextInt(4);
			this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
			KnockerUtil.face(this, player.getEyePosition());
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_WHISTLE, SoundSource.AMBIENT, 0.2F, 1.5F, 6.0);
			return;
		}
		Vec3 view = player.getViewVector(1.0F);
		double flat = Math.sqrt(view.x * view.x + view.z * view.z);
		if (flat < 1.0E-4) {
			flat = 1.0;
		}
		double bx = player.getX() - (view.x / flat) * 1.05;
		double bz = player.getZ() - (view.z / flat) * 1.05;
		Vec3 raw = new Vec3(bx, player.getY(), bz);
		Vec3 desired;
		BlockPos rawBlock = BlockPos.containing(bx, player.getY(), bz);
		BlockPos rawBelow = rawBlock.below();
		if (KnockerUtil.isFree(level, rawBlock) && !level.getBlockState(rawBelow).getCollisionShape(level, rawBelow).isEmpty()) {
			// Exact spot one block behind the player (no block-center snapping while walking).
			desired = raw;
		} else {
			desired = KnockerUtil.findSafeSpot(level, bx, player.getY(), bz);
			if (horizontalDistance(desired, raw) > 2.4) {
				// A wall or closed door got between the player and his spot: he loses the trail.
				endShade(level, player, false);
				return;
			}
		}
		if (desired.distanceToSqr(this.position()) > 0.03) {
			this.teleportTo(level, desired.x, desired.y, desired.z, Collections.emptySet(), player.getYRot(), 0.0F, true);
			this.resetFallDistance();
		}
		this.setYRot(player.getYRot());
		this.setYHeadRot(player.getYRot());
		this.setYBodyRot(player.getYRot());
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		if (this.shadeTicks <= 0) {
			endShade(level, player, false);
		}
	}

	private void stepBackAfterShade(ServerLevel level, ServerPlayer player) {
		Vec3 away = this.position().subtract(player.position());
		double flat = Math.sqrt(away.x * away.x + away.z * away.z);
		double nx = flat > 0.05 ? away.x / flat : 0.0;
		double nz = flat > 0.05 ? away.z / flat : 1.0;
		Vec3 spot = KnockerUtil.findSafeSpot(level, this.getX() + nx * 2.8, this.getY(), this.getZ() + nz * 2.8);
		KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition());
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.8F, 1.1F, 10.0);
		this.shadeTicks = 0;
		this.shadePlayerId = null;
		this.shadeCaughtTicks = 0;
		this.shadeStartTicks = 0;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	private void endShade(ServerLevel level, ServerPlayer player, boolean caught) {
		this.shadeTicks = 0;
		this.shadePlayerId = null;
		this.shadeCaughtTicks = 0;
		this.shadeStartTicks = 0;
		if (player != null) {
			this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 25, 0, false, false));
			this.repositionBehind(player, 14.0);
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_WHISTLE, SoundSource.AMBIENT, 0.2F, 1.4F, 6.0);
		}
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- creeping closer when ignored ----

	public void startCreeping(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)
				|| this.hasActiveMood() || this.converseTicks > 0) {
			return;
		}
		this.creepTicks = CREEP_TICKS;
		this.creepPlayerId = player.getUUID();
		this.setFrozen(false);
		this.setPose(Pose.STANDING);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
	}

	private void tickCreeping(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.creepPlayerId);
		if (player == null) {
			endCreeping();
			return;
		}
		this.creepTicks--;
		this.setFrozen(false);
		double dist = this.distanceTo(player);
		boolean noticed = (this.playerLookingDot(player) > 0.25 && dist <= 14.0 && player.hasLineOfSight(this))
				|| this.isLookingAtMe(player);
		if (noticed) {
			// You looked at him: the creeping ends and the normal stalking rules apply from here.
			this.creepTicks = 0;
			this.creepPlayerId = null;
			this.lurkAnchor = null;
			this.anchorFocusPos = null;
			this.watchedTicks = 0;
			this.unseenTicks = 0;
			this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
			this.expelCooldown = 0;
			return;
		}
		if (dist <= 2.9) {
			this.getNavigation().stop();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			if (this.modeTicks % 5 == 0) {
				KnockerUtil.face(this, player.getEyePosition());
			}
		} else if (this.modeTicks % 10 == 0) {
			Vec3 view = player.getViewVector(1.0F);
			double flat = Math.sqrt(view.x * view.x + view.z * view.z);
			if (flat < 1.0E-4) {
				flat = 1.0;
			}
			double bx = player.getX() - (view.x / flat) * 2.5;
			double bz = player.getZ() - (view.z / flat) * 2.5;
			Vec3 spot = KnockerUtil.findSafeSpot(level, bx, player.getY(), bz);
			this.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.05);
			if (this.modeTicks % 20 == 0) {
				KnockerUtil.face(this, player.getEyePosition());
			}
		}
		if (this.creepTicks <= 0) {
			endCreeping();
		}
	}

	private void endCreeping() {
		this.creepTicks = 0;
		this.creepPlayerId = null;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- "forced exchange": slow approach with a fake gift ----

	private static ItemStack rollOfferItem(net.minecraft.util.RandomSource random) {
		Item[] pool = {Items.GOLDEN_APPLE, Items.MUSIC_DISC_CAT, Items.MUSIC_DISC_13, Items.MUSIC_DISC_PIGSTEP,
				Items.MUSIC_DISC_RELIC, Items.IRON_INGOT, Items.GOLD_INGOT, Items.EMERALD, Items.DIAMOND,
				Items.AMETHYST_SHARD, Items.LAPIS_LAZULI, Items.ENDER_PEARL, Items.HONEY_BOTTLE, Items.RABBIT_FOOT,
				Items.NAUTILUS_SHELL, Items.GOLD_NUGGET};
		return new ItemStack(pool[random.nextInt(pool.length)]);
	}

	public void startOffer(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)
				|| this.hasActiveMood() || this.converseTicks > 0 || !this.getMainHandItem().isEmpty()) {
			return;
		}
		this.offerSavedHand = this.getMainHandItem().copy();
		this.setItemSlot(EquipmentSlot.MAINHAND, rollOfferItem(this.random));
		this.offerTicks = OFFER_TICKS;
		this.offerPlayerId = player.getUUID();
		this.offerResolved = false;
		this.setFrozen(false);
		this.setPose(Pose.STANDING);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		KnockerUtil.face(this, player.getEyePosition());
		if (this.level() instanceof ServerLevel level) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_IDLE, SoundSource.HOSTILE, 0.35F, 1.1F, 10.0);
		}
	}

	private void tickOffer(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.offerPlayerId);
		if (player == null) {
			endOfferInternal();
			return;
		}
		this.offerTicks--;
		this.setFrozen(false);
		double dist = this.distanceTo(player);
		if (dist > 40.0) {
			endOfferInternal();
			return;
		}
		if (this.modeTicks % 4 == 0) {
			KnockerUtil.face(this, player.getEyePosition());
		}
		if (dist > OFFER_STOP_DIST) {
			if (this.modeTicks % 20 == 0 || this.getNavigation().isDone()) {
				this.getNavigation().moveTo(player, 0.9);
			}
		} else {
			this.getNavigation().stop();
			Vec3 delta = this.getDeltaMovement();
			this.setDeltaMovement(0.0, delta.y, 0.0);
			if (dist <= 1.75) {
				this.springOfferTrap(level, player);
				return;
			}
		}
		if (this.offerTicks <= 0) {
			this.withdrawOffer(level, player);
		}
	}

	/** Springs the fake gift: the Knocker vanishes and leaves a short curse (blindness / slowness) instead. */
	private void springOfferTrap(ServerLevel level, ServerPlayer player) {
		if (this.offerResolved) {
			return;
		}
		this.offerResolved = true;
		int tier = clampTier(BondManager.getTier(player));
		this.setItemSlot(EquipmentSlot.MAINHAND, this.offerSavedHand.copy());
		level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 14, 0.25, 0.4, 0.25, 0.02);
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.0F, 1.1F, 14.0);
		if (this.random.nextBoolean()) {
			player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 24, 0, false, false));
		} else {
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 1, false, false));
		}
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.offerTrap"), tier, 0);
		this.repositionBehind(player, 22.0);
		this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
		endOfferInternal();
	}

	/** The player ignored the offered item: he takes it back, a bit offended (small bond penalty). */
	private void withdrawOffer(ServerLevel level, ServerPlayer player) {
		this.setItemSlot(EquipmentSlot.MAINHAND, this.offerSavedHand.copy());
		level.sendParticles(ParticleTypes.POOF, this.getX(), this.getY() + 1.0, this.getZ(), 10, 0.2, 0.3, 0.2, 0.02);
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.8F, 0.9F, 12.0);
		BondManager.addBond(player, -1);
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.offerRefused"),
				clampTier(BondManager.getTier(player)), 0);
		this.repositionBehind(player, 18.0);
		this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 25, 0, false, false));
		endOfferInternal();
	}

	private void endOfferInternal() {
		this.setItemSlot(EquipmentSlot.MAINHAND, this.offerSavedHand.copy());
		this.offerSavedHand = ItemStack.EMPTY;
		this.offerTicks = 0;
		this.offerPlayerId = null;
		this.offerResolved = false;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
	}

	// ---- calm / eerily polite when treated gently ----

	public void startPolite(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this) || this.converseTicks > 0) {
			return;
		}
		if (this.hasActiveMood() && this.spiteTicks <= 0) {
			return;
		}
		this.clearMoodState();
		this.setPose(Pose.STANDING);
		this.politeTicks = POLITE_TICKS;
		this.politePlayerId = player.getUUID();
		this.politeSoundTimer = 30;
		this.politeWalkTarget = null;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.converseTicks = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		KnockerUtil.face(this, player.getEyePosition());
		int tier = clampTier(BondManager.getTier(player));
		BondManager.addBond(player, 2);
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.polite"), tier, 6);
	}

	private void tickPolite(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.politePlayerId);
		if (player == null) {
			endPolite(level, null);
			return;
		}
		this.politeTicks--;
		this.setFrozen(false);
		this.getNavigation().stop();
		this.setDeltaMovement(0.0, this.getDeltaMovement().y, 0.0);
		if (this.politeSoundTimer > 0) {
			this.politeSoundTimer--;
		}
		if (this.politeSoundTimer <= 0) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_IDLE, SoundSource.AMBIENT, 0.25F, 1.05F, 8.0);
			this.politeSoundTimer = 70 + this.random.nextInt(50);
		}
		double dist = this.distanceTo(player);
		if (dist < 2.0 && this.modeTicks % 2 == 0) {
			// Too close: slowly and politely takes a step back (calm, unhurried slide away from the player).
			Vec3 away = this.position().subtract(player.position());
			double flat = Math.sqrt(away.x * away.x + away.z * away.z);
			double nx = flat > 0.05 ? away.x / flat : 1.0;
			double nz = flat > 0.05 ? away.z / flat : 0.0;
			double step = Math.min(0.055, 2.05 - dist);
			double toX = this.getX() + nx * step;
			double toZ = this.getZ() + nz * step;
			BlockPos dest = BlockPos.containing(toX, this.getY(), toZ);
			if (KnockerUtil.isFree(level, dest)) {
				this.teleportTo(level, toX, this.getY(), toZ, Collections.emptySet(), this.getYRot(), 0.0F, true);
				this.setDeltaMovement(Vec3.ZERO);
			}
		}
		KnockerUtil.face(this, player.getEyePosition());
		if (this.politeTicks <= 0) {
			endPolite(level, player);
		}
	}

	private void endPolite(ServerLevel level, ServerPlayer player) {
		this.politeTicks = 0;
		this.politePlayerId = null;
		this.politeSoundTimer = 0;
		this.politeWalkTarget = null;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
		if (!KnockerVisitManager.isNaturalVisit(this) && player != null && player.level() == this.level()) {
			this.converseTicks = Math.max(this.converseTicks, 60);
			KnockerUtil.face(this, player.getEyePosition());
		}
	}

	// ---- punishment for turning your back / running away ----

	public void startSpite(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)) {
			return;
		}
		this.clearMoodState();
		this.setPose(Pose.STANDING);
		this.spiteTicks = SPITE_TICKS;
		this.spitePhase = 0;
		this.spiteKnockTimer = 0;
		this.spitePlayerId = player.getUUID();
		this.spiteQuietTicks = 0;
		this.spiteAppeared = false;
		this.spiteLastPlayerPos = player.position();
		this.setFrozen(false);
		this.getNavigation().stop();
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watcher = null;
		this.expelCooldown = 0;
		this.converseTicks = 0;
		this.offendWatchPlayerId = null;
		this.offendRolled = true;
		// Starts right behind the player, knocking on the walls around them.
		repositionBehind(player, 3.0);
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		int tier = clampTier(BondManager.getTier(player));
		BondManager.addBond(player, -2);
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.spite"), tier, 4);
		if (this.level() instanceof ServerLevel level) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.1F, 0.9F, 16.0);
		}
	}

	private void tickSpite(ServerLevel level) {
		ServerPlayer player = findPlayerById(level, this.spitePlayerId);
		if (player == null) {
			endSpite(level, null, false);
			return;
		}
		this.spiteTicks--;
		this.setFrozen(false);
		this.getNavigation().stop();
		Vec3 delta = this.getDeltaMovement();
		this.setDeltaMovement(0.0, delta.y, 0.0);
		if (this.spitePhase == 0) {
			if (this.modeTicks % 4 == 0) {
				KnockerUtil.face(this, player.getEyePosition());
			}
			if (this.spiteKnockTimer > 0) {
				this.spiteKnockTimer--;
			}
			if (this.spiteKnockTimer <= 0) {
				BlockPos wall = findWallKnockSpot(level, player);
				Vec3 c = wall != null ? KnockerActions.center(wall)
						: new Vec3(player.getX(), player.getY() + 1.0, player.getZ());
				this.playAnim(ANIM_KNOCK);
				KnockerUtil.playSound(level, c.x, c.y, c.z, ModSounds.KNOCKER_SOUNDDOOR, SoundSource.HOSTILE, 1.7F, 1.08F, 22.0);
				this.spiteKnockTimer = 8;
			}
			if (this.spiteTicks <= SPITE_TICKS - SPITE_KNOCK_PHASE) {
				this.spitePhase = 1;
			}
		} else {
			if (!this.spiteAppeared) {
				this.spiteAppeared = true;
				appearInFront(level, player);
			}
			double dist = this.distanceTo(player);
			if (dist > 5.5 && this.modeTicks % 10 == 0) {
				// Runs to the next corridor/room the player chooses: he is already there waiting.
				appearInFront(level, player);
			}
			if (this.modeTicks % 4 == 0) {
				KnockerUtil.face(this, player.getEyePosition());
			}
			boolean looking = this.playerLookingDot(player) > 0.78 || this.isLookingAtMe(player);
			Vec3 last = this.spiteLastPlayerPos;
			double moved = last == null ? 0.0 : Math.sqrt(player.distanceToSqr(last));
			this.spiteLastPlayerPos = player.position();
			if (looking && moved < 0.035 && !holdsWeapon(player)) {
				this.spiteQuietTicks++;
			} else {
				this.spiteQuietTicks = Math.max(0, this.spiteQuietTicks - 2);
			}
			if (this.spiteQuietTicks >= 30) {
				// The player stays still, unarmed and lets himself be seen: he calms down, eerily polite.
				this.startPolite(player);
				return;
			}
			if (this.spiteTicks <= 0) {
				endSpite(level, player, true);
			}
		}
	}

	private BlockPos findWallKnockSpot(ServerLevel level, ServerPlayer player) {
		BlockPos center = player.blockPosition();
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-3, 0, -3), center.offset(3, 2, 3))) {
			BlockState state = level.getBlockState(pos);
			if (state.getCollisionShape(level, pos).isEmpty()) {
				continue;
			}
			double d = pos.distSqr(center);
			if (d < bestDist) {
				bestDist = d;
				best = pos.immutable();
			}
		}
		return best;
	}

	private void appearInFront(ServerLevel level, ServerPlayer player) {
		Vec3 view = player.getViewVector(1.0F);
		double dx = view.x;
		double dz = view.z;
		double flat = Math.sqrt(dx * dx + dz * dz);
		if (flat < 1.0E-4) {
			dx = 0.0;
			dz = 1.0;
			flat = 1.0;
		}
		dx /= flat;
		dz /= flat;
		Vec3 spot = null;
		for (double dist : new double[]{2.8, 2.2, 3.4}) {
			Vec3 candidate = KnockerUtil.findSafeSpot(level, player.getX() + dx * dist, player.getY(), player.getZ() + dz * dist);
			if (horizontalDistance(candidate, player.position()) >= 1.6) {
				spot = candidate;
				break;
			}
		}
		if (spot == null) {
			spot = KnockerUtil.findSafeSpot(level, player.getX() + dx * 2.8, player.getY(), player.getZ() + dz * 2.8);
		}
		KnockerUtil.teleportAndFace(this, spot.x, spot.y, spot.z, player.getEyePosition());
		this.setDeltaMovement(Vec3.ZERO);
		this.resetFallDistance();
		this.getNavigation().stop();
		this.spiteQuietTicks = 0;
		this.spiteLastPlayerPos = player.position();
	}

	private void endSpite(ServerLevel level, ServerPlayer player, boolean vanish) {
		this.spiteTicks = 0;
		this.spitePhase = 0;
		this.spiteKnockTimer = 0;
		this.spitePlayerId = null;
		this.spiteQuietTicks = 0;
		this.spiteAppeared = false;
		this.spiteLastPlayerPos = null;
		this.getNavigation().stop();
		this.lurkAnchor = null;
		this.anchorFocusPos = null;
		this.watchedTicks = 0;
		this.unseenTicks = 0;
		this.anchorSearchCooldown = ANCHOR_SEARCH_INTERVAL;
		this.expelCooldown = 0;
		if (vanish && player != null) {
			this.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 25, 0, false, false));
			this.repositionBehind(player, 22.0);
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.8F, 1.0F, 12.0);
		}
	}

	// ---- excess of attention: weapon in hand + staring ----

	/** Aggressive / overwhelming attention: huffs, says his line, penalizes bond and leaves. */
	public void startOverwhelmed(ServerPlayer player) {
		if (player == null || this.mode != KnockerMode.STALK || KnockerVisitManager.isDayVisit(this)) {
			return;
		}
		this.clearMoodState();
		this.setPose(Pose.STANDING);
		this.setFrozen(false);
		int tier = clampTier(BondManager.getTier(player));
		BondManager.addBond(player, -2);
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.overwhelmed"), tier, 0);
		if (this.level() instanceof ServerLevel level) {
			KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 1.1F, 0.95F, 16.0);
			this.expel(level, player, false);
		}
	}

	// ---- swapping the off-hand item in a blink ----

	/** Swaps the player's off-hand item: the old one moves to the inventory, the new one comes from it or is a gift. */
	public void swapOffhand(ServerPlayer player) {
		if (player == null || player.level() != this.level() || !(this.level() instanceof ServerLevel level)) {
			return;
		}
		ItemStack old = player.getOffhandItem().copy();
		if (old.isEmpty()) {
			return;
		}
		Inventory inv = player.getInventory();
		player.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
		player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 14, 0, false, false));
		level.sendParticles(ParticleTypes.CLOUD, this.getX(), this.getY() + 1.2, this.getZ(), 12, 0.25, 0.35, 0.25, 0.01);
		KnockerUtil.playSound(level, this, ModSounds.KNOCKER_HUFF, SoundSource.HOSTILE, 0.75F, 1.2F, 10.0);
		List<Integer> slots = new ArrayList<>();
		for (int i = 0; i < 36; i++) {
			if (!inv.getItem(i).isEmpty()) {
				slots.add(i);
			}
		}
		ItemStack replacement;
		boolean fromInventory = !slots.isEmpty() && this.random.nextBoolean();
		if (fromInventory) {
			int slot = slots.get(this.random.nextInt(slots.size()));
			replacement = inv.getItem(slot).copy();
			inv.setItem(slot, ItemStack.EMPTY);
		} else {
			replacement = rollOffhandGift(player);
		}
		player.setItemSlot(EquipmentSlot.OFFHAND, replacement);
		// The old off-hand item is never destroyed: it moves to the inventory (or drops at the player's feet if full).
		KnockerManager.giveItem(player, old);
		int tier = clampTier(BondManager.getTier(player));
		BondManager.sayPrivate(player, Translations.pick(KnockerLang.of(player), "mood.swap"), tier, 8);
	}

	private ItemStack rollOffhandGift(ServerPlayer player) {
		ModLanguage language = KnockerLang.of(player);
		int roll = this.random.nextInt(100);
		if (roll < 18) {
			ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
			String title = Translations.text(language, "mood.bookTitle");
			String page = Translations.pick(language, "mood.bookPage");
			WrittenBookContent content = new WrittenBookContent(Filterable.passThrough(title), "The Knocker", 0,
					List.of(Filterable.<Component>passThrough(Component.literal(page))), true);
			book.set(DataComponents.WRITTEN_BOOK_CONTENT, content);
			return book;
		}
		if (roll < 45) {
			Item[] flowers = {Items.POPPY, Items.DANDELION, Items.CORNFLOWER, Items.OXEYE_DAISY, Items.AZURE_BLUET, Items.BLUE_ORCHID};
			return new ItemStack(flowers[this.random.nextInt(flowers.length)]);
		}
		if (roll < 60) {
			return new ItemStack(Items.BONE);
		}
		Item[] pool = {Items.FEATHER, Items.COAL, Items.APPLE, Items.AMETHYST_SHARD, Items.GLOW_INK_SAC, Items.HONEYCOMB,
				Items.RABBIT_FOOT, Items.NAUTILUS_SHELL, Items.GOLD_NUGGET, Items.STRING, Items.SWEET_BERRIES, Items.COOKIE};
		return new ItemStack(pool[this.random.nextInt(pool.length)]);
	}

	// ------------------------------------------------------------------ RUSH / GUARDIAN / legacy

	private void tickRush(ServerLevel level) {
		net.minecraft.world.entity.LivingEntity target = getTarget();
		if (target == null || !target.isAlive() || target.level() != level
				|| (target instanceof ServerPlayer p && (p.isCreative() || p.isSpectator()))) {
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
			// While helping, the Knocker may pick up a mob drop and keep it in its hand.
			// The player can later ask for it ("Dame lo que tienes" / "Hand it over").
			if (this.getMainHandItem().isEmpty()) {
				ItemEntity drop = findNearestItemDrop(level);
				if (drop != null) {
					if (modeTicks % 10 == 0) {
						this.getNavigation().moveTo(drop, 1.25);
					}
					if (drop.distanceToSqr(this) <= 4.0 && !drop.hasPickUpDelay()) {
						this.pickUpItem(level, drop);
					}
					return;
				}
			}
			ServerPlayer owner = getNearestPlayer(40.0);
			if (owner != null && modeTicks % 20 == 0 && distanceToSqr(owner) > 16.0) {
				getNavigation().moveTo(owner, 1.2);
			}
		}
	}

	/** Nearest ready-to-pick item entity around the Knocker (used while guarding). */
	private ItemEntity findNearestItemDrop(ServerLevel level) {
		List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, this.getBoundingBox().inflate(10.0),
				e -> e.isAlive() && !e.isRemoved() && !e.getItem().isEmpty() && !e.hasPickUpDelay());
		ItemEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (ItemEntity drop : drops) {
			double d = drop.distanceToSqr(this);
			if (d < bestDist) {
				bestDist = d;
				best = drop;
			}
		}
		return best;
	}

	// ------------------------------------------------------------------ observation helpers

	/**
	 * True when the player is actually looking at the Knocker: within 48 blocks, alive,
	 * not spectator/creative, no solid blocks in between and aimed at its bounding box.
	 */
	public boolean isLookingAtMe(ServerPlayer player) {
		if (player == null || player.level() != this.level()) {
			return false;
		}
		if (!player.isAlive() || player.isSpectator() || player.isCreative()) {
			return false;
		}
		if (this.distanceToSqr(player) > OBSERVATION_RANGE * OBSERVATION_RANGE) {
			return false;
		}
		Vec3 eye = player.getEyePosition();
		Vec3 view = player.getViewVector(1.0F);
		Vec3 end = eye.add(view.scale(OBSERVATION_RANGE));
		// The crosshair ray has to pierce the Knocker's hitbox (with a small aim-assist margin).
		// This is pure arithmetic, so test it before the much more expensive line-of-sight raycast.
		if (this.getBoundingBox().inflate(0.3).clip(eye, end).isEmpty()) {
			return false;
		}
		return player.hasLineOfSight(this);
	}

	public Holder<net.minecraft.world.effect.MobEffect> dummyEffect() {
		return MobEffects.DARKNESS;
	}
}
