package io.github.jose76tron.obsessedknocker.util;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Collections;

public final class KnockerUtil {
	private KnockerUtil() {
	}

	/** Absolute world clock in ticks (persistent, equivalent of world.getAbsoluteTime()). */
	public static long absoluteTime(ServerLevel level) {
		ServerLevel overworld = level.getServer().overworld();
		return overworld.getOverworldClockTime();
	}

	/** Daytime check following the vanilla 0..24000 day cycle (0 = sunrise). */
	public static boolean isDaytime(ServerLevel level) {
		if (level.dimension() != Level.OVERWORLD) {
			return false;
		}
		long timeOfDay = Math.floorMod(level.getOverworldClockTime(), 24000L);
		return timeOfDay < 12000L;
	}

	public static boolean isNighttime(ServerLevel level) {
		return !isDaytime(level);
	}

	/** Equivalent of entity.teleport(pos, { facingLocation }) */
	public static boolean teleportAndFace(Entity entity, double x, double y, double z, Vec3 lookAt) {
		if (!(entity.level() instanceof ServerLevel level)) {
			return false;
		}
		float[] rot = rotationTowards(new Vec3(x, y + entity.getEyeHeight(), z), lookAt);
		boolean ok = entity.teleportTo(level, x, y, z, Collections.emptySet(), rot[0], rot[1], true);
		if (ok) {
			entity.setYHeadRot(rot[0]);
			entity.setYBodyRot(rot[0]);
		}
		return ok;
	}

	public static float[] rotationTowards(Vec3 from, Vec3 to) {
		double dx = to.x - from.x;
		double dy = to.y - from.y;
		double dz = to.z - from.z;
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) (Mth.atan2(dz, dx) * 180.0F / Math.PI) - 90.0F;
		float pitch = (float) (-(Mth.atan2(dy, horizontal) * 180.0F / Math.PI));
		return new float[]{yaw, pitch};
	}

	public static void face(Entity entity, Vec3 target) {
		float[] rot = rotationTowards(entity.getEyePosition(), target);
		entity.setYRot(rot[0]);
		entity.setXRot(rot[1]);
		entity.setYHeadRot(rot[0]);
		entity.setYBodyRot(rot[0]);
	}

	public static boolean isFree(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
				&& level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty();
	}

	/**
	 * Finds a two-block-high free spot around (x, y, z), preferring the given Y level.
	 */
	public static Vec3 findSafeSpot(ServerLevel level, double x, double y, double z) {
		int bx = Mth.floor(x);
		int by = Mth.floor(y);
		int bz = Mth.floor(z);
		int[] yOffsets = {0, 1, 2, -1, -2, 3, -3};
		int[][] xzOffsets = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
		for (int dy : yOffsets) {
			for (int[] o : xzOffsets) {
				BlockPos pos = new BlockPos(bx + o[0], by + dy, bz + o[1]);
				if (isFree(level, pos)) {
					return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
				}
			}
		}
		return new Vec3(bx + 0.5, y, bz + 0.5);
	}

	public static Vec3 findSurfaceSpot(ServerLevel level, int x, int z) {
		BlockPos top = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		BlockPos pos = top;
		if (pos.getY() <= level.getMinY()) {
			return null;
		}
		// getHeightmapPos returns the first free block above the surface
		if (!isFree(level, pos)) {
			pos = pos.above();
		}
		if (!isFree(level, pos)) {
			return null;
		}
		return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
	}

	/** Plays a sound with a minimum hearing radius; volume scales 1.0 == 16 blocks in vanilla. */
	public static void playSound(ServerLevel level, double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, double minRadius) {
		float scaled = Math.max(volume, (float) (minRadius / 16.0));
		level.playSound(null, x, y, z, sound, source, scaled, pitch);
	}

	public static void playSound(ServerLevel level, Entity entity, SoundEvent sound, SoundSource source, float volume, float pitch, double minRadius) {
		playSound(level, entity.getX(), entity.getY(), entity.getZ(), sound, source, volume, pitch, minRadius);
	}

	public static AABB boxAround(Entity entity, double radius) {
		return entity.getBoundingBox().inflate(radius, radius, radius);
	}
}
