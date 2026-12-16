package io.github.jose76tron.obsessedknocker.i18n;

/**
 * Languages supported by the Knocker's own text system (dialogue, menus, messages and event lines).
 * The vanilla item/entity names and subtitles are handled by the usual lang/*.json files.
 */
public enum ModLanguage {
	ES("es", "Español"),
	EN("en", "English");

	private final String code;
	private final String displayName;

	ModLanguage(String code, String displayName) {
		this.code = code;
		this.displayName = displayName;
	}

	public String getCode() {
		return code;
	}

	public String getDisplayName() {
		return displayName;
	}

	public static ModLanguage byCode(String code) {
		if (code == null) {
			return null;
		}
		for (ModLanguage language : values()) {
			if (language.code.equalsIgnoreCase(code.trim())) {
				return language;
			}
		}
		return null;
	}
}
