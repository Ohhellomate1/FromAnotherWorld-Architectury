package com.adeptclaws.thething.client.burstout;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.burstout.BurstOut;
import com.adeptclaws.thething.burstout.Growth;
import com.adeptclaws.thething.burstout.GrowthType;
import com.adeptclaws.thething.burstout.Growths;
import com.adeptclaws.thething.burstout.HostBody;
import com.adeptclaws.thething.entity.ThingEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Draws a revealed Thing as the creature it burst out of, using that creature's own model, texture and
 * animations, with its growths sprouting from the body.
 *
 * <p>Each Thing gets a "costume": a stand-in copy of the host that only exists on this computer, posed
 * to match the Thing every frame and drawn by the normal renderer for that creature.
 */
public class ThingRenderer extends EntityRenderer<ThingEntity, ThingRenderState> {
	private final EntityRenderer<ThingEntity, ?> fallback;
	private final Map<GrowthType, GrowthModel> models = new EnumMap<>(GrowthType.class);
	private final Map<ThingEntity, Costume> costumes = new WeakHashMap<>();

	private static final class Costume {
		final HostBody body;
		final @Nullable LivingEntity entity;
		int lastTick = Integer.MIN_VALUE;

		Costume(HostBody body, @Nullable LivingEntity entity) {
			this.body = body;
			this.entity = entity;
		}
	}

	public ThingRenderer(EntityRendererProvider.Context context, EntityRenderer<ThingEntity, ?> fallback) {
		super(context);
		this.fallback = fallback;
		for (GrowthType type : GrowthType.values()) {
			GeoModelLoader.Loaded loaded = GeoModelLoader.load(context.getResourceManager(), type.model());
			if (loaded != null) {
				models.put(type, new GrowthModel(loaded));
			}
		}
	}

	@Override
	public ThingRenderState createRenderState() {
		return new ThingRenderState();
	}

	@Override
	protected AABB getBoundingBoxForCulling(ThingEntity thing, float partialTick) {
		// Tendrils reach well outside the body.
		return super.getBoundingBoxForCulling(thing, partialTick).inflate(1.5);
	}

	@Override
	protected float getShadowRadius(ThingRenderState state) {
		return Math.max(0.3F, state.boundingBoxWidth * 0.6F);
	}

	@Override
	public void extractRenderState(ThingEntity thing, ThingRenderState state, float partialTick) {
		super.extractRenderState(thing, state, partialTick);
		state.host = null;
		state.hostRenderer = null;
		state.fallback = null;
		state.growths.clear();
		state.bodyRot = Mth.rotLerp(partialTick, thing.yBodyRotO, thing.yBodyRot);
		state.collapsed = thing.isIncapacitated();
		state.overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(thing.hurtTime > 0 || thing.deathTime > 0));

		HostBody body = BurstOut.host(thing);
		LivingEntity costume = body == null ? null : costume(thing, body);
		if (costume == null) {
			state.fallback = extract(fallback, thing, partialTick);
		} else {
			pose(costume, thing);
			EntityRenderer<?, ?> renderer = entityRenderDispatcher.getRenderer(costume);
			EntityRenderState host = extract(renderer, costume, partialTick);
			host.nameTag = null;
			host.displayFireAnimation = false;
			host.lightCoords = state.lightCoords;
			state.host = host;
			state.hostRenderer = renderer;
		}

