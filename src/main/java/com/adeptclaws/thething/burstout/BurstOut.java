package com.adeptclaws.thething.burstout;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.assimilation.RevealReason;
import com.adeptclaws.thething.entity.ThingEntity;
import com.adeptclaws.thething.registry.ModAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * The burst-out system. When a hidden Thing reveals itself it keeps the host's body and grows new
 * parts out of it. What it grows depends on why it revealed itself, what it was hiding in, and how
 * big that body was. After that it keeps adapting to the fight: it grows legs to chase someone who
 * runs, tendrils to reach someone who keeps their distance, armour when it's being cut up, and it
 * sheds burning parts when set alight.
 */
public final class BurstOut {
	private BurstOut() {
	}

	// ---------------------------------------------------------------- reading the state

	public static @Nullable HostBody host(ThingEntity thing) {
		return thing.getAttached(ModAttachments.HOST_BODY);
	}

	public static Growths growths(ThingEntity thing) {
		Growths g = thing.getAttached(ModAttachments.GROWTHS);
		return g == null ? Growths.NONE : g;
	}

	public static int count(ThingEntity thing, GrowthType type) {
		return growths(thing).count(type);
	}

	/** With two or more legs it scuttles up walls like a spider. */
	public static boolean canClimb(ThingEntity thing) {
		return thing.horizontalCollision && count(thing, GrowthType.LEG) >= 2 && !thing.isIncapacitated();
	}

	/** The host's size becomes the Thing's size. */
	public static @Nullable EntityDimensions dimensions(ThingEntity thing) {
		HostBody body = host(thing);
		return body == null ? null : EntityDimensions.scalable(body.width(), body.height());
	}

	/** Spare body mass a Thing of this size has to grow parts from. */
	private static float budget(float mass) {
		return Mth.clamp(3 + mass / 5F, 3, 10);
	}

	// ---------------------------------------------------------------- bursting out

	/**
	 * Called once, while the Thing replaces the host. Records what the host looked like so it can keep
	 * wearing it, and grows the first set of parts.
	 */
	public static void burst(ThingEntity thing, LivingEntity host, RevealReason reason, @Nullable LivingEntity target) {
		if (!(host.level() instanceof ServerLevel level)) {
			return;
		}
		Identifier type = BuiltInRegistries.ENTITY_TYPE.getKey(host.getType());
		EntityDimensions dims = host.getDimensions(host.getPose());
		HostBody body = new HostBody(type, captureLook(level, host), dims.width(), dims.height());
		thing.setAttached(ModAttachments.HOST_BODY, body);

		// Bigger bodies make tougher Things.
		float mass = host.getMaxHealth();
		AttributeInstance maxHealth = thing.getAttribute(Attributes.MAX_HEALTH);
		if (maxHealth != null) {
			maxHealth.setBaseValue(Mth.clamp(15 + mass * 1.5F, 20, 120));
		}

		RandomSource random = thing.getRandom();
		float budget = budget(mass);
		float toSpend = Mth.ceil(budget * 0.7F);
		Growths growths = new Growths(List.of(), budget);
		long now = level.getGameTime();
		int order = 0;
		for (GrowthType want : firstGrowths(reason, body, random)) {
			if (want.cost > toSpend) {
				continue;
			}
			toSpend -= want.cost;
			int slot = BodyPlan.pickSlot(BodyPlan.of(body), want, growths, random);
			// The parts tear out one after another rather than all at once.
			Growth growth = BodyPlan.place(body, slot, want, now + order * 5L, random);
			growths = growths.with(growth, want.cost);
			order++;
		}
		thing.setAttached(ModAttachments.GROWTHS, growths);
		applyEffects(thing, growths);
		thing.refreshDimensions();
	}

