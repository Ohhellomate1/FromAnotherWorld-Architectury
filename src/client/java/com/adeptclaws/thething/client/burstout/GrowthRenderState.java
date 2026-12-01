package com.adeptclaws.thething.client.burstout;

import com.adeptclaws.thething.burstout.Growth;

/** Everything needed to draw and animate one growth for one frame. */
public class GrowthRenderState {
	public Growth growth;
	/** 0 just sprouting, 1 fully grown. */
	public float progress;
	/** Ticks since it started growing. */
	public float age;
	/** Thrashing: attacking, burning, or holding a victim. */
	public boolean frantic;
	public float walkPosition;
	public float walkSpeed;
}