		Growths growths = BurstOut.growths(thing);
		long time = thing.level().getGameTime();
		boolean frantic = thing.isAggressive() || thing.isOnFire() || thing.isHolding() || thing.deathTime > 0;
		for (Growth growth : growths.parts()) {
			GrowthRenderState g = new GrowthRenderState();
			g.growth = growth;
			g.progress = growth.progress(time, partialTick);
			g.age = time - growth.born() + partialTick;
			g.frantic = frantic;
			g.walkPosition = thing.walkAnimation.position(partialTick);
			g.walkSpeed = thing.walkAnimation.speed(partialTick);
			state.growths.add(g);
		}
	}

	/** The stand-in host body for this Thing, made the first time it's needed. */
	private @Nullable LivingEntity costume(ThingEntity thing, HostBody body) {
		Costume costume = costumes.get(thing);
		if (costume == null || !costume.body.equals(body)) {
			costume = new Costume(body, makeCostume(thing, body));
			costumes.put(thing, costume);
		}
		LivingEntity entity = costume.entity;
		if (entity != null && costume.lastTick != thing.tickCount) {
			// Walk in step with the Thing.
			costume.lastTick = thing.tickCount;
			entity.xo = thing.xo;
			entity.yo = thing.yo;
			entity.zo = thing.zo;
			entity.setPos(thing.getX(), thing.getY(), thing.getZ());
			entity.calculateEntityAnimation(false);
		}
		return entity;
	}

	private static @Nullable LivingEntity makeCostume(ThingEntity thing, HostBody body) {
		EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(body.type());
		if (type == null || type == thing.getType()) {
			return null;
		}
		try {
			var input = TagValueInput.create(ProblemReporter.DISCARDING, thing.level().registryAccess(), body.look());
			Entity entity = EntityType.create(type, input, thing.level(), EntitySpawnReason.LOAD)
					.orElseGet(() -> type.create(thing.level(), EntitySpawnReason.LOAD));
			if (entity instanceof LivingEntity living) {
				living.snapTo(thing.getX(), thing.getY(), thing.getZ(), thing.getYRot(), thing.getXRot());
				return living;
			}
		} catch (Exception e) {
			TheThing.LOGGER.warn("Couldn't dress a Thing as {}", body.type(), e);
		}
		return null;
	}

	/** Copy the Thing's pose onto its costume. */
	private static void pose(LivingEntity costume, ThingEntity thing) {
		costume.tickCount = thing.tickCount;
		costume.yBodyRot = thing.yBodyRot;
		costume.yBodyRotO = thing.yBodyRotO;
		costume.yHeadRot = thing.yHeadRot;
		costume.yHeadRotO = thing.yHeadRotO;
		costume.setYRot(thing.getYRot());
		costume.yRotO = thing.yRotO;
		costume.setXRot(thing.getXRot());
		costume.xRotO = thing.xRotO;
		costume.hurtTime = thing.hurtTime;
		costume.deathTime = thing.deathTime;
		costume.setOnGround(thing.onGround());
		costume.setInvisible(thing.isInvisible());
	}

	@Override
	public void submit(ThingRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.fallback != null) {
			submit(fallback, state.fallback, poseStack, collector, camera);
		}
		poseStack.pushPose();
		if (state.collapsed) {
			// Collapsed: it lies on its side, twitching.
			poseStack.rotateDegrees(Axis.YP, -state.bodyRot);
			poseStack.rotateDegrees(Axis.ZP, 90);
			poseStack.translate(-state.boundingBoxWidth * 0.5F, -state.boundingBoxWidth * 0.5F, 0);
			poseStack.rotateDegrees(Axis.YP, state.bodyRot);
		}
		if (state.host != null && state.hostRenderer != null) {
			submit(state.hostRenderer, state.host, poseStack, collector, camera);
		}

		poseStack.pushPose();
		poseStack.rotateDegrees(Axis.YP, -state.bodyRot);
		for (GrowthRenderState g : state.growths) {
			GrowthModel model = models.get(g.growth.type());
			if (model == null || g.progress <= 0) {
				continue;
			}
			Growth growth = g.growth;
			poseStack.pushPose();
			poseStack.translate(growth.x(), growth.y(), growth.z());
			poseStack.rotateDegrees(Axis.YP, growth.yaw());
			poseStack.rotateDegrees(Axis.XP, growth.pitch());
			poseStack.rotateDegrees(Axis.YP, growth.roll());
			float scale = growth.size() * easeOutBack(g.progress);
			poseStack.scale(scale, scale, scale);
			// Blockbench models have y pointing up; Minecraft draws models with it pointing down.
			poseStack.scale(-1, -1, 1);
			collector.submitModel(model, g, poseStack, growth.type().texture(), state.lightCoords, state.overlay, state.outlineColor);
			poseStack.popPose();
		}
		poseStack.popPose();
		poseStack.popPose();
		super.submit(state, poseStack, collector, camera);
	}

	/** Pushes out a little too far, then settles: a burst rather than a slide. */
	private static float easeOutBack(float x) {
		float c1 = 1.70158F, c3 = c1 + 1;
		return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static EntityRenderState extract(EntityRenderer renderer, Entity entity, float partialTick) {
		return renderer.createRenderState(entity, partialTick);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void submit(EntityRenderer renderer, EntityRenderState state, PoseStack poseStack, SubmitNodeCollector collector,
			CameraRenderState camera) {
		renderer.submit(state, poseStack, collector, camera);
	}
}
