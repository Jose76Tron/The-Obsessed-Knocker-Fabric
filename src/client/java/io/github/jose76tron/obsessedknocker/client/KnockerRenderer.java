package io.github.jose76tron.obsessedknocker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import io.github.jose76tron.obsessedknocker.entity.KnockerEntity;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.Identifier;

public class KnockerRenderer extends HumanoidMobRenderer<KnockerEntity, KnockerRenderState, KnockerModel> {
	private static final Identifier[] TEXTURES = {
			ObsessedKnocker.id("textures/entity/knocker/knocker.png"),
			ObsessedKnocker.id("textures/entity/knocker/knockerx.png"),
			ObsessedKnocker.id("textures/entity/knocker/knockert.png"),
			ObsessedKnocker.id("textures/entity/knocker/knockers.png"),
			ObsessedKnocker.id("textures/entity/knocker/knockerm.png"),
			ObsessedKnocker.id("textures/entity/knocker/invisible.png")
	};

	public KnockerRenderer(EntityRendererProvider.Context context) {
		super(context, new KnockerModel(context.bakeLayer(KnockerModel.LAYER)), 0.5F);
	}

	@Override
	public KnockerRenderState createRenderState() {
		return new KnockerRenderState();
	}

	@Override
	public void extractRenderState(KnockerEntity entity, KnockerRenderState state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.variant = entity.getVariant();
		state.animId = entity.getAnimId();
		state.animTicks = entity.getAnimTicks();
		state.frozen = entity.isFrozen();
		state.headTiltTicks = entity.getHeadTiltTicks();
	}

	@Override
	public Identifier getTextureLocation(KnockerRenderState state) {
		return TEXTURES[Math.max(0, Math.min(TEXTURES.length - 1, state.variant))];
	}

	@Override
	protected void scale(KnockerRenderState state, PoseStack poseStack) {
		// "scale": "0.9375" from knocker_entity.json
		poseStack.scale(0.9375F, 0.9375F, 0.9375F);
	}
}
