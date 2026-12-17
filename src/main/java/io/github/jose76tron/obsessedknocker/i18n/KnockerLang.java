package io.github.jose76tron.obsessedknocker.i18n;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.config.KnockerConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Language and gameplay configuration.
 *
 * Server-wide default: config/obsessedknocker.json -> {"language": "es", ...gameplay keys...}
 * ("es" or "en", default "es"). Gameplay keys are parsed by {@link KnockerConfig}.
 * Per-player override: .lang es | .lang en | .lang reset (stored as player tags k_lang_es / k_lang_en),
 * or the language button of the Check bond screen.
 */
public final class KnockerLang {
	private static final String TAG_ES = "k_lang_es";
	private static final String TAG_EN = "k_lang_en";
	private static final String CONFIG_FILE = "obsessedknocker.json";
	private static volatile ModLanguage defaultLanguage = ModLanguage.ES;

	private KnockerLang() {
	}

	public static synchronized void loadConfig() {
		Path dir = FabricLoader.getInstance().getConfigDir();
		Path file = dir.resolve(CONFIG_FILE);
		try {
			Files.createDirectories(dir);
			if (!Files.exists(file)) {
				Gson gson = new GsonBuilder().setPrettyPrinting().create();
				Files.writeString(file, gson.toJson(KnockerConfig.defaultJson()) + "\n", StandardCharsets.UTF_8);
			}
			KnockerConfig.resetToDefaults();
			String content = Files.readString(file, StandardCharsets.UTF_8);
			JsonObject json = JsonParser.parseString(content).getAsJsonObject();
			KnockerConfig.load(json, file);
			String code = json.has("language") && json.get("language").isJsonPrimitive() ? json.get("language").getAsString() : "es";
			ModLanguage language = ModLanguage.byCode(code);
			if (language == null) {
				ObsessedKnocker.LOGGER.warn("Invalid language '{}' in {}; falling back to 'es'", code, file);
				language = ModLanguage.ES;
			}
			defaultLanguage = language;
			ObsessedKnocker.LOGGER.info("The Obsessed Knocker language: {}", language.getCode());
		} catch (Exception e) {
			ObsessedKnocker.LOGGER.warn("Could not read {}; using default language 'es' and default gameplay settings", file, e);
			defaultLanguage = ModLanguage.ES;
			KnockerConfig.resetToDefaults();
		}
	}

	public static ModLanguage defaultLanguage() {
		return defaultLanguage;
	}

	public static ModLanguage of(ServerPlayer player) {
		if (player != null) {
			if (player.entityTags().contains(TAG_ES)) {
				return ModLanguage.ES;
			}
			if (player.entityTags().contains(TAG_EN)) {
				return ModLanguage.EN;
			}
		}
		return defaultLanguage;
	}

	public static void setPlayerLanguage(ServerPlayer player, ModLanguage language) {
		player.removeTag(TAG_ES);
		player.removeTag(TAG_EN);
		player.addTag(language == ModLanguage.ES ? TAG_ES : TAG_EN);
	}

	public static void resetPlayerLanguage(ServerPlayer player) {
		player.removeTag(TAG_ES);
		player.removeTag(TAG_EN);
	}

	public static ModLanguage toggle(ServerPlayer player) {
		ModLanguage next = of(player) == ModLanguage.ES ? ModLanguage.EN : ModLanguage.ES;
		setPlayerLanguage(player, next);
		return next;
	}

	/**
	 * Handles ".lang", ".lang es", ".lang en" and ".lang reset". Returns the message to send to the player.
	 */
	public static String handleLangCommand(ServerPlayer player, String arg) {
		if (arg == null || arg.isEmpty()) {
			ModLanguage current = of(player);
			return BondManager.PREFIX + "§7" + Translations.format(current, "messages.lang_current", "language", current.getDisplayName());
		}
		if (arg.equalsIgnoreCase("reset")) {
			resetPlayerLanguage(player);
			ModLanguage current = of(player);
			return BondManager.PREFIX + "§7" + Translations.format(current, "messages.lang_reset", "language", current.getDisplayName());
		}
		ModLanguage language = ModLanguage.byCode(arg);
		if (language == null) {
			return BondManager.PREFIX + Translations.text(of(player), "messages.lang_usage");
		}
		setPlayerLanguage(player, language);
		return BondManager.PREFIX + "§a" + Translations.format(language, "messages.lang_set", "language", language.getDisplayName());
	}
}
