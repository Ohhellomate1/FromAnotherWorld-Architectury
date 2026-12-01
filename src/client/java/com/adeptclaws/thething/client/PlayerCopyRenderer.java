package com.adeptclaws.thething.client;

import com.adeptclaws.thething.entity.PlayerCopyEntity;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Draws a player copy exactly like a player: same model, same skin (fetched like a player head's),
 * same armour and held items. Nothing gives it away visually, which is the point.
 */
public class PlayerCopyRenderer extends HumanoidMobRenderer<PlayerCopyEntity, AvatarRenderState, PlayerModel> {
	private final PlayerSkinRenderCache skinCache;

	public PlayerCopyRenderer(EntityRendererProvider.Context context) {
		super(context, new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false), 0.5F);
		this.skinCache = context.getPlayerSkinRenderCache();
		this.addLayer(new HumanoidArmorLayer<>(this,
				ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), part -> new PlayerModel(part, false)),
				context.getEquipmentRenderer()));
	}

	@Override
	public AvatarRenderState createRenderState() {
		return new AvatarRenderState();
	}

	@Override
	public void extractRenderState(PlayerCopyEntity entity, AvatarRenderState state, float partialTicks) {
		super.extractRenderState(entity, state, partialTicks);
		state.skin = skinCache.getOrDefault(entity.getProfile()).playerSkin();
		state.id = entity.getId();
	}

	@Override
	public Identifier getTextureLocation(AvatarRenderState state) {
		return state.skin.body().texturePath();
	}

	@Override
	protected void scale(AvatarRenderState state, PoseStack poseStack) {
		poseStack.scale(0.9375F, 0.9375F, 0.9375F);
	}
}
