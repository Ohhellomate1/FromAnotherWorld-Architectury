package com.adeptclaws.thething.assimilation;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.config.ThingConfig;
import com.adeptclaws.thething.entity.PlayerCopyEntity;
import com.adeptclaws.thething.entity.ThingEntity;
import com.adeptclaws.thething.registry.ModAttachments;
import com.adeptclaws.thething.registry.ModEntities;
import com.adeptclaws.thething.registry.ModTags;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.npc.Npc;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

/**
 * The rules of assimilation in one place. Everything else (ticking, events, the Thing itself,
 * commands) calls into here, so the rules sheet and the code stay in step.
 */
public final class Assimilation {
	public static final ResourceKey<DamageType> ASSIMILATED = ResourceKey.create(Registries.DAMAGE_TYPE, TheThing.id("assimilated"));
	public static final ResourceKey<DamageType> ELECTROCUTED = ResourceKey.create(Registries.DAMAGE_TYPE, TheThing.id("electrocuted"));
	public static final ResourceKey<DamageType> FLAMETHROWER = ResourceKey.create(Registries.DAMAGE_TYPE, TheThing.id("flamethrower"));

	public static DamageSource damageSource(ServerLevel level, ResourceKey<DamageType> type, @Nullable Entity attacker) {
		return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), attacker);
	}

	/** Dark red flesh spray used whenever a Thing does something visible. */
	public static final DustParticleOptions FLESH = new DustParticleOptions(0x6B0F0F, 1.6F);

	private Assimilation() {
	}

	// ---------------------------------------------------------------- queries

	public static @Nullable Infection infection(Entity entity) {
		return entity.getAttached(ModAttachments.INFECTION);
	}

	/** True for anything on the Thing's side: a revealed Thing, a hidden copy, or a host with cells inside. */
	public static boolean isThing(Entity entity) {
		return entity instanceof ThingEntity || entity.hasAttached(ModAttachments.INFECTION);
	}

	public static boolean isImitation(Entity entity) {
		Infection infection = infection(entity);
		return infection != null && infection.stage() == Infection.Stage.IMITATION;
	}

	/** Can this creature be infected or taken over right now? */
	public static boolean canBeAssimilated(Entity entity) {
		if (!(entity instanceof LivingEntity living) || !living.isAlive() || isThing(entity)) {
			return false;
		}
		if (entity instanceof Player player) {
			return !player.isCreative() && !player.isSpectator();
		}
		return entity.is(ModTags.ASSIMILABLE);
	}

	/** Someone whose eyes matter: a player or a villager-like person who isn't already a Thing. */
	public static boolean isWitness(Entity entity) {
		if (!entity.isAlive() || isThing(entity)) {
			return false;
		}
		if (entity instanceof Player player) {
			return !player.isSpectator();
		}
		return entity instanceof Npc;
	}

	/**
	 * Is anyone watching this spot, apart from the Thing and its victim? Things only strike when the answer is no.
	 */
	public static boolean hasWitnesses(ServerLevel level, Entity around, @Nullable Entity victim, @Nullable Entity thing) {
		int r = ThingConfig.get().witnessRadius;
		AABB box = around.getBoundingBox().inflate(r);
		return !level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e != victim && e != thing && e != around && isWitness(e) && e.distanceToSqr(around) <= (double) r * r).isEmpty();
	}

	// ---------------------------------------------------------------- changes

	/** Plant cells. The host carries on as normal until they finish spreading. */
	public static boolean infect(LivingEntity host) {
		if (!canBeAssimilated(host)) {
			return false;
		}
		ThingConfig config = ThingConfig.get();
		boolean player = host instanceof Player;
		int min = player ? config.playerIncubationMinSeconds : config.mobIncubationMinSeconds;
		int max = player ? config.playerIncubationMaxSeconds : config.mobIncubationMaxSeconds;
		int seconds = min + host.getRandom().nextInt(Math.max(1, max - min + 1));
		host.setAttached(ModAttachments.INFECTION, new Infection(Infection.Stage.INCUBATING, seconds * 20));
		return true;
	}

	public static void cure(LivingEntity host) {
		host.removeAttached(ModAttachments.INFECTION);
	}

	/**
	 * The host is now a copy. Mobs keep their own body and simply become the Thing's puppet;
	 * players are replaced by a copy that wears their skin.
	 */
	public static void becomeImitation(LivingEntity host) {
		if (host instanceof ServerPlayer player) {
			replacePlayer(player);
			return;
		}
		host.setAttached(ModAttachments.INFECTION, Infection.imitation());
		if (host instanceof Mob mob) {
			mob.setTarget(null);
			mob.setPersistenceRequired();
		}
	}

	/**
	 * A Thing finished absorbing its victim: the Thing vanishes into the body, which gets up as a copy.
	 */
	public static void completeTakeover(ThingEntity thing, LivingEntity victim) {
		if (!(thing.level() instanceof ServerLevel level)) {
			return;
		}
		level.sendParticles(FLESH, victim.getX(), victim.getY(0.5), victim.getZ(), 40, 0.4, 0.6, 0.4, 0.05);
		level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.2F, 0.5F);
		victim.setHealth(victim.getMaxHealth());
		victim.clearFire();
		cure(victim); // clear any half-finished infection before setting the final state
		becomeImitation(victim);
		thing.discard();
	}

	/**
	 * Swap a fully assimilated player for an AI copy with their skin, name and belongings, then kill the player.
	 */
	public static void replacePlayer(ServerPlayer player) {
		cure(player);
		if (player.isCreative() || player.isSpectator() || !player.isAlive()) {
			return;
		}
		ServerLevel level = player.level();
		PlayerCopyEntity copy = ModEntities.PLAYER_COPY.create(level, EntitySpawnReason.CONVERSION);
		if (copy == null) {
			return;
		}
		copy.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
		copy.setYHeadRot(player.getYHeadRot());
		copy.setProfile(ResolvableProfile.createResolved(player.getGameProfile()));

		// What they were wearing and holding shows on the copy.
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR || slot.getType() == EquipmentSlot.Type.HAND) {
				copy.setItemSlot(slot, player.getItemBySlot(slot).copy());
			}
		}
		// Everything they carried goes with it, and drops when the copy dies.
		Inventory inventory = player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) {
			ItemStack stack = inventory.removeItemNoUpdate(i);
			if (!stack.isEmpty()) {
				copy.storeItem(stack);
			}
		}
		copy.setAttached(ModAttachments.INFECTION, Infection.imitation());
		level.addFreshEntity(copy);

		player.hurtServer(level, damageSource(level, ASSIMILATED, null), Float.MAX_VALUE);
	}

	/** Random roll for whether a hit leaves cells behind. */
	public static boolean rollHitInfection(RandomSource random) {
		return random.nextDouble() < ThingConfig.get().infectChanceOnHit;
	}
}
