package io.github.jose76tron.obsessedknocker.bond;

import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreAccess;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.List;

/**
 * Bond scoreboard (0..500) and dialogue delivery helpers, ported from main.js.
 * User facing texts are localized through Translations using the player's language.
 */
public final class BondManager {
	public static final String OBJECTIVE = "bond";
	public static final int MAX_BOND = 500;
	/** "[ The Knocker ]" is the character's name, kept in English in every language. */
	public static final String PREFIX = "§8[ The Knocker ]  ";
	private static final String[] TIER_COLORS = {"§7", "§6", "§d", "§4"};

	private BondManager() {
	}

	public static int getTier(int bond) {
		if (bond >= 400) {
			return 3;
		}
		if (bond >= 250) {
			return 2;
		}
		if (bond >= 100) {
			return 1;
		}
		return 0;
	}

	public static int getTier(ServerPlayer player) {
		return getTier(getBond(player));
	}

	public static String color(int tier) {
		return TIER_COLORS[Math.max(0, Math.min(3, tier))];
	}

	public static String tierLabel(ModLanguage language, int tier) {
		List<String> labels = Translations.list(language, "ui.tier_labels");
		if (labels.isEmpty()) {
			return "";
		}
		return labels.get(Math.max(0, Math.min(labels.size() - 1, tier)));
	}

	public static Objective getOrCreateObjective(MinecraftServer server) {
		Scoreboard scoreboard = server.getScoreboard();
		Objective objective = scoreboard.getObjective(OBJECTIVE);
		if (objective == null) {
			objective = scoreboard.addObjective(OBJECTIVE, ObjectiveCriteria.DUMMY,
					Component.literal("bond"), ObjectiveCriteria.RenderType.INTEGER, false, null);
		}
		return objective;
	}

	public static int getBond(MinecraftServer server, ServerPlayer player) {
		Objective objective = server.getScoreboard().getObjective(OBJECTIVE);
		if (objective == null) {
			return 0;
		}
		ReadOnlyScoreInfo info = server.getScoreboard().getPlayerScoreInfo(player, objective);
		return info == null ? 0 : info.value();
	}

	public static int getBond(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		return server == null ? 0 : getBond(server, player);
	}

	public static void setBond(MinecraftServer server, ServerPlayer player, int value) {
		int clamped = Math.max(0, Math.min(MAX_BOND, value));
		Objective objective = getOrCreateObjective(server);
		ScoreAccess access = server.getScoreboard().getOrCreatePlayerScore(player, objective);
		access.set(clamped);
	}

	public static void setBond(ServerPlayer player, int value) {
		MinecraftServer server = player.level().getServer();
		if (server != null) {
			setBond(server, player, value);
		}
	}

	public static void addBond(ServerPlayer player, int amount) {
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		int next = Math.min(MAX_BOND, getBond(server, player) + amount);
		setBond(server, player, next);
	}

	/**
	 * Sends a Knocker chat line to everyone on the server (world.sendMessage in the original script).
	 */
	public static void say(ServerPlayer player, String message, int tier) {
		sayDelayed(player, message, tier, 0);
	}

	public static void sayDelayed(ServerPlayer player, String message, int tier, int delayTicks) {
		if (player == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		String line = message.replace("{name}", player.getScoreboardName());
		String text = PREFIX + color(tier) + line;
		KnockerScheduler.run(server.getTickCount(), delayTicks <= 0 ? 0 : delayTicks, () -> {
			try {
				server.getPlayerList().broadcastSystemMessage(Component.literal(text), false);
			} catch (Exception ignored) {
			}
		});
	}

	/**
	 * Sends a Knocker chat line only to the given player (used by private chat replies).
	 */
	public static void sayPrivate(ServerPlayer player, String message, int tier) {
		sayPrivate(player, message, tier, 0);
	}

	public static void sayPrivate(ServerPlayer player, String message, int tier, int delayTicks) {
		if (player == null) {
			return;
		}
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return;
		}
		String line = message.replace("{name}", player.getScoreboardName());
		String text = PREFIX + color(tier) + line;
		KnockerScheduler.run(server.getTickCount(), delayTicks <= 0 ? 0 : delayTicks, () -> {
			try {
				player.sendSystemMessage(Component.literal(text));
			} catch (Exception ignored) {
			}
		});
	}

	public static void sayNow(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text));
	}

	public static String handleBondCommand(MinecraftServer server, ServerPlayer player, String arg) {
		ModLanguage language = KnockerLang.of(player);
		if (arg == null || arg.isEmpty()) {
			int bond = getBond(server, player);
			int tier = getTier(bond);
			return PREFIX + color(tier) + Translations.format(language, "messages.bond_show",
					"bond", bond, "max", MAX_BOND, "label", tierLabel(language, tier));
		}
		boolean relative = arg.startsWith("+") || arg.startsWith("-");
		int num;
		try {
			num = Integer.parseInt(arg);
		} catch (NumberFormatException e) {
			return PREFIX + Translations.text(language, "messages.bond_usage");
		}
		if (relative) {
			setBond(server, player, getBond(server, player) + num);
		} else {
			setBond(server, player, num);
		}
		int bond = getBond(server, player);
		int tier = getTier(bond);
		return PREFIX + color(tier) + Translations.format(language, "messages.bond_set",
				"bond", bond, "max", MAX_BOND, "label", tierLabel(language, tier));
	}
}
