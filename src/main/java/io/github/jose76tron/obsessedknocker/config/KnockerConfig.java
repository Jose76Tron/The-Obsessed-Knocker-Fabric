package io.github.jose76tron.obsessedknocker.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.jose76tron.obsessedknocker.ObsessedKnocker;

import java.nio.file.Path;

/**
 * Gameplay configuration stored in config/obsessedknocker.json (written and loaded by
 * {@link io.github.jose76tron.obsessedknocker.i18n.KnockerLang}).
 *
 * Parsing is tolerant: a missing key, a value of another type, NaN/infinite numbers or values
 * outside their allowed range fall back to the default and log a warning (never throws).
 */
public final class KnockerConfig {
	private static final String KEY_LANGUAGE = "language";
	private static final String KEY_ALLOW_NATURAL_SPAWN = "allow_natural_spawn";
	private static final String KEY_SPAWN_CHANCE_PER_NIGHT = "spawn_chance_per_night";
	private static final String KEY_MIN_NIGHTS_BETWEEN_VISITS = "min_nights_between_visits";
	private static final String KEY_EXTRA_RANDOM_NIGHTS = "extra_random_nights";
	private static final String KEY_VISIT_DURATION_SECONDS = "visit_duration_seconds";
	private static final String KEY_JUMPSCARE_ENABLED = "jumpscare_enabled";
	private static final String KEY_JUMPSCARE_COOLDOWN_SECONDS = "jumpscare_cooldown_seconds";
	private static final String KEY_DAY_STALK_ENABLED = "day_stalk_enabled";
	private static final String KEY_DAY_STALK_CHANCE_PER_DAY = "day_stalk_chance_per_day";
	private static final String KEY_DAY_STALK_MIN_DAYS_BETWEEN = "day_stalk_min_days_between";
	private static final String KEY_DAY_STALK_EXTRA_RANDOM_DAYS = "day_stalk_extra_random_days";
	private static final String KEY_DAY_STALK_DURATION_SECONDS = "day_stalk_duration_seconds";
	private static final String KEY_NIGHT_CHANCE_AFTER_DAY_STALK = "night_chance_after_day_stalk";
	private static final String KEY_NOON_KNOCK_ENABLED = "noon_knock_enabled";
	private static final String KEY_NOON_KNOCK_CHANCE_PER_DAY = "noon_knock_chance_per_day";
	private static final String KEY_PATPAT_JEALOUSY_ENABLED = "patpat_jealousy_enabled";

	private static final boolean DEFAULT_ALLOW_NATURAL_SPAWN = true;
	private static final double DEFAULT_SPAWN_CHANCE_PER_NIGHT = 0.25;
	private static final int DEFAULT_MIN_NIGHTS_BETWEEN_VISITS = 2;
	private static final int DEFAULT_EXTRA_RANDOM_NIGHTS = 3;
	private static final int DEFAULT_VISIT_DURATION_SECONDS = 180;
	private static final boolean DEFAULT_JUMPSCARE_ENABLED = true;
	private static final int DEFAULT_JUMPSCARE_COOLDOWN_SECONDS = 1200;
	private static final boolean DEFAULT_DAY_STALK_ENABLED = true;
	private static final double DEFAULT_DAY_STALK_CHANCE_PER_DAY = 0.12;
	private static final int DEFAULT_DAY_STALK_MIN_DAYS_BETWEEN = 3;
	private static final int DEFAULT_DAY_STALK_EXTRA_RANDOM_DAYS = 4;
	private static final int DEFAULT_DAY_STALK_DURATION_SECONDS = 120;
	private static final double DEFAULT_NIGHT_CHANCE_AFTER_DAY_STALK = 0.90;
	private static final boolean DEFAULT_NOON_KNOCK_ENABLED = true;
	private static final double DEFAULT_NOON_KNOCK_CHANCE_PER_DAY = 0.12;
	private static final boolean DEFAULT_PATPAT_JEALOUSY_ENABLED = true;

