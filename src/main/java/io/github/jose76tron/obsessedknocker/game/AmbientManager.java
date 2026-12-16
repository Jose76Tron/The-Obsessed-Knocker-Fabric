package io.github.jose76tron.obsessedknocker.game;

import io.github.jose76tron.obsessedknocker.bond.BondManager;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.entity.KnockerMode;
import io.github.jose76tron.obsessedknocker.i18n.KnockerLang;
import io.github.jose76tron.obsessedknocker.i18n.Translations;
import io.github.jose76tron.obsessedknocker.registry.ModEntities;
import io.github.jose76tron.obsessedknocker.registry.ModSounds;
import io.github.jose76tron.obsessedknocker.util.KnockerUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Ambient spooky awareness from fakkel.mcfunction: breath, distant whistles, dark action bar
 * messages and the "darkness" flicker when the Knocker is close but unseen. Runs every second.
 */
public final class AmbientManager {
	private AmbientManager() {
	}

	public static void tick(MinecraftServer server) {
		ThreadLocalRandom random = ThreadLocalRandom.current();
		for (ServerLevel level : server.getAllLevels()) {
			List<KnockerEntity> knockers = new java.util.ArrayList<>(level.getEntities(ModEntities.KNOCKER,
					k -> k.isAlive() && !k.isRemoved() && (k.getMode() == KnockerMode.STALK || k.getMode() == KnockerMode.PLAY)));
			if (knockers.isEmpty()) {
				continue;
			}
			for (KnockerEntity knocker : knockers) {
				ServerPlayer nearest = KnockerManager.nearestPlayer(level, knocker, 48.0);
				if (nearest == null) {
					continue;
				}
				double dist = nearest.distanceTo(knocker);
				int tier = BondManager.getTier(nearest);

				// subtle breath within 24 blocks (not while rushing / guardian)
				if (dist <= 24.0 && random.nextInt(30) == 0) {
					KnockerUtil.playSound(level, knocker, ModSounds.KNOCKER_BREATH, SoundSource.HOSTILE, 0.45F, 1.0F, 24.0);
				}
				// rare whistle heard at distance (12..48 blocks)
				if (dist > 12.0 && dist <= 48.0 && random.nextInt(120) == 0) {
					KnockerUtil.playSound(level, knocker, ModSounds.KNOCKER_WHISTLE, SoundSource.HOSTILE, 0.6F, 1.0F, 48.0);
				}
				// very rare action bar "..."
				if (dist <= 32.0 && random.nextInt(200) == 0) {
					for (ServerPlayer p : level.players()) {
						if (p.distanceTo(knocker) <= 32.0) {
							p.sendSystemMessage(Component.literal("§8..."), true);
						}
					}
				}
				// ultra rare "You are not alone." for Stranger and Familiar tiers
				if (dist <= 20.0 && (tier == 0 || tier == 2) && random.nextInt(320) == 0) {
					for (ServerPlayer p : level.players()) {
						if (p.distanceTo(knocker) <= 20.0 && BondManager.getTier(p) == tier) {
							p.sendSystemMessage(Component.literal(Translations.text(KnockerLang.of(p), "messages.ambient_not_alone")), true);
						}
					}
				}
				// darkness flicker when very close and unseen
				if (dist <= 8.0 && random.nextInt(160) == 0) {
					for (ServerPlayer p : level.players()) {
						if (p.distanceTo(knocker) <= 8.0) {
							p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, false, false));
						}
					}
				}
			}
		}
	}
}
