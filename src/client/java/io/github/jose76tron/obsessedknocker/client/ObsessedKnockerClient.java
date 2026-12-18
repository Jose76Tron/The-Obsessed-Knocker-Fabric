package io.github.jose76tron.obsessedknocker.client;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import io.github.jose76tron.obsessedknocker.network.OpenMenuPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.Registry;

public class ObsessedKnockerClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(KnockerModel.LAYER, KnockerModel::createBodyLayer);

		// In 26.4 entity renderers live in the client registry BuiltInClientRegistries.ENTITY_RENDERER,
		// keyed by the entity type id.
		EntityRendererProvider<KnockerEntity> provider = KnockerRenderer::new;
		Registry.register(BuiltInClientRegistries.ENTITY_RENDERER, ObsessedKnocker.id("knocker"), provider);

		ClientPlayNetworking.registerGlobalReceiver(OpenMenuPayload.TYPE, (payload, context) -> {
			context.client().execute(() -> context.client().setScreenAndShow(new KnockerScreen(payload)));
		});

		KnockerAmbientMusic.register();
	}
}
