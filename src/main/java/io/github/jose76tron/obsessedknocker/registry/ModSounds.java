package io.github.jose76tron.obsessedknocker.registry;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/**
 * All custom sound events of the addon, registered on the Java sound registry.
 */
public final class ModSounds {
	public static final SoundEvent KNOCKER_IDLE = register("knocker.idle");
	public static final SoundEvent KNOCKER_SPAWN = register("knocker.spawn");
	public static final SoundEvent KNOCKER_BREATH = register("knocker.breath");
	public static final SoundEvent KNOCKER_SCARE = register("knocker.scare");
	public static final SoundEvent KNOCKER_DEATH = register("knocker.death");
	public static final SoundEvent KNOCKER_HIT = register("knocker.hit");
	public static final SoundEvent KNOCKER_WHISTLE = register("knocker.whistle");
	public static final SoundEvent KNOCKER_SOUNDDOOR = register("knocker.sounddoor");
	public static final SoundEvent KNOCKER_SOUNDWINDOW = register("knocker.soundwindow");
	public static final SoundEvent KNOCKER_MUSIC = register("knocker.music");
	public static final SoundEvent KNOCKER_MUSIC_LULLABY = register("knocker.music_lullaby");
	public static final SoundEvent KNOCKER_MUSIC_SHADOWS = register("knocker.music_shadows");
	public static final SoundEvent KNOCKER_MUSIC_DAY = register("knocker.music_day");
	public static final SoundEvent KNOCKER_SING_SHORT = register("knocker.sing_short");
	public static final SoundEvent KNOCKER_SING_LONG = register("knocker.sing_long");
	public static final SoundEvent KNOCKER_KNOCK_POLITE = register("knocker.knock_polite");
	public static final SoundEvent KNOCKER_HUFF = register("knocker.huff");

	private ModSounds() {
	}

	private static SoundEvent register(String path) {
		Identifier id = ObsessedKnocker.id(path);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	public static void init() {
		// Triggers class loading / static registration.
	}
}
