package io.github.jose76tron.obsessedknocker.chat;

import com.google.gson.JsonElement;
import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.menu.MenuService;
import io.github.jose76tron.obsessedknocker.util.KnockerScheduler;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Private chat conversation with the Knocker.
 *
 * Messages sent through the normal chat that start with {@link #PREFIX} ('>') are swallowed from
 * public chat, echoed privately to the sender and answered privately a bit later with the same
 * dialogue categories the menu uses. Matching is fully local (normalized aliases, button labels
 * and a small word-overlap score); no AI is involved.
 */
public final class ChatService {
	public static final String PREFIX = ">";

	private static final int MAX_PENDING = 3;
	private static final int MIN_ACCEPT_INTERVAL_TICKS = 30;
	private static final int BASE_REPLY_DELAY_TICKS = 25;
	private static final int QUEUED_REPLY_STEP_TICKS = 25;
	/** Aliases of this length or shorter only match when they are the whole message. */
	private static final int ALIAS_MIN_CONTAINMENT_LENGTH = 3;
	private static final double MIN_LABEL_SCORE = 0.5;

	private static final Pattern COLOR_CODES = Pattern.compile("(?i)§.");
	private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
	private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

	private static final Set<String> STOPWORDS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
			"the", "a", "an", "is", "are", "am", "was", "were", "be", "do", "does", "did", "you", "your", "yours",
			"i", "me", "my", "mine", "to", "of", "in", "on", "at", "it", "its", "this", "that", "these", "those",
			"with", "for", "and", "or", "but", "have", "has", "had", "will", "would", "can", "could", "please",
			"de", "la", "el", "los", "las", "un", "una", "unos", "unas", "y", "o", "a", "en", "con", "por", "para",
			"del", "al", "me", "te", "se", "lo", "le", "les", "mi", "mis", "tu", "tus", "su", "sus", "es", "eres",
			"soy", "esta", "estas", "este", "esto", "ese", "esa", "eso", "hay", "muy", "mas", "pero")));

	private static final Map<UUID, ChatState> STATES = new ConcurrentHashMap<>();
	private static volatile MatchIndex INDEX;

	private ChatService() {
	}

	private static final class ChatState {
		private long lastAcceptedTick = Long.MIN_VALUE;
		private int pending;
	}

	private record AliasPair(String alias, String category) {
	}

	private record LabelPair(String label, String category, Set<String> tokens) {
	}

	private static final class MatchIndex {
		private final List<String> aliases;
		private final List<String> aliasCategories;
		private final List<String> labels;
		private final List<String> labelCategories;
		private final List<Set<String>> labelTokens;

		private MatchIndex(List<String> aliases, List<String> aliasCategories, List<String> labels,
				List<String> labelCategories, List<Set<String>> labelTokens) {
			this.aliases = aliases;
			this.aliasCategories = aliasCategories;
			this.labels = labels;
			this.labelCategories = labelCategories;
			this.labelTokens = labelTokens;
		}
	}

	// ------------------------------------------------------------------ entry points

	/**
	 * Handles a chat message. Returns true if the message was consumed by the Knocker (always the
	 * case when the message starts with {@link #PREFIX}).
	 */
	public static boolean handleChatMessage(ServerPlayer player, String rawMessage) {
		if (player == null) {
			return false;
		}
		String msg = rawMessage == null ? "" : rawMessage.trim();
		if (!msg.startsWith(PREFIX)) {
			return false;
		}
		String text = msg.substring(PREFIX.length()).trim();
		if (!player.isAlive() || player.isSpectator()) {
			return true;
		}
		MinecraftServer server = player.level().getServer();
		if (server == null) {
			return true;
		}
		ModLanguage language = KnockerLang.of(player);
		if (text.isEmpty()) {
			player.sendSystemMessage(Component.literal(Translations.text(language, "chat.usage")));
			return true;
		}

		UUID uuid = player.getUUID();
		ChatState state = STATES.computeIfAbsent(uuid, id -> new ChatState());
		long now = server.getTickCount();
		int pending;
		synchronized (state) {
			if (state.pending >= MAX_PENDING) {
				return true;
			}
			if (state.lastAcceptedTick != Long.MIN_VALUE
					&& now - state.lastAcceptedTick < MIN_ACCEPT_INTERVAL_TICKS) {
				return true;
			}
			state.lastAcceptedTick = now;
			state.pending++;
			pending = state.pending;
		}

		// Private echo right away.
		player.sendSystemMessage(Component.literal(Translations.format(language, "chat.echo", "text", text)));

		int delay = BASE_REPLY_DELAY_TICKS + (pending - 1) * QUEUED_REPLY_STEP_TICKS;
		String category = matchCategory(text);
		KnockerScheduler.run(server.getTickCount(), delay, () -> {
			try {
				synchronized (state) {
					state.pending = Math.max(0, state.pending - 1);
				}
				if (server.getPlayerList().getPlayer(uuid) == null) {
					return;
				}
				MenuService.refreshConversation(player);
				if (category != null) {
					MenuService.handleChatCategory(player, category);
				} else {
					ModLanguage replyLanguage = KnockerLang.of(player);
					BondManager.sayPrivate(player, Translations.pick(replyLanguage, "chat.unmatched"),
							BondManager.getTier(player), 0);
				}
			} catch (Exception e) {
				ObsessedKnocker.LOGGER.warn("Failed to deliver a chat reply to {}", player.getScoreboardName(), e);
			}
		});
		return true;
	}

	/** Called when a player disconnects. */
	public static void clearPlayer(UUID uuid) {
		if (uuid != null) {
			STATES.remove(uuid);
		}
	}

	// ------------------------------------------------------------------ matching

	/**
	 * Maps a free-form chat line to a dialogue category (the same keys the dialogue buttons use).
	 * Returns null when nothing sensible matches.
	 */
	public static String matchCategory(String text) {
		String t = normalize(text);
		if (t.isEmpty()) {
			return null;
		}
		MatchIndex index = index();

		// 1. Exact alias (aliases are stored longest first).
		for (int i = 0; i < index.aliases.size(); i++) {
			if (index.aliases.get(i).equals(t)) {
				return index.aliasCategories.get(i);
			}
		}

		// 2. Alias contained as whole word(s) in the message; the longest one wins.
		String padded = " " + t + " ";
		for (int i = 0; i < index.aliases.size(); i++) {
			String alias = index.aliases.get(i);
			if (alias.length() >= ALIAS_MIN_CONTAINMENT_LENGTH && padded.contains(" " + alias + " ")) {
				return index.aliasCategories.get(i);
			}
		}

		// 3. Exact button label.
		for (int i = 0; i < index.labels.size(); i++) {
			if (index.labels.get(i).equals(t)) {
				return index.labelCategories.get(i);
			}
		}

		// 4. Word-similarity against the button labels.
		Set<String> playerTokens = new LinkedHashSet<>(Arrays.asList(t.split(" ")));
		String bestCategory = null;
		double bestScore = 0.0;
		int bestShared = 0;
		for (int i = 0; i < index.labels.size(); i++) {
			Set<String> tokens = index.labelTokens.get(i);
			if (tokens.isEmpty()) {
				continue;
			}
			int shared = 0;
			for (String token : playerTokens) {
				if (tokens.contains(token)) {
					shared++;
				}
			}
			if (shared < 1) {
				continue;
			}
			double score = shared / (double) tokens.size();
			if (score < MIN_LABEL_SCORE) {
				continue;
			}
			if (bestCategory == null || score > bestScore || (score == bestScore && shared > bestShared)) {
				bestCategory = index.labelCategories.get(i);
				bestScore = score;
				bestShared = shared;
			}
		}
		return bestCategory;
	}

	/** Lowercase, strip accents and punctuation, collapse whitespace: "¿Me estás mirando?" -> "me estas mirando". */
	static String normalize(String s) {
		if (s == null) {
			return "";
		}
		String lower = s.toLowerCase(Locale.ROOT);
		String decomposed = Normalizer.normalize(lower, Normalizer.Form.NFD);
		String withoutMarks = DIACRITICS.matcher(decomposed).replaceAll("");
		String spaced = NON_ALNUM.matcher(withoutMarks).replaceAll(" ");
		return spaced.trim();
	}

	// ------------------------------------------------------------------ lazy index

	private static MatchIndex index() {
		MatchIndex index = INDEX;
		if (index == null) {
			synchronized (ChatService.class) {
				index = INDEX;
				if (index == null) {
					index = buildIndex();
					INDEX = index;
				}
			}
		}
		return index;
	}

	private static MatchIndex buildIndex() {
		List<AliasPair> aliasPairs = new ArrayList<>();
		for (ModLanguage language : ModLanguage.values()) {
			try {
				JsonElement aliasesElement = Translations.element(language, "chat.aliases");
				if (aliasesElement == null || !aliasesElement.isJsonObject()) {
					continue;
				}
				for (Map.Entry<String, JsonElement> entry : aliasesElement.getAsJsonObject().entrySet()) {
					String category = entry.getKey();
					JsonElement value = entry.getValue();
					if (category == null || category.isEmpty() || value == null || !value.isJsonArray()) {
						continue;
					}
					for (JsonElement aliasElement : value.getAsJsonArray()) {
						if (aliasElement == null || !aliasElement.isJsonPrimitive()) {
							continue;
						}
						String alias;
						try {
							alias = normalize(aliasElement.getAsString());
						} catch (Exception ignored) {
							continue;
						}
						if (!alias.isEmpty()) {
							aliasPairs.add(new AliasPair(alias, category));
						}
					}
				}
			} catch (Exception e) {
				ObsessedKnocker.LOGGER.warn("Could not read chat aliases for language {}", language.getCode(), e);
			}
		}

		// Longest aliases first; List.sort is stable so ties keep insertion order (ES before EN).
		List<AliasPair> sortedAliases = new ArrayList<>(aliasPairs);
		sortedAliases.sort((a, b) -> Integer.compare(b.alias().length(), a.alias().length()));
		List<String> aliases = new ArrayList<>(sortedAliases.size());
		List<String> aliasCategories = new ArrayList<>(sortedAliases.size());
		Set<String> seenAliasCategory = new HashSet<>();
		for (AliasPair pair : sortedAliases) {
			if (seenAliasCategory.add(pair.alias() + "\u0000" + pair.category())) {
				aliases.add(pair.alias());
				aliasCategories.add(pair.category());
			}
		}

		List<LabelPair> labelPairs = new ArrayList<>();
		for (ModLanguage language : ModLanguage.values()) {
			try {
				for (int page = 1; page <= 6; page++) {
					List<String> pageLabels = Translations.list(language, "ui.page" + page + "_buttons");
					addLabels(labelPairs, pageLabels, pageCategories(page));
				}
				List<String> eventLabels = Translations.list(language, "ui.event_buttons");
				addLabels(labelPairs, eventLabels, MenuService.EVENT_CATS);
			} catch (Exception e) {
				ObsessedKnocker.LOGGER.warn("Could not read dialogue button labels for language {}",
						language.getCode(), e);
			}
		}

		List<String> labels = new ArrayList<>(labelPairs.size());
		List<String> labelCategories = new ArrayList<>(labelPairs.size());
		List<Set<String>> labelTokens = new ArrayList<>(labelPairs.size());
		for (LabelPair pair : labelPairs) {
			labels.add(pair.label());
			labelCategories.add(pair.category());
			labelTokens.add(pair.tokens());
		}
		return new MatchIndex(aliases, aliasCategories, labels, labelCategories, labelTokens);
	}

	private static String[] pageCategories(int page) {
		return switch (page) {
			case 1 -> MenuService.PAGE1_CATS;
			case 2 -> MenuService.PAGE2_CATS;
			case 3 -> MenuService.PAGE3_CATS;
			case 4 -> MenuService.PAGE4_CATS;
			case 5 -> MenuService.PAGE5_CATS;
			case 6 -> MenuService.PAGE6_CATS;
			default -> MenuService.EVENT_CATS;
		};
	}

	private static void addLabels(List<LabelPair> out, List<String> labels, String[] categories) {
		if (labels == null || categories == null) {
			return;
		}
		int count = Math.min(labels.size(), categories.length);
		for (int i = 0; i < count; i++) {
			String category = categories[i];
			String raw = labels.get(i);
			if (category == null || category.isEmpty() || raw == null) {
				continue;
			}
			String label = normalize(COLOR_CODES.matcher(raw).replaceAll(""));
			if (label.isEmpty()) {
				continue;
			}
			out.add(new LabelPair(label, category, tokensOfLabel(label)));
		}
	}

	private static Set<String> tokensOfLabel(String normalizedLabel) {
		Set<String> all = new LinkedHashSet<>(Arrays.asList(normalizedLabel.split(" ")));
		Set<String> filtered = new LinkedHashSet<>();
		for (String token : all) {
			if (!token.isEmpty() && !STOPWORDS.contains(token)) {
				filtered.add(token);
			}
		}
		return Collections.unmodifiableSet(filtered.isEmpty() ? new LinkedHashSet<>(all) : filtered);
	}
}
