package io.github.jose76tron.obsessedknocker.mixin.compat.patpat;

import io.github.jose76tron.obsessedknocker.game.KnockerMoodManager;
import net.lopymine.patpat.packet.PatPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Optional PatPat compatibility. PatPat 1.3.x has no public event API, so this mixin listens at
 * the point where an incoming pat has already passed all of PatPat's own checks (sender allowed,
 * rate limit, valid living and visible target) and before it is broadcast to nearby players.
 *
 * <p>Only applied when PatPat is loaded; see {@code ObsessedKnockerMixinPlugin}.
 */
@Mixin(targets = "net.lopymine.patpat.server.packet.PatPatServerPacketManager")
public abstract class PatPatServerPacketManagerMixin {
	@Inject(
			method = "handlePacket(Lnet/minecraft/server/level/ServerPlayer;Lnet/lopymine/patpat/packet/PatPacket;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;chunkPosition()Lnet/minecraft/world/level/ChunkPos;"),
			require = 0
	)
	private static void obsessedknocker$onPat(ServerPlayer sender, PatPacket<ServerLevel, ?> packet, CallbackInfo ci) {
		if (sender == null || packet == null || !(sender.level() instanceof ServerLevel level)) {
			return;
		}
		try {
			Entity patted = packet.getPattedEntity(level);
			if (patted instanceof LivingEntity living) {
				KnockerMoodManager.onPlayerPatEntity(sender, level, living);
			}
		} catch (RuntimeException ignored) {
			// A compatibility failure must never interfere with PatPat's own pat handling.
		}
	}
}