	private static final double SPAWN_CHANCE_MIN = 0.0;
	private static final double SPAWN_CHANCE_MAX = 1.0;
	private static final int MIN_NIGHTS_MIN = 1;
	private static final int MIN_NIGHTS_MAX = 30;
	private static final int EXTRA_NIGHTS_MIN = 0;
	private static final int EXTRA_NIGHTS_MAX = 30;
	private static final int VISIT_DURATION_MIN = 5;
	private static final int VISIT_DURATION_MAX = 900;
	private static final int JUMPSCARE_COOLDOWN_MIN = 0;
	private static final int JUMPSCARE_COOLDOWN_MAX = 7200;
	private static final double DAY_STALK_CHANCE_MIN = 0.0;
	private static final double DAY_STALK_CHANCE_MAX = 1.0;
	private static final int DAY_STALK_MIN_DAYS_MIN = 1;
	private static final int DAY_STALK_MIN_DAYS_MAX = 30;
	private static final int DAY_STALK_EXTRA_DAYS_MIN = 0;
	private static final int DAY_STALK_EXTRA_DAYS_MAX = 30;
	private static final int DAY_STALK_DURATION_MIN = 5;
	private static final int DAY_STALK_DURATION_MAX = 600;
	private static final double NIGHT_CHANCE_AFTER_DAY_STALK_MIN = 0.0;
	private static final double NIGHT_CHANCE_AFTER_DAY_STALK_MAX = 1.0;
	private static final double NOON_KNOCK_CHANCE_MIN = 0.0;
	private static final double NOON_KNOCK_CHANCE_MAX = 1.0;

	private static volatile boolean allowNaturalSpawn = DEFAULT_ALLOW_NATURAL_SPAWN;
	private static volatile double spawnChancePerNight = DEFAULT_SPAWN_CHANCE_PER_NIGHT;
	private static volatile int minNightsBetweenVisits = DEFAULT_MIN_NIGHTS_BETWEEN_VISITS;
	private static volatile int extraRandomNights = DEFAULT_EXTRA_RANDOM_NIGHTS;
	private static volatile int visitDurationSeconds = DEFAULT_VISIT_DURATION_SECONDS;
	private static volatile boolean jumpscareEnabled = DEFAULT_JUMPSCARE_ENABLED;
	private static volatile int jumpscareCooldownSeconds = DEFAULT_JUMPSCARE_COOLDOWN_SECONDS;
	private static volatile boolean dayStalkEnabled = DEFAULT_DAY_STALK_ENABLED;
	private static volatile double dayStalkChancePerDay = DEFAULT_DAY_STALK_CHANCE_PER_DAY;
	private static volatile int dayStalkMinDaysBetween = DEFAULT_DAY_STALK_MIN_DAYS_BETWEEN;
	private static volatile int dayStalkExtraRandomDays = DEFAULT_DAY_STALK_EXTRA_RANDOM_DAYS;
	private static volatile int dayStalkDurationSeconds = DEFAULT_DAY_STALK_DURATION_SECONDS;
	private static volatile double nightChanceAfterDayStalk = DEFAULT_NIGHT_CHANCE_AFTER_DAY_STALK;
	private static volatile boolean noonKnockEnabled = DEFAULT_NOON_KNOCK_ENABLED;
	private static volatile double noonKnockChancePerDay = DEFAULT_NOON_KNOCK_CHANCE_PER_DAY;
	private static volatile boolean patpatJealousyEnabled = DEFAULT_PATPAT_JEALOUSY_ENABLED;

	private KnockerConfig() {
	}