	/**
	 * What it grows first, in order of preference. It grows down the list while it has the mass.
	 */
	private static List<GrowthType> firstGrowths(RevealReason reason, HostBody body, RandomSource random) {
		GrowthType T = GrowthType.TENDRIL, M = GrowthType.MAW, L = GrowthType.LEG, C = GrowthType.CLAW, B = GrowthType.BLISTER;
		List<GrowthType> list = new ArrayList<>(switch (reason) {
			// Alone with a victim: a mouth to feed with and tendrils to hold them.
			case AMBUSH -> List.of(M, T, T, C, T, M, T);
			// Like the kennel: it splits open and throws out tendrils and spider legs.
			case DOG -> List.of(T, T, L, L, M, T, L, T);
			// Burned: it needs to get away, and thrashes as it goes.
			case FIRE -> List.of(L, L, T, T, L, B, T);
			// Badly hurt: claws to fight back, hardened skin to survive.
			case HURT -> List.of(C, B, T, C, B, M, T);
			case COMMAND -> {
				List<GrowthType> mix = new ArrayList<>(List.of(T, T, M, L, L, C, B, T, M));
				java.util.Collections.shuffle(mix, new java.util.Random(random.nextLong()));
				yield mix;
			}
		});
		// Animals run on legs; people fight with their upper body.
		if (!body.upright() && list.remove(C)) {
			list.add(1, L);
		}
		return list;
	}

	/** Keys that don't matter for how a creature looks, and some that would be large to send. */
	private static final String[] NOT_LOOKS = {"UUID", "Pos", "Motion", "Rotation", "FallDistance", "fall_distance", "Fire", "Air",
			"OnGround", "PortalCooldown", "Brain", "Gossips", "Offers", "Inventory", "stored_items", "attributes", "Attributes",
			"fabric:attachments", "leash", "Leash", "drop_chances", "Xp", "LastRestock", "RestocksToday", "LastGossipDecay",
			"home_pos", "Passengers", "active_effects", "HurtTime", "DeathTime", "HurtByTimestamp", "Health", "AbsorptionAmount",
			"sleeping_pos", "FallFlying", "last_hurt_by_mob", "last_hurt_by_player", "Tags", "data"};

	private static CompoundTag captureLook(ServerLevel level, LivingEntity host) {
		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		host.saveWithoutId(output);
		CompoundTag tag = output.buildResult();
		for (String key : NOT_LOOKS) {
			tag.remove(key);
		}
		return tag;
	}

	// ---------------------------------------------------------------- adapting during the fight

	/** What a Thing remembers about the fight. Not saved: after a reload it simply starts paying attention again. */
	private static final class Mind {
		int lastHitLanded;
		float recentDamage;
		final double[] distances = {-1, -1, -1};
		int cooldown;
	}

	private static final Map<ThingEntity, Mind> MINDS = new WeakHashMap<>();

