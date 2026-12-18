package io.github.jose76tron.obsessedknocker.client;

import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

import java.util.List;

/**
 * Client-side ambient music tied to natural Knocker visits.
 *
 * While a natural visit is active and the Knocker is loaded near the player, a subtle
 * music-box loop (KNOCKER_MUSIC) fades in and replaces vanilla background music; when the
 * visit ends (or the Knocker leaves) it fades out. Nights with a visit are also recognizable
 * by the music. The track is a bit louder during night visits than during day visits.
 */
public final class KnockerAmbientMusic {
	private static final float NIGHT_VOLUME = 0.80F;
	private static final float DAY_VOLUME = 0.45F;
	private static final int FADE_IN_TICKS = 70;
	private static final int FADE_OUT_TICKS = 45;
	private static final double HEAR_RANGE = 96.0;
	/** If the looping sound ever reports inactive after this long, restart it. */
	private static final int RESTART_CHECK_TICKS = 100;

	private static KnockerMusicSound activeSound;
	private static float currentVolume;
	private static float lastTarget;
	private static int soundTicks;

	private KnockerAmbientMusic() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(KnockerAmbientMusic::tick);
	}

	/** True while the Knocker music track is active or fading out (also used by tests). */
	public static boolean isPlaying() {
		return activeSound != null;
	}

	private static void tick(Minecraft mc) {
		float target = targetVolume(mc);
		boolean shouldPlay = target > 0.0F;

		if (shouldPlay) {
			// Replace any vanilla background music that is playing, and keep it from taking over.
			if (mc.getMusicManager().getCurrentMusicTranslationKey() != null) {
				mc.getMusicManager().stopPlaying();
			}
			boolean needStart = activeSound == null;
			if (!needStart && soundTicks > RESTART_CHECK_TICKS && !mc.getSoundManager().isActive(activeSound)) {
				needStart = true;
			}
			if (needStart) {
				stopSound(mc);
				activeSound = new KnockerMusicSound();
				soundTicks = 0;
				if (lastTarget <= 0.0F) {
					currentVolume = 0.0F;
				}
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
			} else {
				activeSound.setFadeVolume(currentVolume);
			}
		}
	}

	private static float targetVolume(Minecraft mc) {
		if (mc.player == null || mc.level == null || mc.player.isSpectator()) {
			return 0.0F;
		}
		try {
			List<KnockerEntity> nearby = mc.level.getEntitiesOfClass(KnockerEntity.class,
					mc.player.getBoundingBox().inflate(HEAR_RANGE),
					k -> k.isAlive() && !k.isRemoved() && k.getVisitKind() > 0);
			float target = 0.0F;
			for (KnockerEntity k : nearby) {
				target = Math.max(target, k.getVisitKind() == 1 ? NIGHT_VOLUME : DAY_VOLUME);
			}
			return target;
		} catch (Exception e) {
			return 0.0F;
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
		private KnockerMusicSound() {
			super(ModSounds.KNOCKER_MUSIC, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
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
