package io.github.jose76tron.obsessedknocker.menu;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.game.KnockerManager;
import io.github.jose76tron.obsessedknocker.game.KnockerVisitManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.network.OpenMenuPayload;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server side of the dialogue menu (the ActionFormData forms of main.js), localized per player.
 */
public final class MenuService {
	private record MenuState(String kind, int page) {
	}

	private static final Map<UUID, MenuState> STATES = new ConcurrentHashMap<>();
	/** Chat-only bond anti-farming: player -> (category -> server tick of the last chat bond award). */
	private static final Map<UUID, Map<String, Long>> CHAT_BOND_AWARDED = new ConcurrentHashMap<>();
	private static final long CHAT_BOND_COOLDOWN_TICKS = 24000L;

	/** Chance (by bond tier 0..3) that the Knocker hands over the item it holds when asked. */
	private static final double[] HAND_GIVE_CHANCE = {0.20, 0.40, 0.65, 0.85};
	/** Player likes the Knocker can remember (player tag k_like_<topic>). */
	private static final String[] LIKE_TOPICS = {"flowers", "rain", "animals", "night", "music", "stars", "sun"};
	private static final String[] LIKE_CATEGORIES = {"likeFlowers", "likeRain", "likeAnimals", "likeNight", "likeMusic",
			"likeStars", "likeSun"};

	public static final String[] PAGE1_CATS = {null, "whoAreYou", "areYouWatching", "areYouReal", "whyMe", "howLong",
			"whatDoYouWant", "findMe", "help"};
	public static final String[] PAGE2_CATS = {null, null, "goAway", "notScared", "iKnow", "iLoveYou", "dontGo", "sorry",
			"hello", "goodbye", "youreNotReal", "doYouSleep", "areYouFollowing", "thankYou", "yes", "no", "iMissYou", "proveIt"};
	public static final String[] PAGE3_CATS = {null, null, "silence", "pleaseLeave", "iCanHearYou", "stopWatching",
			"comeCloser", "iSeeYou", "beenThinking", "needFood", "goingMining", "builtHouse"};
	public static final String[] PAGE4_CATS = {null, null, "missedYou", "stayWithMe", "notYours", "youScareMe", "whatAreYou",
			"doneBefore", "caughtYou", "pathetic", "whereDay", "tellTrue", "findVillage", "findCave"};
	public static final String[] PAGE5_CATS = {null, null, "followMe", "areYouOkay", "areYouThere", "whatAreYouDoing",
			"stopFollowingMe", "dontLookAtMe", "waitForMe", "dontTouchMe", "goodNight", "goodMorning", "areYouAlone",
			"doYouLikeMe", "whyAreYouHere", "singForMe", "areYouHungry", "wannaPlay", "askForHandItem"};
	public static final String[] PAGE6_CATS = {null, "likeFlowers", "likeRain", "likeAnimals", "likeNight", "likeMusic",
			"likeStars", "likeSun", "whatDoILike"};
	public static final String[] EVENT_CATS = {"wereYouHuman", "whatDidTheyDo", "whyChooseYou", "whatHappenedAfter",
			"rememberLooks", "rememberName"};

	private MenuService() {
	}

	private static void send(ServerPlayer player, OpenMenuPayload payload) {
		try {
			ServerPlayNetworking.send(player, payload);
		} catch (Exception ignored) {
		}
	}

	public static void clearPlayer(UUID uuid) {
		STATES.remove(uuid);
		CHAT_BOND_AWARDED.remove(uuid);
	}

	// ------------------------------------------------------------------ main menu

	public static void openMenu(ServerPlayer player, int page) {
		refreshConversation(player);
		page = Math.max(1, Math.min(6, page));
		STATES.put(player.getUUID(), new MenuState("main", page));
		ModLanguage language = KnockerLang.of(player);
		String title = Translations.text(language, "ui.menu_title");
		String body = Translations.text(language, "ui.menu_body");
		List<String> buttons = Translations.list(language, "ui.page" + page + "_buttons");
		send(player, new OpenMenuPayload(title, body, buttons));
	}

