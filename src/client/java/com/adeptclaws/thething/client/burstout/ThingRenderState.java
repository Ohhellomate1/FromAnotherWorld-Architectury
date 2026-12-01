package com.adeptclaws.thething.client.burstout;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class ThingRenderState extends EntityRenderState {
	/** The host body it's wearing, drawn by that creature's own renderer. Null for a Thing with no host. */
	public @Nullable EntityRenderState host;
	public @Nullable EntityRenderer<?, ?> hostRenderer;
	/** The stand-in Thing model, for Things that never had a host (spawn egg). */
	public @Nullable EntityRenderState fallback;
	public final List<GrowthRenderState> growths = new ArrayList<>();
	public float bodyRot;
	public boolean collapsed;
	public int overlay;
}
