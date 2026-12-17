package io.github.jose76tron.obsessedknocker.entity;

/**
 * High level behaviour states of the Knocker, mirroring the night routine of the original addon.
 */
public enum KnockerMode {
	/** Default night behaviour: lurks at hidden anchors, freezes when observed and stares from afar. */
	STALK,
	/** Legacy mode (no longer used): old "playing with household blocks" routine; redirected to STALK. */
	PLAY,
	/** Legacy mode (no longer used): old chest thief routine; redirected to STALK. */
	THIEF,
	/** Hostile chase, only triggered when the player attacks the Knocker. */
	RUSH,
	/** Protects the player from other monsters for a limited time ("Help" option). */
	GUARDIAN,
	/** Daytime (bypass only): turns invisible and vanishes after a short while. */
	SLEEP
}
