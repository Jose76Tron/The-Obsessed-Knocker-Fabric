package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Block interactions of the Knocker: knocking on doors/windows, "spelen" (playing with household
 * blocks), stealing from chests, gifts and the daytime bed search.
 * All spoken lines come from the per-language bundles (Translations).
 */
public final class KnockerActions {
	private KnockerActions() {
	}

	public static Vec3 center(BlockPos pos) {
		return new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
	}

	// ------------------------------------------------------------------ blocks search

	public static boolean isGlass(BlockState state) {
		Identifier id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		String path = id.getPath();
		return path.equals("glass") || path.equals("glass_pane") || path.equals("tinted_glass")
				|| path.endsWith("_glass") || path.endsWith("_glass_pane");
	}

	public static BlockPos findNearbyDoor(ServerLevel level, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius), center.offset(radius, 2, radius))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof DoorBlock) {
				double d = pos.distSqr(center);
				if (d < bestDist) {
					bestDist = d;
					best = pos.immutable();
				}
			}
		}
		return best;
	}

	public static BlockPos findNearbyGlass(ServerLevel level, BlockPos center, int radius) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius), center.offset(radius, 2, radius))) {
			BlockState state = level.getBlockState(pos);
			if (isGlass(state)) {
				double d = pos.distSqr(center);
				if (d < bestDist) {
					bestDist = d;
					best = pos.immutable();
				}
			}
		}
		return best;
	}

	public static BlockPos findNearestBed(ServerLevel level, BlockPos center, int horizontal, int vertical) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-horizontal, -vertical, -horizontal), center.offset(horizontal, vertical, horizontal))) {
			if (level.getBlockState(pos).getBlock() instanceof BedBlock) {
				double d = pos.distSqr(center);
				if (d < bestDist) {
					bestDist = d;
					best = pos.immutable();
				}
			}
		}
		return best;
	}

	public static BlockPos findChest(KnockerEntity knocker, ServerLevel level, int radius) {
		BlockPos center = knocker.blockPosition();
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -6, -radius), center.offset(radius, 6, radius))) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.CHEST) && level.getBlockEntity(pos) instanceof Container container && !container.isEmpty()) {
				found.add(pos.immutable());
			}
		}
		if (found.isEmpty()) {
			return null;
		}
		return found.get(knocker.getRandom().nextInt(found.size()));
	}

	public static BlockPos findPlayTarget(KnockerEntity knocker, ServerLevel level, int radius) {
		BlockPos center = knocker.blockPosition();
		List<BlockPos> found = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -3, -radius), center.offset(radius, 3, radius))) {
			if (isPlayable(level.getBlockState(pos))) {
				found.add(pos.immutable());
			}
		}
		if (found.isEmpty()) {
			return null;
		}
		return found.get(knocker.getRandom().nextInt(found.size()));
	}

	public static boolean isPlayable(BlockState state) {
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		return switch (path) {
			case "campfire", "soul_campfire", "bed", "white_bed", "orange_bed", "magenta_bed", "light_blue_bed", "yellow_bed",
					"lime_bed", "pink_bed", "gray_bed", "light_gray_bed", "cyan_bed", "purple_bed", "blue_bed", "brown_bed",
					"green_bed", "red_bed", "black_bed", "brewing_stand", "stonecutter", "lectern", "lever", "cake", "furnace",
					"smoker", "blast_furnace", "barrel", "anvil", "chipped_anvil", "damaged_anvil", "crafting_table", "bookshelf",
					"chiseled_bookshelf", "enchanting_table", "ender_chest", "fletching_table", "smithing_table", "tnt", "loom",
					"jukebox", "grindstone", "composter", "cartography_table", "beehive", "bee_nest", "cauldron", "water_cauldron",
					"lava_cauldron", "powder_snow_cauldron", "chest" -> true;
			default -> path.endsWith("_shulker_box") || path.endsWith("_button") || path.endsWith("_bed");
		};
	}

	// ------------------------------------------------------------------ knocking

	public static void knockDoor(KnockerEntity knocker, ServerLevel level, BlockPos doorPos, ServerPlayer player) {
		KnockerUtil.face(knocker, center(doorPos));
		knocker.playAnim(KnockerEntity.ANIM_KNOCK);
		KnockerUtil.playSound(level, doorPos.getX() + 0.5, doorPos.getY() + 0.5, doorPos.getZ() + 0.5,
				ModSounds.KNOCKER_SOUNDDOOR, SoundSource.HOSTILE, 1.5F, 1.0F, 24.0);
		knocker.setBusyTicks(46);
		knocker.setActivityCooldown(170);
		if (player != null) {
			int tier = BondManager.getTier(player);
			ModLanguage language = KnockerLang.of(player);
			BondManager.sayDelayed(player, Translations.pick(language, "lines.door_knock"), tier, 25);
			if (knocker.distanceTo(player) <= 48.0) {
				BondManager.addBond(player, 1);
			}
		}
	}

	public static void knockWindow(KnockerEntity knocker, ServerLevel level, BlockPos glassPos, ServerPlayer player) {
		KnockerUtil.face(knocker, center(glassPos));
		knocker.playAnim(KnockerEntity.ANIM_KNOCK);
		KnockerUtil.playSound(level, glassPos.getX() + 0.5, glassPos.getY() + 0.5, glassPos.getZ() + 0.5,
				ModSounds.KNOCKER_SOUNDWINDOW, SoundSource.HOSTILE, 1.0F, 1.0F, 22.0);
		knocker.setBusyTicks(46);
		knocker.setActivityCooldown(170);
		boolean playerNearby = false;
		for (ServerPlayer p : level.players()) {
			if (p.distanceTo(knocker) <= 48.0) {
				playerNearby = true;
				break;
			}
		}
		if (!playerNearby) {
			breakGlassAround(level, glassPos, knocker);
		} else if (player != null) {
			BondManager.addBond(player, 1);
		}
	}

	public static void breakGlassAround(ServerLevel level, BlockPos center, KnockerEntity knocker) {
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, -2, -2), center.offset(2, 2, 2))) {
			BlockState state = level.getBlockState(pos);
			if (isGlass(state)) {
				BlockPos p = pos.immutable();
				BlockState old = state;
				level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
				// the 2001 level event plays the block break sound and particles
				level.levelEvent(2001, p, Block.getId(old));
				if (level.getRandom().nextInt(4) == 0) {
					level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, old), p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
				}
			}
		}
	}

	// ------------------------------------------------------------------ spelen.mcfunction

	private static void sayActionLine(ServerPlayer listener, ModLanguage language, int tier, String key) {
		if (listener != null) {
			BondManager.sayDelayed(listener, Translations.tierLine(language, key, tier), tier, 5);
		}
	}

	private static void giveToKnocker(KnockerEntity knocker, Item item) {
		knocker.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
	}

	private static Container containerAt(ServerLevel level, BlockPos pos) {
		BlockEntity be = level.getBlockEntity(pos);
		return be instanceof Container c ? c : null;
	}

	/**
	 * Executes the action of spelen.mcfunction for the given block. Returns true when something happened.
	 */
	public static boolean performPlayAction(KnockerEntity knocker, ServerLevel level, BlockPos pos, ServerPlayer player) {
		BlockState state = level.getBlockState(pos);
		String path = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
		ServerPlayer listener = playerOrNear(level, knocker, player);
		int tier = listener != null ? BondManager.getTier(listener) : 0;
		ModLanguage language = listener != null ? KnockerLang.of(listener) : KnockerLang.defaultLanguage();

		if (path.endsWith("_bed")) {
			// wooden beds: fish out of water sounds from the original function
			playBlockSound(level, pos, SoundEvents.BUCKET_EMPTY_FISH, 16.0);
			playBlockSound(level, pos, SoundEvents.SALMON_FLOP, 16.0);
			return true;
		}

		switch (path) {
			case "campfire", "soul_campfire" -> {
				Container c = containerAt(level, pos);
				if (c != null && c.getContainerSize() >= 4) {
					c.setItem(0, new ItemStack(Items.COD));
					c.setItem(1, new ItemStack(Items.SALMON));
					c.setItem(2, new ItemStack(Items.BEEF));
					c.setItem(3, new ItemStack(Items.CHICKEN));
					c.setChanged();
				}
				giveToKnocker(knocker, Items.COOKED_SALMON);
				playBlockSound(level, pos, SoundEvents.CAMPFIRE_CRACKLE, 16.0);
			}
			case "brewing_stand" -> {
				Container c = containerAt(level, pos);
				if (c != null && c.getContainerSize() >= 5) {
					c.setItem(0, new ItemStack(Items.NETHER_WART));
					c.setItem(1, new ItemStack(Items.POTION));
					c.setItem(2, new ItemStack(Items.POTION));
					c.setItem(3, new ItemStack(Items.POTION));
					c.setItem(4, new ItemStack(Items.BLAZE_POWDER));
					c.setChanged();
				}
				playBlockSound(level, pos, SoundEvents.BREWING_STAND_BREW, 16.0);
			}
			case "stonecutter" -> {
				Container c = containerAt(level, pos);
				if (c != null && c.getContainerSize() >= 2) {
					c.setItem(0, new ItemStack(Items.BONE));
					c.setItem(1, new ItemStack(Items.BONE));
					c.setChanged();
				}
				giveToKnocker(knocker, Items.BONE);
				playBlockSound(level, pos, SoundEvents.UI_STONECUTTER_TAKE_RESULT, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.lever");
			}
			case "lectern" -> giveToKnocker(knocker, Items.WRITABLE_BOOK);
			case "lever" -> sayActionLine(listener, language, tier, "lines.actions.lever");
			case "cake" -> {
				level.levelEvent(null, 2001, pos, Block.getId(state));
				// take a bite of nearby cakes
				for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
					BlockState cs = level.getBlockState(p);
					if (cs.getBlock() instanceof CakeBlock && cs.hasProperty(CakeBlock.BITES)) {
						int bites = cs.getValue(CakeBlock.BITES);
						if (bites < 6) {
							level.setBlock(p, cs.setValue(CakeBlock.BITES, bites + 1), 3);
						}
					}
				}
				playBlockSound(level, pos, SoundEvents.PLAYER_BURP, 16.0);
			}
			case "furnace" -> {
				Container c = containerAt(level, pos);
				if (c != null && c.getContainerSize() >= 2) {
					c.setItem(0, new ItemStack(Items.CHICKEN));
					c.setItem(1, new ItemStack(Items.COAL));
					c.setChanged();
				}
				playBlockSound(level, pos, SoundEvents.FURNACE_FIRE_CRACKLE, 16.0);
			}
			case "smoker" -> {
				Container c = containerAt(level, pos);
				if (c != null && c.getContainerSize() >= 2) {
					c.setItem(0, new ItemStack(Items.SALMON));
					c.setItem(1, new ItemStack(Items.OAK_DOOR));
					c.setChanged();
				}
				playBlockSound(level, pos, SoundEvents.SMOKER_SMOKE, 16.0);
			}
			case "blast_furnace" -> {
				Container c = containerAt(level, pos);
				if (c != null && c.getContainerSize() >= 2) {
					c.setItem(0, new ItemStack(Items.RAW_IRON, 3));
					c.setItem(1, new ItemStack(Items.COAL));
					c.setChanged();
				}
				playBlockSound(level, pos, SoundEvents.BLASTFURNACE_FIRE_CRACKLE, 16.0);
			}
			case "barrel" -> {
				giveToKnocker(knocker, Items.COD);
				playBlockSound(level, pos, SoundEvents.BARREL_OPEN, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.barrel");
			}
			case "anvil", "chipped_anvil", "damaged_anvil" -> {
				playBlockSound(level, pos, SoundEvents.ANVIL_USE, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.anvil");
			}
			case "crafting_table" -> {
				int roll = 1 + knocker.getRandom().nextInt(3);
				giveToKnocker(knocker, switch (roll) {
					case 1 -> Items.WOODEN_PICKAXE;
					case 2 -> Items.GOLDEN_APPLE;
					default -> Items.NETHERITE_SWORD;
				});
				playBlockSound(level, pos, SoundEvents.CRAFTER_CRAFT, 16.0);
			}
			case "bookshelf", "chiseled_bookshelf" -> {
				giveToKnocker(knocker, Items.BOOK);
				playBlockSound(level, pos, SoundEvents.BOOK_PUT, 16.0);
			}
			case "enchanting_table" -> {
				Container c = containerAt(level, pos);
				if (c != null) {
					c.setItem(Math.min(1, c.getContainerSize() - 1), ItemStack.EMPTY);
					c.setChanged();
				}
				giveToKnocker(knocker, Items.LAPIS_LAZULI);
				playBlockSound(level, pos, SoundEvents.ENCHANTMENT_TABLE_USE, 16.0);
			}
			case "chest", "trapped_chest" -> {
				giveToKnocker(knocker, Items.BREAD);
				playBlockSound(level, pos, SoundEvents.CHEST_OPEN, 16.0);
			}
			case "ender_chest" -> {
				giveToKnocker(knocker, Items.CHORUS_FRUIT);
				playBlockSound(level, pos, SoundEvents.ENDER_CHEST_OPEN, 16.0);
			}
			case "fletching_table" -> {
				giveToKnocker(knocker, Items.BOW);
				playBlockSound(level, pos, SoundEvents.CRAFTER_CRAFT, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.fletching");
			}
			case "smithing_table" -> {
				giveToKnocker(knocker, Items.TRIDENT);
				playBlockSound(level, pos, SoundEvents.SMITHING_TABLE_USE, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.smithing");
			}
			case "tnt" -> {
				// The original "setblock fire keep" cannot replace the TNT block, so it only speaks.
				sayActionLine(listener, language, tier, "lines.actions.tnt");
			}
			case "loom" -> {
				knocker.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.ELYTRA));
				playBlockSound(level, pos, SoundEvents.UI_LOOM_TAKE_RESULT, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.loom");
			}
			case "jukebox" -> {
				giveToKnocker(knocker, Items.MUSIC_DISC_LAVA_CHICKEN);
				level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
						SoundEvents.MUSIC_DISC_LAVA_CHICKEN.value(), SoundSource.RECORDS, 1.0F, 1.0F);
				sayActionLine(listener, language, tier, "lines.actions.jukebox");
			}
			case "grindstone" -> {
				Container c = containerAt(level, pos);
				if (c != null) {
					c.setItem(0, new ItemStack(Items.IRON_AXE));
					c.setChanged();
				}
				playBlockSound(level, pos, SoundEvents.GRINDSTONE_USE, 16.0);
				giveToKnocker(knocker, Items.GOLDEN_SWORD);
			}
			case "beehive", "bee_nest" -> {
				playBlockSound(level, pos, SoundEvents.HONEY_DRINK.value(), 16.0);
				giveToKnocker(knocker, Items.HONEY_BOTTLE);
			}
			case "cauldron", "water_cauldron", "lava_cauldron", "powder_snow_cauldron" -> {
				playBlockSound(level, pos, SoundEvents.HONEY_DRINK.value(), 16.0);
				giveToKnocker(knocker, Items.GOAT_HORN);
			}
			case "composter" -> {
				playBlockSound(level, pos, SoundEvents.COMPOSTER_FILL, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.composter");
			}
			case "cartography_table" -> {
				giveToKnocker(knocker, Items.SPYGLASS);
				playBlockSound(level, pos, SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, 16.0);
				sayActionLine(listener, language, tier, "lines.actions.cartography");
			}
			default -> {
				if (path.endsWith("_shulker_box")) {
					playBlockSound(level, pos, SoundEvents.SHULKER_BOX_OPEN, 16.0);
					giveToKnocker(knocker, Items.COOKIE);
				} else if (path.endsWith("_button")) {
					// buttons only produce the lines in the original function
					sayActionLine(listener, language, tier, "lines.actions.lever");
				} else {
					return false;
				}
			}
		}
		return true;
	}

	private static ServerPlayer playerOrNear(ServerLevel level, KnockerEntity knocker, ServerPlayer player) {
		return player != null ? player : KnockerManager.nearestPlayer(level, knocker, 48.0);
	}

	private static void playBlockSound(ServerLevel level, BlockPos pos, SoundEvent sound, double radius) {
		KnockerUtil.playSound(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, sound, SoundSource.BLOCKS, 1.0F, 1.0F, radius);
	}

	// ------------------------------------------------------------------ stealing

	/**
	 * Returns the stolen stacks (may be empty). Mirrors dief_attempt: 20% roll on stealx, 1-2 slots.
	 */
	public static List<ItemStack> stealFromChest(KnockerEntity knocker, ServerLevel level, BlockPos chestPos) {
		List<ItemStack> stolen = new ArrayList<>();
		if (level.getBlockEntity(chestPos) instanceof Container container) {
			int roll = knocker.getRandom().nextInt(100);
			if (roll < 20) {
				int attempts = 1 + knocker.getRandom().nextInt(2);
				for (int a = 0; a < attempts; a++) {
					List<Integer> slots = new ArrayList<>();
					for (int i = 0; i < container.getContainerSize(); i++) {
						if (!container.getItem(i).isEmpty()) {
							slots.add(i);
						}
					}
					if (slots.isEmpty()) {
						break;
					}
					int slot = slots.get(knocker.getRandom().nextInt(slots.size()));
					ItemStack stack = container.getItem(slot);
					if (!stack.isEmpty()) {
						ItemStack taken = stack.copy();
						if (taken.getCount() > 16) {
							taken.setCount(16);
							stack.shrink(16);
							container.setItem(slot, stack);
						} else {
							container.setItem(slot, ItemStack.EMPTY);
						}
						container.setChanged();
						stolen.add(taken);
					}
				}
			}
		}
		return stolen;
	}

	public static void thiefChatter(KnockerEntity knocker, ServerPlayer player, boolean tookItems, boolean afterDeposit) {
		if (player == null) {
			return;
		}
		int tier = BondManager.getTier(player);
		if (afterDeposit && !tookItems) {
			return;
		}
		ModLanguage language = KnockerLang.of(player);
		String key = afterDeposit ? "lines.thief.after_deposit" : "lines.thief.while_stealing";
		String line = Translations.tierPick(language, key, tier);
		BondManager.say(player, line, tier);
	}

	public static boolean placeStolenChest(KnockerEntity knocker, ServerLevel level, BlockPos pos) {
		if (knocker.getCarriedLoot().isEmpty()) {
			return false;
		}
		BlockPos place = pos;
		for (int i = 0; i < 4; i++) {
			if (level.getBlockState(place).isAir() && !level.getBlockState(place.below()).isAir()) {
				break;
			}
			place = place.above();
		}
		if (!level.getBlockState(place).isAir()) {
			place = place.above();
		}
		level.setBlock(place, Blocks.TRAPPED_CHEST.defaultBlockState(), 3);
		if (level.getBlockEntity(place) instanceof Container container) {
			int slot = 0;
			for (ItemStack stack : knocker.getCarriedLoot()) {
				if (slot >= container.getContainerSize()) {
					break;
				}
				container.setItem(slot++, stack.copy());
			}
			container.setChanged();
		}
		knocker.getCarriedLoot().clear();
		KnockerUtil.playSound(level, place.getX() + 0.5, place.getY() + 0.5, place.getZ() + 0.5, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 1.0F, 1.0F, 25.0);
		return true;
	}

	// ------------------------------------------------------------------ gifts (leave event)

	private static final String[] OBSESSED_GIFT_LINES = {"left_something", "know_need", "never_gave", "thinking", "take_it"};

	public static void tryGiveGift(KnockerEntity knocker, ServerLevel level, ServerPlayer player) {
		int tier = BondManager.getTier(player);
		if (tier < 2) {
			return;
		}
		ModLanguage language = KnockerLang.of(player);
		if (tier == 2) {
			int roll = 1 + knocker.getRandom().nextInt(8);
			if (roll <= 3) {
				ItemStack gift = switch (roll) {
					case 1 -> new ItemStack(Items.BREAD, 3);
					case 2 -> new ItemStack(Items.COOKED_CHICKEN, 2);
					default -> new ItemStack(Items.APPLE, 4);
				};
				KnockerManager.giveItem(player, gift);
				BondManager.say(player, Translations.text(language, "lines.gifts.hungry"), tier);
				if (roll == 2) {
					BondManager.sayDelayed(player, Translations.text(language, "lines.gifts.dont_read"), tier, 30);
				}
			}
		} else {
			int roll = 1 + knocker.getRandom().nextInt(5);
			if (roll <= 3) {
				ItemStack first = switch (roll) {
					case 1 -> new ItemStack(Items.EMERALD, 1);
					case 2 -> new ItemStack(Items.DIAMOND, 1);
					default -> new ItemStack(Items.ENDER_PEARL, 2);
				};
				ItemStack second = switch (roll) {
					case 1 -> new ItemStack(Items.GOLDEN_APPLE, 1);
					case 2 -> new ItemStack(Items.COOKED_BEEF, 3);
					default -> new ItemStack(Items.BREAD, 4);
				};
				KnockerManager.giveItem(player, first);
				KnockerManager.giveItem(player, second);
				String key = OBSESSED_GIFT_LINES[knocker.getRandom().nextInt(OBSESSED_GIFT_LINES.length)];
				BondManager.say(player, Translations.text(language, "lines.gifts." + key), tier);
			}
		}
	}
}
