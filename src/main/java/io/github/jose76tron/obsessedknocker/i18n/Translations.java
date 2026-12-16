package io.github.jose76tron.obsessedknocker.i18n;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.jose76tron.obsessedknocker.ObsessedKnocker;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Loads the per-language content bundles from assets/obsessedknocker/i18n/{code}.json.
 * Each bundle contains: ui, messages, lines, responses and threats.
 */
public final class Translations {
	private static final Map<ModLanguage, JsonObject> ROOTS = new EnumMap<>(ModLanguage.class);

	static {
		for (ModLanguage language : ModLanguage.values()) {
			String path = "/assets/obsessedknocker/i18n/" + language.getCode() + ".json";
			try (InputStream stream = Translations.class.getResourceAsStream(path)) {
				if (stream == null) {
					ObsessedKnocker.LOGGER.error("Translation file not found in mod resources: {}", path);
					ROOTS.put(language, new JsonObject());
					continue;
				}
				ROOTS.put(language, JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject());
			} catch (Exception e) {
				ObsessedKnocker.LOGGER.error("Failed to load translation file {}", path, e);
				ROOTS.put(language, new JsonObject());
			}
		}
	}

	private Translations() {
	}

	public static JsonObject root(ModLanguage language) {
		JsonObject root = ROOTS.get(language);
		return root != null ? root : ROOTS.get(ModLanguage.ES);
	}

	public static JsonElement element(ModLanguage language, String path) {
		JsonElement current = root(language);
		for (String part : path.split("\\.")) {
			if (current == null || !current.isJsonObject()) {
				return null;
			}
			current = current.getAsJsonObject().get(part);
		}
		return current;
	}

	public static String text(ModLanguage language, String path) {
		JsonElement element = element(language, path);
		if (element != null && element.isJsonPrimitive()) {
			return element.getAsString();
		}
		if (language != ModLanguage.ES) {
			JsonElement fallback = element(ModLanguage.ES, path);
			if (fallback != null && fallback.isJsonPrimitive()) {
				return fallback.getAsString();
			}
		}
		return path;
	}

	public static String format(ModLanguage language, String path, Object... keyValues) {
		String value = text(language, path);
		for (int i = 0; i + 1 < keyValues.length; i += 2) {
			value = value.replace("{" + keyValues[i] + "}", String.valueOf(keyValues[i + 1]));
		}
		return value;
	}

	public static List<String> list(ModLanguage language, String path) {
		JsonElement element = element(language, path);
		if (element == null || !element.isJsonArray()) {
			if (language != ModLanguage.ES) {
				return list(ModLanguage.ES, path);
			}
			return List.of();
		}
		List<String> result = new ArrayList<>();
		for (JsonElement entry : element.getAsJsonArray()) {
			if (entry.isJsonPrimitive()) {
				result.add(entry.getAsString());
			}
		}
		return result;
	}

	public static List<List<String>> listOfLists(ModLanguage language, String path) {
		JsonElement element = element(language, path);
		if (element == null || !element.isJsonArray()) {
			if (language != ModLanguage.ES) {
				return listOfLists(ModLanguage.ES, path);
			}
			return List.of();
		}
		List<List<String>> result = new ArrayList<>();
		for (JsonElement tierElement : element.getAsJsonArray()) {
			List<String> tier = new ArrayList<>();
			if (tierElement.isJsonArray()) {
				for (JsonElement entry : tierElement.getAsJsonArray()) {
					if (entry.isJsonPrimitive()) {
						tier.add(entry.getAsString());
					}
				}
			}
			result.add(tier);
		}
		return result;
	}

	public static String pick(ModLanguage language, String path) {
		List<String> options = list(language, path);
		if (options.isEmpty()) {
			return "...";
		}
		return options.get(ThreadLocalRandom.current().nextInt(options.size()));
	}

	public static String tierLine(ModLanguage language, String path, int tier) {
		List<String> options = list(language, path);
		if (options.isEmpty()) {
			return "...";
		}
		return options.get(Math.max(0, Math.min(options.size() - 1, tier)));
	}

	public static String tierPick(ModLanguage language, String path, int tier) {
		List<List<String>> tiers = listOfLists(language, path);
		if (tiers.isEmpty()) {
			return "...";
		}
		List<String> pool = tiers.get(Math.max(0, Math.min(tiers.size() - 1, tier)));
		if (pool.isEmpty()) {
			return "...";
		}
		return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
	}
}