	public static synchronized void resetToDefaults() {
		allowNaturalSpawn = DEFAULT_ALLOW_NATURAL_SPAWN;
		spawnChancePerNight = DEFAULT_SPAWN_CHANCE_PER_NIGHT;
		minNightsBetweenVisits = DEFAULT_MIN_NIGHTS_BETWEEN_VISITS;
		extraRandomNights = DEFAULT_EXTRA_RANDOM_NIGHTS;
		visitDurationSeconds = DEFAULT_VISIT_DURATION_SECONDS;
		jumpscareEnabled = DEFAULT_JUMPSCARE_ENABLED;
		jumpscareCooldownSeconds = DEFAULT_JUMPSCARE_COOLDOWN_SECONDS;
		dayStalkEnabled = DEFAULT_DAY_STALK_ENABLED;
		dayStalkChancePerDay = DEFAULT_DAY_STALK_CHANCE_PER_DAY;
		dayStalkMinDaysBetween = DEFAULT_DAY_STALK_MIN_DAYS_BETWEEN;
		dayStalkExtraRandomDays = DEFAULT_DAY_STALK_EXTRA_RANDOM_DAYS;
		dayStalkDurationSeconds = DEFAULT_DAY_STALK_DURATION_SECONDS;
		nightChanceAfterDayStalk = DEFAULT_NIGHT_CHANCE_AFTER_DAY_STALK;
		noonKnockEnabled = DEFAULT_NOON_KNOCK_ENABLED;
		noonKnockChancePerDay = DEFAULT_NOON_KNOCK_CHANCE_PER_DAY;
		patpatJealousyEnabled = DEFAULT_PATPAT_JEALOUSY_ENABLED;
	}

	public static synchronized void load(JsonObject root, Path source) {
		if (root == null) {
			ObsessedKnocker.LOGGER.warn("Missing config object in {}; using gameplay defaults", source);
			resetToDefaults();
			return;
		}
		allowNaturalSpawn = readBoolean(root, KEY_ALLOW_NATURAL_SPAWN, DEFAULT_ALLOW_NATURAL_SPAWN, source);
		spawnChancePerNight = readDouble(root, KEY_SPAWN_CHANCE_PER_NIGHT, DEFAULT_SPAWN_CHANCE_PER_NIGHT,
				SPAWN_CHANCE_MIN, SPAWN_CHANCE_MAX, source);
		minNightsBetweenVisits = readInt(root, KEY_MIN_NIGHTS_BETWEEN_VISITS, DEFAULT_MIN_NIGHTS_BETWEEN_VISITS,
				MIN_NIGHTS_MIN, MIN_NIGHTS_MAX, source);
		extraRandomNights = readInt(root, KEY_EXTRA_RANDOM_NIGHTS, DEFAULT_EXTRA_RANDOM_NIGHTS,
				EXTRA_NIGHTS_MIN, EXTRA_NIGHTS_MAX, source);
		visitDurationSeconds = readInt(root, KEY_VISIT_DURATION_SECONDS, DEFAULT_VISIT_DURATION_SECONDS,
				VISIT_DURATION_MIN, VISIT_DURATION_MAX, source);
		jumpscareEnabled = readBoolean(root, KEY_JUMPSCARE_ENABLED, DEFAULT_JUMPSCARE_ENABLED, source);
		jumpscareCooldownSeconds = readInt(root, KEY_JUMPSCARE_COOLDOWN_SECONDS, DEFAULT_JUMPSCARE_COOLDOWN_SECONDS,
				JUMPSCARE_COOLDOWN_MIN, JUMPSCARE_COOLDOWN_MAX, source);
		dayStalkEnabled = readBoolean(root, KEY_DAY_STALK_ENABLED, DEFAULT_DAY_STALK_ENABLED, source);
		dayStalkChancePerDay = readDouble(root, KEY_DAY_STALK_CHANCE_PER_DAY, DEFAULT_DAY_STALK_CHANCE_PER_DAY,
				DAY_STALK_CHANCE_MIN, DAY_STALK_CHANCE_MAX, source);
		dayStalkMinDaysBetween = readInt(root, KEY_DAY_STALK_MIN_DAYS_BETWEEN, DEFAULT_DAY_STALK_MIN_DAYS_BETWEEN,
				DAY_STALK_MIN_DAYS_MIN, DAY_STALK_MIN_DAYS_MAX, source);
		dayStalkExtraRandomDays = readInt(root, KEY_DAY_STALK_EXTRA_RANDOM_DAYS, DEFAULT_DAY_STALK_EXTRA_RANDOM_DAYS,
				DAY_STALK_EXTRA_DAYS_MIN, DAY_STALK_EXTRA_DAYS_MAX, source);
		dayStalkDurationSeconds = readInt(root, KEY_DAY_STALK_DURATION_SECONDS, DEFAULT_DAY_STALK_DURATION_SECONDS,
				DAY_STALK_DURATION_MIN, DAY_STALK_DURATION_MAX, source);
		nightChanceAfterDayStalk = readDouble(root, KEY_NIGHT_CHANCE_AFTER_DAY_STALK, DEFAULT_NIGHT_CHANCE_AFTER_DAY_STALK,
				NIGHT_CHANCE_AFTER_DAY_STALK_MIN, NIGHT_CHANCE_AFTER_DAY_STALK_MAX, source);
		noonKnockEnabled = readBoolean(root, KEY_NOON_KNOCK_ENABLED, DEFAULT_NOON_KNOCK_ENABLED, source);
		noonKnockChancePerDay = readDouble(root, KEY_NOON_KNOCK_CHANCE_PER_DAY, DEFAULT_NOON_KNOCK_CHANCE_PER_DAY,
				NOON_KNOCK_CHANCE_MIN, NOON_KNOCK_CHANCE_MAX, source);
		patpatJealousyEnabled = readBoolean(root, KEY_PATPAT_JEALOUSY_ENABLED, DEFAULT_PATPAT_JEALOUSY_ENABLED, source);
	}

