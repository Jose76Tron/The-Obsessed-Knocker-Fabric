package io.github.jose76tron.obsessedknocker.client;

import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Client-side ambient music tied to natural Knocker visits.
 *
 * While a natural visit is active and the Knocker is loaded near the player, a subtle
 * music-box loop fades in and replaces vanilla background music; when the visit ends
 * (or the Knocker leaves) it fades out.
 *
 * Tracks:
 * - Night visits pick at random among three night tracks (never the same one twice in a row).
 * - Day visits (the walking follower chasing/following you in daylight) play a dedicated
 *   playful-creepy tiptoe music-box track at a clearly audible volume.
 */
public final class KnockerAmbientMusic {
	private static final SoundEvent[] NIGHT_TRACKS = {
			ModSounds.KNOCKER_MUSIC, ModSounds.KNOCKER_MUSIC_LULLABY, ModSounds.KNOCKER_MUSIC_SHADOWS
	};
	private static final float NIGHT_VOLUME = 0.80F;
	private static final float DAY_VOLUME = 0.60F;
	private static final int FADE_IN_TICKS = 70;
	private static final int FADE_OUT_TICKS = 45;
	private static final double HEAR_RANGE = 96.0;
	/** If the looping sound ever reports inactive after this long, restart it. */
	private static final int RESTART_CHECK_TICKS = 100;

	private static KnockerMusicSound activeSound;
	private static float currentVolume;
	private static float lastTarget;
	private static int soundTicks;
	/** 1 = night pool, 2 = daytime follower track. */
	private static int activeMode;
	private static String activeTrackId = "";
	private static int lastNightTrack = -1;

	private KnockerAmbientMusic() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(KnockerAmbientMusic::tick);
	}

	/** True while the Knocker music track is active or fading out (also used by tests). */
	public static boolean isPlaying() {
		return activeSound != null;
	}

	/** Identifier of the sound event currently chosen (e.g. "obsessedknocker:knocker.music_day"), or "". */
	public static String currentTrackId() {
		return activeTrackId;
	}

	private static void tick(Minecraft mc) {
		int mode = targetMode(mc);
		boolean shouldPlay = mode != 0;
		float target = mode == 1 ? NIGHT_VOLUME : (mode == 2 ? DAY_VOLUME : 0.0F);

		if (shouldPlay) {
			// Replace any vanilla background music that is playing, and keep it from taking over.
			if (mc.getMusicManager().getCurrentMusicTranslationKey() != null) {
				mc.getMusicManager().stopPlaying();
			}
			boolean modeChanged = activeSound != null && activeMode != mode;
			boolean needStart = activeSound == null || modeChanged;
			if (!needStart && soundTicks > RESTART_CHECK_TICKS && !mc.getSoundManager().isActive(activeSound)) {
				needStart = true;
			}
			if (needStart) {
				stopSound(mc);
				if (modeChanged || lastTarget <= 0.0F) {
					currentVolume = 0.0F;
				}
				SoundEvent track = chooseTrack(mode);
				activeSound = new KnockerMusicSound(track);
				activeTrackId = track.location().toString();
				activeMode = mode;
				soundTicks = 0;
				mc.getSoundManager().play(activeSound);
			}
			lastTarget = target;
			currentVolume = Math.min(target, currentVolume + Math.max(0.01F, target) / FADE_IN_TICKS);
			soundTicks++;
			if (activeSound != null) {
				activeSound.setFadeVolume(currentVolume);
			}
		} else if (activeSound != null) {
			currentVolume -= Math.max(0.05F, lastTarget) / FADE_OUT_TICKS;
			if (currentVolume <= 0.0F) {
				stopSound(mc);
				currentVolume = 0.0F;
				lastTarget = 0.0F;
				activeMode = 0;
				activeTrackId = "";
			} else {
				activeSound.setFadeVolume(currentVolume);
			}
		}
	}

	private static SoundEvent chooseTrack(int mode) {
		if (mode == 2) {
			return ModSounds.KNOCKER_MUSIC_DAY;
		}
		ThreadLocalRandom random = ThreadLocalRandom.current();
		int idx = random.nextInt(NIGHT_TRACKS.length);
		if (NIGHT_TRACKS.length > 1 && idx == lastNightTrack) {
			idx = (idx + 1 + random.nextInt(NIGHT_TRACKS.length - 1)) % NIGHT_TRACKS.length;
		}
		lastNightTrack = idx;
		return NIGHT_TRACKS[idx];
	}

	/** 0 = no natural visit nearby, 1 = night visit, 2 = day visit (night wins if both). */
	private static int targetMode(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.isSpectator()) {
			return 0;
		}
		try {
			List<KnockerEntity> nearby = mc.level.getEntitiesOfClass(KnockerEntity.class,
					mc.player.getBoundingBox().inflate(HEAR_RANGE),
					k -> k.isAlive() && !k.isRemoved() && k.getVisitKind() > 0);
			int mode = 0;
			for (KnockerEntity k : nearby) {
				if (k.getVisitKind() == 1) {
					return 1;
				}
				if (k.getVisitKind() == 2) {
					mode = 2;
				}
			}
			return mode;
		} catch (Exception e) {
			return 0;
		}
	}

	private static void stopSound(Minecraft mc) {
		if (activeSound != null) {
			try {
				mc.getSoundManager().stop(activeSound);
			} catch (Exception ignored) {
			}
			activeSound = null;
		}
	}

	/** Looping stereo music-bed sound on the MUSIC channel, unaffected by 3D attenuation. */
	private static final class KnockerMusicSound extends AbstractSoundInstance {
		private KnockerMusicSound(SoundEvent soundEvent) {
			super(soundEvent, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
			this.looping = true;
			this.relative = true;
			this.volume = 0.0F;
			this.pitch = 1.0F;
			this.attenuation = SoundInstance.Attenuation.NONE;
			this.x = 0.0;
			this.y = 0.0;
			this.z = 0.0;
		}

		private void setFadeVolume(float volume) {
			this.volume = Math.max(0.0F, Math.min(1.0F, volume));
		}
	}
}
