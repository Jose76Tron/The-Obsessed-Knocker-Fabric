package io.github.jose76tron.obsessedknocker.registry;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

public final class ModEntities {
	public static final ResourceKey<EntityType<?>> KNOCKER_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, ObsessedKnocker.id("knocker"));

	public static final EntityType<KnockerEntity> KNOCKER = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			KNOCKER_KEY,
			EntityType.Builder.of(KnockerEntity::new, MobCategory.MONSTER)
					.sized(0.6F, 1.8F)
					.eyeHeight(1.62F)
					.clientTrackingRange(10)
					.updateInterval(2)
					.fireImmune()
					.noLootTable()
					.build(KNOCKER_KEY)
	);

	private ModEntities() {
	}

	public static void init() {
		FabricDefaultAttributeRegistry.register(KNOCKER, KnockerEntity.createAttributes());
	}
}