	/** Complete template (language + every gameplay key) used when creating the config file. */
	public static synchronized JsonObject defaultJson() {
		JsonObject json = new JsonObject();
		json.addProperty(KEY_LANGUAGE, "es");
		json.addProperty(KEY_ALLOW_NATURAL_SPAWN, DEFAULT_ALLOW_NATURAL_SPAWN);
		json.addProperty(KEY_SPAWN_CHANCE_PER_NIGHT, DEFAULT_SPAWN_CHANCE_PER_NIGHT);
		json.addProperty(KEY_MIN_NIGHTS_BETWEEN_VISITS, DEFAULT_MIN_NIGHTS_BETWEEN_VISITS);
		json.addProperty(KEY_EXTRA_RANDOM_NIGHTS, DEFAULT_EXTRA_RANDOM_NIGHTS);
		json.addProperty(KEY_VISIT_DURATION_SECONDS, DEFAULT_VISIT_DURATION_SECONDS);
		json.addProperty(KEY_JUMPSCARE_ENABLED, DEFAULT_JUMPSCARE_ENABLED);
		json.addProperty(KEY_JUMPSCARE_COOLDOWN_SECONDS, DEFAULT_JUMPSCARE_COOLDOWN_SECONDS);
		json.addProperty(KEY_DAY_STALK_ENABLED, DEFAULT_DAY_STALK_ENABLED);
		json.addProperty(KEY_DAY_STALK_CHANCE_PER_DAY, DEFAULT_DAY_STALK_CHANCE_PER_DAY);
		json.addProperty(KEY_DAY_STALK_MIN_DAYS_BETWEEN, DEFAULT_DAY_STALK_MIN_DAYS_BETWEEN);
		json.addProperty(KEY_DAY_STALK_EXTRA_RANDOM_DAYS, DEFAULT_DAY_STALK_EXTRA_RANDOM_DAYS);
		json.addProperty(KEY_DAY_STALK_DURATION_SECONDS, DEFAULT_DAY_STALK_DURATION_SECONDS);
		json.addProperty(KEY_NIGHT_CHANCE_AFTER_DAY_STALK, DEFAULT_NIGHT_CHANCE_AFTER_DAY_STALK);
		json.addProperty(KEY_NOON_KNOCK_ENABLED, DEFAULT_NOON_KNOCK_ENABLED);
		json.addProperty(KEY_NOON_KNOCK_CHANCE_PER_DAY, DEFAULT_NOON_KNOCK_CHANCE_PER_DAY);
		json.addProperty(KEY_PATPAT_JEALOUSY_ENABLED, DEFAULT_PATPAT_JEALOUSY_ENABLED);
		return json;
	}

	public static boolean allowNaturalSpawn() {
		return allowNaturalSpawn;
	}

	public static double spawnChancePerNight() {
		return spawnChancePerNight;
	}

	public static int minNightsBetweenVisits() {
		return minNightsBetweenVisits;
	}

	public static int extraRandomNights() {
		return extraRandomNights;
	}

	public static int visitDurationSeconds() {
		return visitDurationSeconds;
	}

	public static int visitDurationTicks() {
		return visitDurationSeconds * 20;
	}

