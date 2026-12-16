package io.github.jose76tron.obsessedknocker.menu;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.game.KnockerManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.network.OpenMenuPayload;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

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

	private static final String[] PAGE1_CATS = {null, "whoAreYou", "areYouWatching", "areYouReal", "whyMe", "howLong",
			"whatDoYouWant", "findMe", "help"};
	private static final String[] PAGE2_CATS = {null, null, "goAway", "notScared", "iKnow", "iLoveYou", "dontGo", "sorry",
			"hello", "goodbye", "youreNotReal", "doYouSleep", "areYouFollowing", "thankYou", "yes", "no", "iMissYou", "proveIt"};
	private static final String[] PAGE3_CATS = {null, null, "silence", "pleaseLeave", "iCanHearYou", "stopWatching",
			"comeCloser", "iSeeYou", "beenThinking", "needFood", "goingMining", "builtHouse"};
	private static final String[] PAGE4_CATS = {null, "missedYou", "stayWithMe", "notYours", "youScareMe", "whatAreYou",
			"doneBefore", "caughtYou", "pathetic", "whereDay", "tellTrue", "findVillage", "findCave"};
	private static final String[] EVENT_CATS = {"wereYouHuman", "whatDidTheyDo", "whyChooseYou", "whatHappenedAfter",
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
	}

	// ------------------------------------------------------------------ main menu

	public static void openMenu(ServerPlayer player, int page) {
		page = Math.max(1, Math.min(4, page));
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
			default -> {
				if (selection == 0) {
					openMenu(player, 3);
				} else if (selection < PAGE4_CATS.length) {
					STATES.remove(player.getUUID());
					handleCategory(player, PAGE4_CATS[selection]);
				}
			}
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

	private static void sayEntry(ServerPlayer player, Dialogue.Entry entry, int tier) {
		if (entry.second() != null) {
			BondManager.say(player, entry.first(), tier);
			BondManager.sayDelayed(player, entry.second(), tier, 45);
		} else {
			BondManager.say(player, entry.first(), tier);
		}
	}

	public static void handleCategory(ServerPlayer player, String category) {
		if (category == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		ModLanguage language = KnockerLang.of(player);
		int bond = BondManager.getBond(server, player);
		int tier = BondManager.getTier(bond);
		int gain = Dialogue.gain(category);

		// Memory: go away
		if (!category.equals("goAway") && !category.equals("pleaseLeave") && !category.equals("sorry")
				&& player.entityTags().contains("k_said_goaway")) {
			player.removeTag("k_said_goaway");
			sayEntry(player, Dialogue.pick(language, "rememberGoAway", tier), tier);
			if (gain > 0) {
				BondManager.addBond(player, gain);
			}
			return;
		}

		// Memory: I love you
		if (!category.equals("iLoveYou") && player.entityTags().contains("k_said_iloveyou")) {
			player.removeTag("k_said_iloveyou");
			if (Math.random() < 0.40) {
				sayEntry(player, Dialogue.pick(language, "rememberILoveYou", tier), tier);
				if (gain > 0) {
					BondManager.addBond(player, gain);
				}
				return;
			}
		}

		if (category.equals("goAway") || category.equals("pleaseLeave")) {
			player.addTag("k_said_goaway");
		}
		if (category.equals("iLoveYou")) {
			player.addTag("k_said_iloveyou");
		}

		if (category.equals("findMe") || category.equals("help")) {
			handleFindMeOrHelp(player, category.equals("findMe"));
		}

		sayEntry(player, Dialogue.pick(language, category, tier), tier);
		if (gain > 0) {
			BondManager.addBond(player, gain);
		}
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
		KnockerEntity existing = KnockerManager.findAnyKnocker(server);
		if (existing == null) {
			BlockPos spawnPos = BlockPos.containing(safe.x, safe.y, safe.z);
			KnockerEntity spawned = ModEntities.KNOCKER.spawn(level, spawnPos, EntitySpawnReason.MOB_SUMMONED);
			if (spawned != null) {
				spawned.addTag("bypass");
				spawned.setPersistenceRequired();
				if (!findMe) {
					int delay = 5;
					KnockerScheduler.run(server.getTickCount(), delay, () -> {
						if (spawned.isAlive() && !spawned.isRemoved()) {
							spawned.enterGuardian(400);
						}
					});
				}
			}
		} else {
			if (existing.level() == level) {
				KnockerUtil.teleportAndFace(existing, safe.x, safe.y, safe.z, player.getEyePosition());
			}
			if (!findMe) {
				existing.enterGuardian(400);
			}
		}
	}
}