	public static void showEvent(ServerPlayer player) {
		STATES.put(player.getUUID(), new MenuState("event", 0));
		ModLanguage language = KnockerLang.of(player);
		send(player, new OpenMenuPayload(
				Translations.text(language, "ui.event_title"),
				Translations.text(language, "ui.event_body"),
				Translations.list(language, "ui.event_buttons")));
	}

	public static void showBond(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		STATES.put(player.getUUID(), new MenuState("bond", 0));
		ModLanguage language = KnockerLang.of(player);
		int bond = BondManager.getBond(server, player);
		int tier = BondManager.getTier(bond);
		List<String> labels = Translations.list(language, "ui.bond_labels");
		String label = labels.isEmpty() ? "" : labels.get(Math.max(0, Math.min(labels.size() - 1, tier)));
		String body = Translations.format(language, "ui.bond_body",
				"color", BondManager.color(tier), "bond", bond, "max", BondManager.MAX_BOND, "label", label);
		boolean hasPacifist = player.entityTags().contains("k_pacifist");
		String combatLabel = Translations.text(language, hasPacifist ? "ui.combat_off" : "ui.combat_on");
		send(player, new OpenMenuPayload(
				Translations.text(language, "ui.menu_title"),
				body,
				List.of(combatLabel,
						Translations.text(language, "ui.language_button"),
						Translations.text(language, "ui.close"))));
	}

	// ------------------------------------------------------------------ incoming selections

