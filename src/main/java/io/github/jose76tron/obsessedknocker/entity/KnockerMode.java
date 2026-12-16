package io.github.jose76tron.obsessedknocker.entity;

/**
 * High level behaviour states of the Knocker, mirroring the night routine of the original addon.
 */
public enum KnockerMode {
	/** Default night behaviour: stalks, stares, knocks, gives gifts, etc. */
	STALK,
	/** Moves to interactive household blocks and "plays" with them (spelen.mcfunction). */
	PLAY,
	/** Steals from chests and hides the loot (dief / transport_items). */
	THIEF,
	/** Hostile chase, triggered when the player pushes the Knocker too far. */
	RUSH,
	/** Protects the player from other monsters for a limited time ("Help" option). */
	GUARDIAN,
	/** Daytime: turns invisible, walks to a bed and vanishes. */
	SLEEP
}