	public static boolean jumpscareEnabled() {
		return jumpscareEnabled;
	}

	public static int jumpscareCooldownSeconds() {
		return jumpscareCooldownSeconds;
	}

	public static int jumpscareCooldownTicks() {
		return jumpscareCooldownSeconds * 20;
	}

	public static int maxGapNights() {
		return 1 + minNightsBetweenVisits + extraRandomNights;
	}

	// ------------------------------------------------------------------ daytime stalking

	public static boolean dayStalkEnabled() {
		return dayStalkEnabled;
	}

	public static double dayStalkChancePerDay() {
		return dayStalkChancePerDay;
	}

	public static int dayStalkMinDaysBetween() {
		return dayStalkMinDaysBetween;
	}

	public static int dayStalkExtraRandomDays() {
		return dayStalkExtraRandomDays;
	}

	public static int dayStalkDurationSeconds() {
		return dayStalkDurationSeconds;
	}

	public static int dayStalkDurationTicks() {
		return dayStalkDurationSeconds * 20;
	}

	/** Chance of a night visit on a night preceded by a day stalk (ignores the rest). */
	public static double nightChanceAfterDayStalk() {
		return nightChanceAfterDayStalk;
	}

	public static int maxDayGapDays() {
		return 1 + dayStalkMinDaysBetween + dayStalkExtraRandomDays;
	}

	// ------------------------------------------------------------------ noon visit (polite door knock + gift)

	public static boolean noonKnockEnabled() {
		return noonKnockEnabled;
	}

	public static double noonKnockChancePerDay() {
		return noonKnockChancePerDay;
	}

	// ------------------------------------------------------------------ optional PatPat integration

	/** Whether patting a living entity with the optional PatPat mod can make the Knocker jealous. */
	public static boolean patpatJealousyEnabled() {
		return patpatJealousyEnabled;
	}

	// ------------------------------------------------------------------ tolerant readers

	private static boolean readBoolean(JsonObject root, String key, boolean defaultValue, Path source) {
		JsonElement element = root.get(key);
		if (element == null) {
			warnMissing(key, source, defaultValue);
			return defaultValue;
		}
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
			warnInvalid(key, source, element, defaultValue);
			return defaultValue;
		}
		try {
			return element.getAsBoolean();
		} catch (RuntimeException e) {
			warnInvalid(key, source, element, defaultValue);
			return defaultValue;
		}
	}

	private static double readDouble(JsonObject root, String key, double defaultValue, double min, double max, Path source) {
		JsonElement element = root.get(key);
		if (element == null) {
			warnMissing(key, source, defaultValue);
			return defaultValue;
		}
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
			warnInvalid(key, source, element, defaultValue);
			return defaultValue;
		}
		try {
			double value = element.getAsDouble();
			if (!Double.isFinite(value) || value < min || value > max) {
				warnInvalid(key, source, element, defaultValue);
				return defaultValue;
			}
			return value;
		} catch (RuntimeException e) {
			warnInvalid(key, source, element, defaultValue);
			return defaultValue;
		}
	}

	private static int readInt(JsonObject root, String key, int defaultValue, int min, int max, Path source) {
		JsonElement element = root.get(key);
		if (element == null) {
			warnMissing(key, source, defaultValue);
			return defaultValue;
		}
		if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
			warnInvalid(key, source, element, defaultValue);
			return defaultValue;
		}
		try {
			double value = element.getAsDouble();
			if (!Double.isFinite(value) || value != Math.rint(value) || value < min || value > max) {
				warnInvalid(key, source, element, defaultValue);
				return defaultValue;
			}
			return (int) value;
		} catch (RuntimeException e) {
			warnInvalid(key, source, element, defaultValue);
			return defaultValue;
		}
	}

	private static void warnMissing(String key, Path source, Object defaultValue) {
		ObsessedKnocker.LOGGER.warn("Missing '{}' in {}; using default {}", key, source, defaultValue);
	}

	private static void warnInvalid(String key, Path source, JsonElement value, Object defaultValue) {
		ObsessedKnocker.LOGGER.warn("Invalid value for '{}' in {}: {}; using default {}", key, source, value, defaultValue);
	}
}
