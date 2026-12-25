package io.github.jose76tron.obsessedknocker.client;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

public class KnockerRenderState extends HumanoidRenderState {
	/** 0 = default, 1 = angry, 2 = theft, 3 = pyro, 4 = psy, 5 = invisible. */
	public int variant;
	/** 0 = none, 1 = knock, 2 = chest. */
	public int animId;
	public int animTicks;
	public boolean frozen;
	/** Synced head-tilt amount (0..20) shown when reacting to the player jumping. */
	public int headTiltTicks;
}