	public static void handleSelect(ServerPlayer player, int selection) {
		MenuState state = STATES.get(player.getUUID());
		if (state == null) {
			return;
		}
		switch (state.kind()) {
			case "main" -> handleMainSelect(player, state.page(), selection);
			case "event" -> {
				if (selection >= 0 && selection < EVENT_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, EVENT_CATS[selection]);
				} else if (selection == EVENT_CATS.length) {
					openMenu(player, 1);
				}
			}
			case "bond" -> {
				if (selection == 0) {
					toggleCombat(player);
					STATES.remove(player.getUUID());
				} else if (selection == 1) {
					// Switch the player's language and redraw the bond screen in the new language.
					KnockerLang.toggle(player);
					showBond(player);
				} else {
					STATES.remove(player.getUUID());
				}
			}
			default -> STATES.remove(player.getUUID());
		}
	}

	private static void handleMainSelect(ServerPlayer player, int page, int selection) {
		if (selection < 0) {
			return;
		}
		switch (page) {
			case 1 -> {
				if (selection == 0) {
					openMenu(player, 2);
				} else if (selection <= 8 && selection < PAGE1_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE1_CATS[selection]);
				} else if (selection == 9) {
					showBond(player);
				} else if (selection == 10) {
					showEvent(player);
				}
			}
			case 2 -> {
				if (selection == 0) {
					openMenu(player, 1);
				} else if (selection == 1) {
					openMenu(player, 3);
				} else if (selection < PAGE2_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE2_CATS[selection]);
				}
			}
			case 3 -> {
				if (selection == 0) {
					openMenu(player, 2);
				} else if (selection == 1) {
					openMenu(player, 4);
				} else if (selection < PAGE3_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE3_CATS[selection]);
				}
			}
			case 4 -> {
				if (selection == 0) {
					openMenu(player, 3);
				} else if (selection == 1) {
					openMenu(player, 5);
				} else if (selection < PAGE4_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE4_CATS[selection]);
				}
			}
			case 5 -> {
				if (selection == 0) {
					openMenu(player, 4);
				} else if (selection == 1) {
					openMenu(player, 6);
				} else if (selection < PAGE5_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE5_CATS[selection]);
				}
			}
			case 6 -> {
				if (selection == 0) {
					openMenu(player, 5);
				} else if (selection < PAGE6_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE6_CATS[selection]);
				}
			}
			default -> STATES.remove(player.getUUID());
		}
	}

	private static void toggleCombat(ServerPlayer player) {
		ModLanguage language = KnockerLang.of(player);
		if (player.entityTags().contains("k_pacifist")) {
			player.removeTag("k_pacifist");
			BondManager.sayNow(player, BondManager.PREFIX + "§c" + Translations.text(language, "messages.combat_on"));
		} else {
			player.addTag("k_pacifist");
			BondManager.sayNow(player, BondManager.PREFIX + "§7" + Translations.text(language, "messages.combat_off"));
		}
	}

	// ------------------------------------------------------------------ category handling

	private static void sayEntry(ServerPlayer player, Dialogue.Entry entry, int tier, boolean fromChat) {
		// Every dialogue reply is private to the player who asked (menu, chat or call), never broadcast.
		BondManager.sayPrivate(player, entry.first(), tier, 0);
		if (entry.second() != null) {
			BondManager.sayPrivate(player, entry.second(), tier, 45);
		}
	}

	/**
	 * Adds the bond gain of a category. In chat mode each category can only award bond once per
	 * player every {@link #CHAT_BOND_COOLDOWN_TICKS} server ticks; the menu always awards it.
	 */
	private static void awardBond(ServerPlayer player, MinecraftServer server, String category, int gain, boolean fromChat) {
		if (gain <= 0) {
			return;
		}
		if (!fromChat) {
			BondManager.addBond(player, gain);
			return;
		}
		long now = server.getTickCount();
		Map<String, Long> awarded = CHAT_BOND_AWARDED.computeIfAbsent(player.getUUID(), k -> new ConcurrentHashMap<>());
		Long last = awarded.get(category);
		if (last != null && now - last < CHAT_BOND_COOLDOWN_TICKS) {
			return;
		}
		awarded.put(category, now);
		BondManager.addBond(player, gain);
	}

	public static void handleCategory(ServerPlayer player, String category) {
		handleCategoryInternal(player, category, false);
	}

	public static void handleChatCategory(ServerPlayer player, String category) {
		handleCategoryInternal(player, category, true);
	}

	private static void handleCategoryInternal(ServerPlayer player, String category, boolean fromChat) {
		if (category == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		refreshConversation(player);
		ModLanguage language = KnockerLang.of(player);
		int bond = BondManager.getBond(server, player);
		int tier = BondManager.getTier(bond);
		int gain = Dialogue.gain(category);

		// Memory: go away
		if (!category.equals("goAway") && !category.equals("pleaseLeave") && !category.equals("sorry")
				&& player.entityTags().contains("k_said_goaway")) {
			player.removeTag("k_said_goaway");
			sayEntry(player, Dialogue.pick(language, "rememberGoAway", tier), tier, fromChat);
			awardBond(player, server, category, gain, fromChat);
			return;
		}

		// Memory: I love you
		if (!category.equals("iLoveYou") && player.entityTags().contains("k_said_iloveyou")) {
			player.removeTag("k_said_iloveyou");
			if (Math.random() < 0.40) {
				sayEntry(player, Dialogue.pick(language, "rememberILoveYou", tier), tier, fromChat);
				awardBond(player, server, category, gain, fromChat);
				return;
			}
		}

		if (category.equals("goAway") || category.equals("pleaseLeave")) {
			player.addTag("k_said_goaway");
		}
		if (category.equals("iLoveYou")) {
			player.addTag("k_said_iloveyou");
		}
		int likeTopic = likeTopicIndex(category);
		if (likeTopic >= 0) {
			// The Knocker remembers what the player likes (recalled by "¿Qué me gusta?").
			player.addTag("k_like_" + LIKE_TOPICS[likeTopic]);
		}

		if (category.equals("findMe") || category.equals("help")) {
			handleFindMeOrHelp(player, category.equals("findMe"));
		}
		if (category.equals("askForHandItem")) {
			handleAskForHandItem(player, tier, fromChat);
			awardBond(player, server, category, gain, fromChat);
			return;
		}
		if (category.equals("whatDoILike")) {
			handleWhatDoILike(player, tier, fromChat);
			awardBond(player, server, category, gain, fromChat);
			return;
		}
		if (category.equals("followMe")) {
			handleFollowMe(player, tier, language);
			awardBond(player, server, category, gain, fromChat);
			return;
		}
		if (category.equals("stopFollowingMe") && handleStopFollowing(player, tier, language)) {
			awardBond(player, server, category, gain, fromChat);
			return;
		}
		if (category.equals("singForMe")) {
			handleSingForMe(player, tier, language);
			awardBond(player, server, category, gain, fromChat);
			return;
		}

		sayEntry(player, Dialogue.pick(language, category, tier), tier, fromChat);
		awardBond(player, server, category, gain, fromChat);
	}

	// ------------------------------------------------------------------ orders: follow me / sing for me

	/** Nearest Knocker that can accept a follow / sing order (bypass, natural night visit, ...). */
	private static KnockerEntity findCommandKnocker(ServerLevel level, ServerPlayer player, double radius) {
		KnockerEntity best = null;
		double bestDist = radius * radius;
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER,
				e -> e.isAlive() && !e.isRemoved() && e.isCommandable())) {
			double d = k.distanceToSqr(player);
			if (d <= bestDist) {
				bestDist = d;
				best = k;
			}
		}
		return best;
	}

	/**
	 * "Sígueme" / "Follow me": depends on the bond tier, both the chance to obey (25 % / 55 % / 85 % /
	 * 100 %) and how long the Knocker follows (20 s / 1 min / 3 min / 6 min). While following he
	 * walks right behind the player, opens doors and catches up silently if left behind.
	 */
	private static void handleFollowMe(ServerPlayer player, int tier, ModLanguage language) {
		KnockerEntity knocker = findCommandKnocker(player.level(), player, 24.0);
		if (knocker == null) {
			sayLine(player, Translations.pick(language, "follow.noKnocker"), tier, false);
			return;
		}
		if (player.getRandom().nextDouble() < KnockerEntity.followChance(tier)) {
			knocker.startFollowing(player, KnockerEntity.followTicks(tier));
			sayLine(player, Translations.pick(language, "follow.obey"), tier, false);
		} else {
			sayLine(player, Translations.pick(language, "follow.refuse"), tier, false);
		}
	}

	/** "Deja de seguirme" / "Stop following me": returns false when nobody was following the player. */
	private static boolean handleStopFollowing(ServerPlayer player, int tier, ModLanguage language) {
		boolean stopped = false;
		for (KnockerEntity k : player.level().getEntities(ModEntities.KNOCKER,
				e -> e.isAlive() && !e.isRemoved() && e.isFollowingPlayer(player))) {
			k.stopFollowing(player);
			stopped = true;
		}
		if (stopped) {
			sayLine(player, Translations.pick(language, "follow.stopped"), tier, false);
		}
		return stopped;
	}

	/**
	 * "Cántame algo" / "Sing for me": refuses 70 % / 35 % / 0 % / 0 % by tier; when he accepts he
	 * plays a short (tiers 0-1) or long (tiers 2-3) creepy music-box melody. Without any Knocker
	 * nearby a faint melody still plays around the player.
	 */
	private static void handleSingForMe(ServerPlayer player, int tier, ModLanguage language) {
		ServerLevel level = player.level();
		boolean longMelody = KnockerEntity.singIsLong(tier);
		KnockerEntity knocker = findCommandKnocker(level, player, 24.0);
		if (knocker == null) {
			KnockerUtil.playSound(level, player.getX(), player.getY(), player.getZ(),
					longMelody ? ModSounds.KNOCKER_SING_LONG : ModSounds.KNOCKER_SING_SHORT,
					SoundSource.NEUTRAL, 1.0F, 1.0F, 24.0);
			sayLine(player, Translations.pick(language, "sing.noKnocker"), tier, false);
			return;
		}
		if (player.getRandom().nextDouble() < KnockerEntity.singRefuseChance(tier)) {
			sayLine(player, Translations.pick(language, "sing.refuse"), tier, false);
			return;
		}
		knocker.startSinging(KnockerEntity.singTicksForTier(tier), longMelody);
		sayLine(player, Translations.pick(language, "sing.obey"), tier, false);
	}

	private static int likeTopicIndex(String category) {
		for (int i = 0; i < LIKE_CATEGORIES.length; i++) {
			if (LIKE_CATEGORIES[i].equals(category)) {
				return i;
			}
		}
		return -1;
	}

	/** Sends a plain in-character Knocker line privately to the player who asked. */
	private static void sayLine(ServerPlayer player, String line, int tier, boolean fromChat) {
		BondManager.sayPrivate(player, line, tier, 0);
	}

	/**
	 * "Dame lo que tienes" / "Hand it over": the Knocker decides whether to hand over the item
	 * it holds in its main hand (the chance grows with the bond tier). Giving removes the item
	 * from its hand and puts it in the player's inventory (or drops it at their feet).
	 */
	private static void handleAskForHandItem(ServerPlayer player, int tier, boolean fromChat) {
		ModLanguage language = KnockerLang.of(player);
		ServerLevel level = player.level();
		KnockerEntity nearest = null;
		KnockerEntity holder = null;
		double nearestDist = Double.MAX_VALUE;
		double holderDist = Double.MAX_VALUE;
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved())) {
			double d = k.distanceToSqr(player);
			if (d < nearestDist) {
				nearestDist = d;
				nearest = k;
			}
			if (!k.getMainHandItem().isEmpty() && d < holderDist) {
				holderDist = d;
				holder = k;
			}
		}
		if (nearest == null) {
			sayLine(player, Translations.pick(language, "hand.none"), tier, fromChat);
			return;
		}
		if (holder == null) {
			sayLine(player, Translations.pick(language, "hand.empty"), tier, fromChat);
			return;
		}
		double chance = HAND_GIVE_CHANCE[Math.max(0, Math.min(3, tier))];
		if (player.getRandom().nextDouble() < chance) {
			ItemStack stack = holder.getMainHandItem().copy();
			// Read the item name before giveItem(): adding it to the inventory can shrink the stack.
			String itemName = stack.getHoverName().getString();
			holder.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			KnockerManager.giveItem(player, stack);
			String line = Translations.pick(language, "hand.given").replace("{item}", itemName);
			sayLine(player, line, tier, fromChat);
		} else {
			sayLine(player, Translations.pick(language, "hand.refused"), tier, fromChat);
		}
	}

	/**
	 * "¿Qué me gusta?" / "What do I like?": answers with the likes the player told the Knocker
	 * before (k_like_* tags), or a line saying it has not been told yet.
	 */
	private static void handleWhatDoILike(ServerPlayer player, int tier, boolean fromChat) {
		ModLanguage language = KnockerLang.of(player);
		List<String> liked = new ArrayList<>();
		for (String topic : LIKE_TOPICS) {
			if (player.entityTags().contains("k_like_" + topic)) {
				liked.add(Translations.text(language, "likes.names." + topic));
			}
		}
		if (liked.isEmpty()) {
			sayLine(player, Translations.pick(language, "likes.none"), tier, fromChat);
			return;
		}
		String and = Translations.text(language, "likes.and");
		StringBuilder joined = new StringBuilder();
		for (int i = 0; i < liked.size(); i++) {
			if (i > 0) {
				joined.append(i == liked.size() - 1 ? and : ", ");
			}
			joined.append(liked.get(i));
		}
		String line = Translations.pick(language, "likes.recall").replace("{likes}", joined.toString());
		sayLine(player, line, tier, fromChat);
	}

	/**
	 * Refreshes (or starts) the private conversation window of the nearest non-natural Knocker
	 * (bypass) within 12 blocks of the player. Never throws.
	 */
	public static void refreshConversation(ServerPlayer player) {
		try {
			if (player == null) {
				return;
			}
			ServerLevel level = player.level();
			if (level == null) {
				return;
			}
			KnockerEntity nearest = null;
			double best = 12.0 * 12.0;
			for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER,
					e -> e.isAlive() && !e.isRemoved() && !KnockerVisitManager.isNaturalVisit(e) && !e.hasActiveMood())) {
				double d = k.distanceToSqr(player);
				if (d <= best) {
					best = d;
					nearest = k;
				}
			}
			if (nearest != null) {
				nearest.beginConversation(player, KnockerEntity.CONVERSATION_TICKS);
			}
		} catch (Exception ignored) {
		}
	}

	private static KnockerEntity findNaturalVisit(ServerLevel level) {
		for (KnockerEntity k : level.getEntities(ModEntities.KNOCKER, e -> e.isAlive() && !e.isRemoved())) {
			if (KnockerVisitManager.isNaturalVisit(k)) {
				return k;
			}
		}
		return null;
	}

	private static void handleFindMeOrHelp(ServerPlayer player, boolean findMe) {
		ServerLevel level = player.level();
		MinecraftServer server = level.getServer();
		if (server == null) {
			return;
		}
		int offset = findMe ? 3 : 2;
		int x = (int) Math.round(player.getX()) + offset;
		int y = (int) Math.round(player.getY());
		int z = (int) Math.round(player.getZ()) + offset;
		Vec3 safe = KnockerUtil.findSafeSpot(level, x, y, z);

		// Calling the Knocker interrupts a natural visit in the same level: it becomes a bypass silently.
		KnockerEntity natural = findNaturalVisit(level);
		if (natural != null) {
			KnockerVisitManager.onCalled(natural);
			natural.calmDown();
			if (KnockerUtil.teleportAndFace(natural, safe.x, safe.y, safe.z, player.getEyePosition())) {
				natural.setDeltaMovement(Vec3.ZERO);
				natural.resetFallDistance();
			}
			if (findMe) {
				natural.beginConversation(player, KnockerEntity.CONVERSATION_TICKS);
			} else {
				// Immediate guardian mode: the converted entity is already teleported beside the
				// player, so it must not fall back to STALK (and blink away) for a few ticks.
				natural.enterGuardian(400);
			}
			return;
		}

		KnockerEntity existing = KnockerManager.findAnyKnocker(server);
		if (existing == null) {
			BlockPos spawnPos = BlockPos.containing(safe.x, safe.y, safe.z);
			KnockerEntity spawned = ModEntities.KNOCKER.spawn(level, spawnPos, EntitySpawnReason.MOB_SUMMONED);
			if (spawned != null) {
				spawned.addTag("bypass");
				spawned.setPersistenceRequired();
				if (findMe) {
					spawned.beginConversation(player, KnockerEntity.CONVERSATION_TICKS);
				} else {
					int delay = 5;
					KnockerScheduler.run(server.getTickCount(), delay, () -> {
						if (spawned.isAlive() && !spawned.isRemoved()) {
							spawned.enterGuardian(400);
						}
					});
				}
			}
		} else {
			if (KnockerVisitManager.isNaturalVisit(existing)) {
				// e.g. a natural visit in another level/dimension: convert it to bypass first.
				KnockerVisitManager.onCalled(existing);
				existing.calmDown();
			}
			if (existing.level() == level) {
				if (KnockerUtil.teleportAndFace(existing, safe.x, safe.y, safe.z, player.getEyePosition())) {
					existing.setDeltaMovement(Vec3.ZERO);
					existing.resetFallDistance();
				}
			}
			if (findMe) {
				existing.beginConversation(player, KnockerEntity.CONVERSATION_TICKS);
			} else {
				existing.enterGuardian(400);
			}
		}
	}
}
