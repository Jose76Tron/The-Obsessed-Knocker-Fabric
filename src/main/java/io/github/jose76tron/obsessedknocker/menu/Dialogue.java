package io.github.jose76tron.obsessedknocker.menu;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.i18n.ModLanguage;
import io.github.jose76tron.obsessedknocker.i18n.Translations;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Tier-based response pools and threats, loaded per language from assets/obsessedknocker/i18n/*.json
 * (the strings themselves are the ones of the original main.js).
 */
public final class Dialogue {
	public record Entry(String first, String second) {
	}

	private static final Map<ModLanguage, Map<String, List<List<Entry>>>> RESPONSES = new EnumMap<>(ModLanguage.class);
	private static final Map<ModLanguage, List<List<String>>> THREATS = new EnumMap<>(ModLanguage.class);
	private static final Map<String, Integer> GAINS = new HashMap<>();

	static {
		for (ModLanguage language : ModLanguage.values()) {
			load(language);
		}
		int defaultGain = 1;
		Map<String, Integer> zeroGain = Map.of("goAway", 0, "pleaseLeave", 0, "no", 0);
		Map<String, Integer> twoGain = Map.of("iLoveYou", 2, "missedYou", 2, "iMissYou", 2);
		for (String category : RESPONSES.getOrDefault(ModLanguage.EN, Map.of()).keySet()) {
			int gain = defaultGain;
			if (zeroGain.containsKey(category)) {
				gain = zeroGain.get(category);
			} else if (twoGain.containsKey(category)) {
				gain = twoGain.get(category);
			}
			GAINS.put(category, gain);
		}
		GAINS.put("goAway", 0);
	}

	private Dialogue() {
	}

	private static void load(ModLanguage language) {
		Map<String, List<List<Entry>>> responses = new HashMap<>();
		List<List<String>> threats = new ArrayList<>();
		try {
			JsonObject root = Translations.root(language);
			JsonElement responsesElement = root.get("responses");
			if (responsesElement != null && responsesElement.isJsonObject()) {
				JsonObject responsesObject = responsesElement.getAsJsonObject();
				for (Map.Entry<String, JsonElement> category : responsesObject.entrySet()) {
					List<List<Entry>> tiers = new ArrayList<>();
					JsonArray tierArray = category.getValue().getAsJsonArray();
					for (JsonElement tierElement : tierArray) {
						List<Entry> entries = new ArrayList<>();
						for (JsonElement response : tierElement.getAsJsonArray()) {
							if (response.isJsonPrimitive()) {
								entries.add(new Entry(response.getAsString(), null));
							} else if (response.isJsonArray()) {
								JsonArray lines = response.getAsJsonArray();
								if (lines.isEmpty()) {
									continue;
								}
								String first = lines.get(0).getAsString();
								String second = lines.size() > 1 ? lines.get(1).getAsString() : null;
								entries.add(new Entry(first, second));
							}
						}
						tiers.add(entries);
					}
					responses.put(category.getKey(), tiers);
				}
			}
			JsonElement threatsElement = root.get("threats");
			if (threatsElement != null && threatsElement.isJsonArray()) {
				for (JsonElement tierElement : threatsElement.getAsJsonArray()) {
					List<String> lines = new ArrayList<>();
					for (JsonElement line : tierElement.getAsJsonArray()) {
						lines.add(line.getAsString());
					}
					threats.add(lines);
				}
			}
		} catch (Exception e) {
			ObsessedKnocker.LOGGER.error("Failed to load dialogue content for language {}", language.getCode(), e);
		}
		RESPONSES.put(language, responses);
		THREATS.put(language, threats);
	}

	public static int gain(String category) {
		return GAINS.getOrDefault(category, 1);
	}

	public static Entry pick(ModLanguage language, String category, int tier) {
		Map<String, List<List<Entry>>> responses = RESPONSES.getOrDefault(language, RESPONSES.getOrDefault(ModLanguage.ES, Map.of()));
		List<List<Entry>> tiers = responses.get(category);
		if (tiers == null || tiers.isEmpty()) {
			if (language != ModLanguage.ES) {
				return pick(ModLanguage.ES, category, tier);
			}
			return new Entry("...", null);
		}
		List<Entry> pool = tiers.get(Math.max(0, Math.min(tiers.size() - 1, tier)));
		if (pool.isEmpty()) {
			return new Entry("...", null);
		}
		return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
	}

	public static String threat(ModLanguage language, int tier) {
		List<List<String>> threats = THREATS.getOrDefault(language, THREATS.getOrDefault(ModLanguage.ES, List.of()));
		if (threats.isEmpty()) {
			return "...";
		}
		List<String> pool = threats.get(Math.max(0, Math.min(threats.size() - 1, tier)));
		if (pool.isEmpty()) {
			return "...";
		}
		return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
	}
}
