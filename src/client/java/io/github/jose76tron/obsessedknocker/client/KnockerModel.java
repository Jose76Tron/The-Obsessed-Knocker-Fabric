package io.github.jose76tron.obsessedknocker.client;

import io.github.jose76tron.obsessedknocker.ObsessedKnocker;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;

/**
 * Java port of geometry.knocker + the animations of the resource pack.
 * The Bedrock geometry is the classic 64x64 player skin layout with the outer skin layers
 * (hat, jacket, sleeves and pants). Everything is rendered from the original 128x128 textures.
 */
public class KnockerModel extends HumanoidModel<KnockerRenderState> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(ObsessedKnocker.id("knocker"), "main");

	// Time tables of animation.knocker.knock (seconds -> degrees)
	private static final float[] KNOCK_TIMES = {0.0F, 0.55F, 0.75F, 0.95F, 1.15F, 1.35F, 1.55F, 1.75F, 1.85F, 2.0F};
	private static final float[] KNOCK_RIGHT_ARM = {0.0F, -130.0F, -155.0F, -130.0F, -155.0F, -125.0F, -155.0F, -120.0F, -100.0F, 0.0F};

	// animation.knocker.chest (4 seconds)
	private static final float[] CHEST_WAIST_TIMES = {0.0F, 0.75F, 2.0F, 4.0F};
	private static final float[] CHEST_WAIST_X = {0.0F, 38.0F, 38.0F, 0.0F};

	private static final float[] CHEST_RIGHT_TIMES = {0.0F, 0.5F, 1.0F, 1.5F, 2.0F, 2.5F, 4.0F};
	private static final float[] CHEST_RIGHT_X = {0.0F, -77.0F, -77.0F, -77.0F, -77.0F, -77.0F, 0.0F};
	private static final float[] CHEST_RIGHT_Y = {0.0F, 30.0F, -22.0F, 26.0F, -36.0F, 16.0F, 0.0F};

	private static final float[] CHEST_LEFT_TIMES = {0.0F, 0.5F, 1.0F, 1.5F, 2.0F, 2.5F, 3.0F, 3.5F, 4.0F};
	private static final float[] CHEST_LEFT_X = {0.0F, -55.0F, -55.0F, -55.0F, -55.0F, -55.0F, -55.0F, -55.0F, 0.0F};
	private static final float[] CHEST_LEFT_Y = {0.0F, 0.0F, 20.0F, -24.0F, 30.0F, -16.0F, 20.0F, 0.0F, 0.0F};

	public KnockerModel(ModelPart root) {
		super(root);
	}

	public static LayerDefinition createBodyLayer() {
		MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
		PartDefinition root = mesh.getRoot();
		CubeDeformation overlay = new CubeDeformation(0.25F);

		// Standard overlay layer cubes with the same UVs as the Bedrock geometry
		root.getChild("body").addOrReplaceChild("jacket",
				CubeListBuilder.create().texOffs(16, 32).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, overlay),
				PartPose.ZERO);
		root.getChild("right_arm").addOrReplaceChild("right_sleeve",
				CubeListBuilder.create().texOffs(40, 32).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, overlay),
				PartPose.ZERO);
		root.getChild("left_arm").addOrReplaceChild("left_sleeve",
				CubeListBuilder.create().texOffs(48, 48).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, overlay),
				PartPose.ZERO);
		root.getChild("right_leg").addOrReplaceChild("right_pants",
				CubeListBuilder.create().texOffs(0, 32).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, overlay),
				PartPose.ZERO);
		root.getChild("left_leg").addOrReplaceChild("left_pants",
				CubeListBuilder.create().texOffs(0, 48).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, overlay),
				PartPose.ZERO);

		return LayerDefinition.create(mesh, 64, 64);
	}

	@Override
	public void setupAnim(KnockerRenderState state) {
		super.setupAnim(state);

		float time = state.ageInTicks / 20.0F;

		// animation.knocker.look: the head only turns a fraction towards its target
		this.head.xRot = state.xRot * Mth.DEG_TO_RAD / 2.22F;
		this.head.yRot = state.yRot * Mth.DEG_TO_RAD / 2.22F;
		this.hat.xRot = this.head.xRot;
		this.hat.yRot = this.head.yRot;
		this.hat.zRot = this.head.zRot;

		// Gesture reaction: tilts the head to one side when the player jumps nearby.
		float tilt = Math.max(0.0F, Math.min(1.0F, state.headTiltTicks / 20.0F));
		if (tilt > 0.0F) {
			this.head.zRot += tilt * 0.36F;
			this.head.yRot += tilt * 0.10F;
			this.hat.zRot = this.head.zRot;
			this.hat.yRot = this.head.yRot;
		}

		// animation.knocker.stutter (triggered by query.is_sheared == tag "frozen")
		if (state.frozen) {
			float hx = 16.0F * (-0.17F + 0.17F * Mth.cos(time * 2810.0F));
			float hy = 16.0F * (-0.20F + 0.20F * Mth.cos(time * 2860.0F));
			float hz = 16.0F * (-0.15F + 0.15F * Mth.cos(time * 2830.0F));
			this.head.x += hx;
			this.head.y += hy;
			this.head.z += hz;
			this.hat.x += hx;
			this.hat.y += hy;
			this.hat.z += hz;

			this.root.x += 16.0F * (-0.10F + 0.10F * Mth.cos(time * 1810.0F));
			this.root.y += 16.0F * (-0.20F + 0.20F * Mth.cos(time * 1860.0F));
			this.root.z += 16.0F * (-0.17F + 0.17F * Mth.cos(time * 1830.0F));
		}

		if (state.animId == 1) {
			// animation.knocker.knock
			float t = Math.max(0.0F, Math.min(2.0F, state.animTicks / 20.0F));
			float deg = keyframe(KNOCK_TIMES, KNOCK_RIGHT_ARM, t);
			this.rightArm.xRot = deg * Mth.DEG_TO_RAD;
			this.rightArm.yRot = 0.0F;
			this.rightArm.zRot = 0.0F;
		} else if (state.animId == 2) {
			// animation.knocker.chest
			float t = Math.max(0.0F, Math.min(4.0F, state.animTicks / 20.0F));
			this.body.xRot += keyframe(CHEST_WAIST_TIMES, CHEST_WAIST_X, t) * Mth.DEG_TO_RAD;
			this.rightArm.xRot = keyframe(CHEST_RIGHT_TIMES, CHEST_RIGHT_X, t) * Mth.DEG_TO_RAD;
			this.rightArm.yRot = keyframe(CHEST_RIGHT_TIMES, CHEST_RIGHT_Y, t) * Mth.DEG_TO_RAD;
			this.rightArm.zRot = 0.0F;
			this.leftArm.xRot = keyframe(CHEST_LEFT_TIMES, CHEST_LEFT_X, t) * Mth.DEG_TO_RAD;
			this.leftArm.yRot = keyframe(CHEST_LEFT_TIMES, CHEST_LEFT_Y, t) * Mth.DEG_TO_RAD;
			this.leftArm.zRot = 0.0F;
		}
	}

	private static float keyframe(float[] times, float[] values, float t) {
		if (t <= times[0]) {
			return values[0];
		}
		for (int i = 1; i < times.length; i++) {
			if (t <= times[i]) {
				float span = times[i] - times[i - 1];
				float alpha = span <= 0.0F ? 0.0F : (t - times[i - 1]) / span;
				return Mth.lerp(alpha, values[i - 1], values[i]);
			}
		}
		return values[values.length - 1];
	}
}