	private static Mind mind(ThingEntity thing) {
		return MINDS.computeIfAbsent(thing, t -> new Mind());
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (source.getEntity() instanceof ThingEntity thing && damageTaken > 0 && !blocked) {
				mind(thing).lastHitLanded = thing.tickCount;
				// Mouths feed it.
				int maws = count(thing, GrowthType.MAW);
				if (maws > 0) {
					thing.heal(maws * 1.5F);
				}
			}
			if (entity instanceof ThingEntity thing && !source.is(DamageTypeTags.IS_FIRE)) {
				mind(thing).recentDamage += damageTaken;
			}
		});
	}

	/** Runs every tick on both sides. */
	public static void tick(ThingEntity thing) {
		EntityDimensions dims = dimensions(thing);
		if (dims != null && (dims.width() != thing.getBbWidth() || dims.height() != thing.getBbHeight())) {
			thing.refreshDimensions();
		}
		if (!(thing.level() instanceof ServerLevel level) || host(thing) == null || !thing.isAlive()) {
			return;
		}
		if (thing.tickCount % 600 == 0) {
			// Slowly turns spare tissue into new biomass.
			Growths g = growths(thing);
			float cap = budget(thing.getMass());
			if (g.biomass() < cap) {
				thing.setAttached(ModAttachments.GROWTHS, g.withBiomass(Math.min(cap, g.biomass() + 1)));
			}
		}
		if (thing.tickCount % 20 != 0 || thing.isIncapacitated()) {
			return;
		}
		Mind mind = mind(thing);
		if (mind.cooldown > 0) {
			mind.cooldown -= 20;
		}
		if (thing.isOnFire()) {
			shedBurningPart(level, thing);
		}
		if (mind.cooldown > 0) {
			return;
		}
		GrowthType want = decide(thing, mind);
		mind.recentDamage *= 0.8F;
		if (want != null && grow(level, thing, want)) {
			mind.cooldown = 100;
		}
	}

	private static @Nullable GrowthType decide(ThingEntity thing, Mind mind) {
		Growths g = growths(thing);
		int legs = g.count(GrowthType.LEG), tendrils = g.count(GrowthType.TENDRIL), blisters = g.count(GrowthType.BLISTER);
		int claws = g.count(GrowthType.CLAW), maws = g.count(GrowthType.MAW);

		if (thing.isOnFire()) {
			// Burning: it needs to get away.
			return legs < 4 ? GrowthType.LEG : null;
		}
		LivingEntity target = thing.getTarget();
		if (target == null || !target.isAlive()) {
			mind.distances[0] = mind.distances[1] = mind.distances[2] = -1;
			return null;
		}
		double dist = thing.distanceTo(target);
		mind.distances[0] = mind.distances[1];
		mind.distances[1] = mind.distances[2];
		mind.distances[2] = dist;
		boolean gettingAway = mind.distances[0] >= 0 && mind.distances[0] < mind.distances[1] && mind.distances[1] < dist;
		boolean cantLandHits = thing.tickCount - mind.lastHitLanded > 120;

		// Someone up high, out of reach: legs to climb.
		if (target.getY() - thing.getY() > 2 && legs < 2) {
			return GrowthType.LEG;
		}
		// They're outrunning it.
		if (gettingAway && dist > 3) {
			return legs < 4 ? GrowthType.LEG : tendrils < 6 ? GrowthType.TENDRIL : null;
		}
		// They're keeping just out of reach: grow something long enough to get them.
		if (dist > 2 && dist < 8 && cantLandHits && tendrils < 6) {
			return GrowthType.TENDRIL;
		}
		// Being cut up: harden.
		if (mind.recentDamage > thing.getMaxHealth() * 0.3F) {
			return blisters < 4 ? GrowthType.BLISTER : claws < 3 ? GrowthType.CLAW : null;
		}
		// Up close: more to bite and tear with.
		if (dist < 3 && claws + maws < 4) {
			return thing.getRandom().nextBoolean() ? GrowthType.MAW : GrowthType.CLAW;
		}
		return null;
	}

	/** Debug: top up a Thing's biomass. */
	public static void addBiomass(ThingEntity thing, float amount) {
		Growths g = growths(thing);
		thing.setAttached(ModAttachments.GROWTHS, g.withBiomass(g.biomass() + amount));
	}

	/** Grow one part now, if there's the biomass for it. */
	public static boolean grow(ServerLevel level, ThingEntity thing, GrowthType type) {
		HostBody body = host(thing);
		Growths g = growths(thing);
		if (body == null || g.biomass() < type.cost || g.parts().size() >= 16) {
			return false;
		}
		int slot = BodyPlan.pickSlot(BodyPlan.of(body), type, g, thing.getRandom());
		Growth growth = BodyPlan.place(body, slot, type, level.getGameTime(), thing.getRandom());
		g = g.with(growth, type.cost);
		thing.setAttached(ModAttachments.GROWTHS, g);
		applyEffects(thing, g);

		Vec3 at = worldPosition(thing, growth);
		level.sendParticles(Assimilation.FLESH, at.x, at.y, at.z, 25, 0.15, 0.15, 0.15, 0.08);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.2F, 0.5F + thing.getRandom().nextFloat() * 0.2F);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.HONEY_BLOCK_BREAK, SoundSource.HOSTILE, 1.0F, 0.6F);
		return true;
	}

	/** Fire makes it tear off parts that are burning, the way it drops pieces of itself in the film. */
	private static void shedBurningPart(ServerLevel level, ThingEntity thing) {
		Growths g = growths(thing);
		if (g.parts().isEmpty() || thing.getRandom().nextFloat() > 0.4F) {
			return;
		}
		// Keeps its legs as long as it can, so it can still run.
		List<Growth> candidates = new ArrayList<>();
		for (Growth part : g.parts()) {
			if (part.type() != GrowthType.LEG) {
				candidates.add(part);
			}
		}
		if (candidates.isEmpty()) {
			candidates = g.parts();
		}
		Growth lost = candidates.get(thing.getRandom().nextInt(candidates.size()));
		g = g.without(lost);
		thing.setAttached(ModAttachments.GROWTHS, g);
		applyEffects(thing, g);

		Vec3 at = worldPosition(thing, lost);
		level.sendParticles(ParticleTypes.FLAME, at.x, at.y, at.z, 20, 0.2, 0.2, 0.2, 0.05);
		level.sendParticles(Assimilation.FLESH, at.x, at.y, at.z, 15, 0.2, 0.2, 0.2, 0.05);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_BURN, SoundSource.HOSTILE, 1.0F, 0.8F);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.RAVAGER_HURT, SoundSource.HOSTILE, 1.0F, 1.4F);
	}

	/** Where a growth's root is in the world right now. */
	public static Vec3 worldPosition(ThingEntity thing, Growth growth) {
		float yaw = (float) Math.toRadians(thing.yBodyRot);
		double cos = Math.cos(yaw), sin = Math.sin(yaw);
		// Body space has +z as forwards and +x as the body's left.
		double wx = growth.x() * cos - growth.z() * sin;
		double wz = growth.x() * sin + growth.z() * cos;
		return thing.position().add(wx, growth.y(), wz);
	}

	// ---------------------------------------------------------------- what the parts do

	private static final Identifier SPEED = TheThing.id("growth_legs");
	private static final Identifier STEP = TheThing.id("growth_legs_step");
	private static final Identifier DAMAGE = TheThing.id("growth_jaws_claws");
	private static final Identifier KNOCKBACK = TheThing.id("growth_claws");
	private static final Identifier ARMOR = TheThing.id("growth_blisters");

	public static void applyEffects(ThingEntity thing, Growths g) {
		int legs = Math.min(4, g.count(GrowthType.LEG));
		int maws = g.count(GrowthType.MAW), claws = g.count(GrowthType.CLAW), blisters = Math.min(5, g.count(GrowthType.BLISTER));
		set(thing, Attributes.MOVEMENT_SPEED, SPEED, legs * 0.12, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		set(thing, Attributes.STEP_HEIGHT, STEP, legs >= 2 ? 0.5 : 0, AttributeModifier.Operation.ADD_VALUE);
		set(thing, Attributes.ATTACK_DAMAGE, DAMAGE, maws * 2.0 + claws * 1.5, AttributeModifier.Operation.ADD_VALUE);
		set(thing, Attributes.ATTACK_KNOCKBACK, KNOCKBACK, claws * 0.6, AttributeModifier.Operation.ADD_VALUE);
		set(thing, Attributes.ARMOR, ARMOR, blisters * 3.0, AttributeModifier.Operation.ADD_VALUE);
	}

	private static void set(ThingEntity thing, Holder<Attribute> attribute, Identifier id, double amount, AttributeModifier.Operation op) {
		AttributeInstance instance = thing.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		instance.removeModifier(id);
		if (amount != 0) {
			instance.addPermanentModifier(new AttributeModifier(id, amount, op));
		}
	}
}
