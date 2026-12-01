package com.adeptclaws.thething.assimilation;

import com.adeptclaws.thething.config.ThingConfig;
import com.adeptclaws.thething.entity.PlayerCopyEntity;
import com.adeptclaws.thething.entity.ThingEntity;
import com.adeptclaws.thething.registry.ModAttachments;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Runs the hidden side of assimilation: cells spreading, copies stalking, dogs noticing, and reveals.
 */
public final class AssimilationEvents {
	private static final int CHECK_INTERVAL = 20; // once a second

	/** Who each copy is currently following, and for how much longer. Not saved: a reload just ends the stalk. */
	private static final Map<Mob, Stalk> STALKS = new WeakHashMap<>();

	private record Stalk(LivingEntity victim, int ticksLeft) {
	}

	private AssimilationEvents() {
	}

	/** Who this copy is following right now, if anyone. Used by the debug scanner. */
	public static @Nullable LivingEntity stalkTarget(Mob mob) {
		Stalk stalk = STALKS.get(mob);
		return stalk == null ? null : stalk.victim();
	}

	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(AssimilationEvents::tickLevel);
		// A copy never just dies from a wound: the Thing inside bursts out instead. Only fire kills it outright.
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, damage) -> {
			if (Assimilation.isImitation(entity) && entity instanceof Mob && !source.is(DamageTypeTags.IS_FIRE)
					&& !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
				entity.setHealth(1.0F);
				ThingReveal.reveal(entity, RevealReason.HURT, source.getEntity() instanceof LivingEntity l ? l : null);
				return false;
			}
			return true;
		});
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
			if (!(entity.level() instanceof ServerLevel) || !entity.isAlive()) {
				return;
			}
			Entity attacker = source.getEntity();
			// A Thing's hit can leave cells behind.
			if (attacker instanceof ThingEntity && damageTaken > 0 && !blocked
					&& Assimilation.canBeAssimilated(entity) && Assimilation.rollHitInfection(entity.getRandom())) {
				Assimilation.infect(entity);
			}
			if (Assimilation.isImitation(entity) && entity instanceof Mob) {
				if (source.is(DamageTypeTags.IS_FIRE)) {
					ThingReveal.reveal(entity, RevealReason.FIRE, attacker instanceof LivingEntity l ? l : null);
				} else if (attacker instanceof Wolf wolf) {
					ThingReveal.reveal(entity, RevealReason.DOG, wolf);
				} else if (entity.getHealth() < entity.getMaxHealth() * ThingConfig.get().revealBelowHealthFraction) {
					ThingReveal.reveal(entity, RevealReason.HURT, attacker instanceof LivingEntity l ? l : null);
				}
			}
		});
	}

	private static void tickLevel(ServerLevel level) {
		if (level.getGameTime() % CHECK_INTERVAL != 0) {
			return;
		}
		List<LivingEntity> carriers = new ArrayList<>();
		for (Entity entity : level.getAllEntities()) {
			if (entity instanceof LivingEntity living && living.isAlive() && living.hasAttached(ModAttachments.INFECTION)) {
				carriers.add(living);
			}
		}
		for (LivingEntity host : carriers) {
			if (!host.isAlive() || host.isRemoved()) {
				continue;
			}
			Infection infection = Assimilation.infection(host);
			if (infection == null) {
				continue;
			}
			switch (infection.stage()) {
				case INCUBATING -> tickIncubating(level, host, infection);
				case REPLACING -> tickReplacing(host, infection);
				case IMITATION -> {
					if (host instanceof Mob mob) {
						tickImitation(level, mob);
					}
				}
			}
		}
	}

	private static void tickIncubating(ServerLevel level, LivingEntity host, Infection infection) {
		int left = infection.ticksLeft() - CHECK_INTERVAL;
		if (left > 0) {
			host.setAttached(ModAttachments.INFECTION, infection.withTicksLeft(left));
			return;
		}
		if (host instanceof ServerPlayer player) {
			// The film never shows a replacement happening in front of anyone. Wait until the player is alone.
			if (player.isCreative() || player.isSpectator() || !isPlayerAlone(level, player)) {
				host.setAttached(ModAttachments.INFECTION, infection.withTicksLeft(0));
				return;
			}
			player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0, false, false));
			player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0, false, false));
			player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 100, 3, false, false));
			host.setAttached(ModAttachments.INFECTION, new Infection(Infection.Stage.REPLACING, 60));
			return;
		}
		Assimilation.becomeImitation(host);
	}

	private static void tickReplacing(LivingEntity host, Infection infection) {
		int left = infection.ticksLeft() - CHECK_INTERVAL;
		if (left > 0) {
			host.setAttached(ModAttachments.INFECTION, infection.withTicksLeft(left));
		} else if (host instanceof ServerPlayer player) {
			Assimilation.replacePlayer(player);
		} else {
			Assimilation.becomeImitation(host);
		}
	}

	private static boolean isPlayerAlone(ServerLevel level, ServerPlayer player) {
		int r = ThingConfig.get().playerAloneRadius;
		for (ServerPlayer other : level.players()) {
			if (other != player && !other.isSpectator() && !Assimilation.isThing(other) && other.distanceToSqr(player) <= (double) r * r) {
				return false;
			}
		}
		return true;
	}

	private static void tickImitation(ServerLevel level, Mob mob) {
		ThingConfig config = ThingConfig.get();
		if (mob.isOnFire()) {
			ThingReveal.reveal(mob, RevealReason.FIRE, null);
			return;
		}
		if (config.dogsSenseThings) {
			senseByDogs(level, mob, config.dogSenseRadius);
		}
		// Even in disguise it can't help keeping its distance from fire. A careful player may notice.
		Vec3 fire = FireFear.nearestThreat(level, mob, 4);
		if (fire != null && mob instanceof PathfinderMob pathfinder) {
			STALKS.remove(mob);
			Vec3 away = DefaultRandomPos.getPosAway(pathfinder, 8, 4, fire);
			if (away != null) {
				mob.getNavigation().moveTo(away.x, away.y, away.z, 1.0);
			}
			return;
		}
		tickStalking(level, mob, config);
	}

	/** The kennel scene: dogs know. */
	private static void senseByDogs(ServerLevel level, Mob mob, int radius) {
		for (Wolf wolf : level.getEntitiesOfClass(Wolf.class, mob.getBoundingBox().inflate(radius),
				w -> w != mob && w.isAlive() && !Assimilation.isThing(w) && !w.isBaby())) {
			if (wolf.getTarget() == null) {
				wolf.setTarget(mob);
			}
		}
	}

	private static void tickStalking(ServerLevel level, Mob mob, ThingConfig config) {
		Stalk stalk = STALKS.get(mob);
		if (stalk == null) {
			double chance = mob instanceof PlayerCopyEntity ? config.playerCopyStalkChancePerSecond : config.stalkChancePerSecond;
			if (mob.getRandom().nextDouble() >= chance) {
				return;
			}
			LivingEntity victim = findLoneVictim(level, mob, config.stalkSearchRadius);
			if (victim == null) {
				return;
			}
			stalk = new Stalk(victim, config.stalkMaxSeconds * 20);
		}

		LivingEntity victim = stalk.victim();
		if (FireFear.isArmed(victim)) {
			// Nobody jumps someone holding a blowtorch.
			STALKS.remove(mob);
			return;
		}
		int left = stalk.ticksLeft() - CHECK_INTERVAL;
		double maxRange = config.stalkSearchRadius + 8;
		if (left <= 0 || !victim.isAlive() || victim.level() != level || !Assimilation.canBeAssimilated(victim)
				|| mob.distanceToSqr(victim) > maxRange * maxRange) {
			STALKS.remove(mob);
			return;
		}
		STALKS.put(mob, new Stalk(victim, left));

		boolean watched = Assimilation.hasWitnesses(level, victim, victim, mob);
		double distance = mob.distanceTo(victim);
		if (!watched && distance < 2.5) {
			STALKS.remove(mob);
			ThingReveal.reveal(mob, RevealReason.AMBUSH, victim);
			return;
		}
		if (watched) {
			// Someone else is around: keep a casual distance and look normal.
			if (distance < 6) {
				mob.getNavigation().stop();
			}
			return;
		}
		mob.getNavigation().moveTo(victim, 1.0);
	}

	/** Pick someone on their own. People are preferred over animals. */
	private static @Nullable LivingEntity findLoneVictim(ServerLevel level, Mob stalker, int radius) {
		List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, stalker.getBoundingBox().inflate(radius),
				e -> e != stalker && Assimilation.canBeAssimilated(e) && !FireFear.isArmed(e) && stalker.hasLineOfSight(e)
						&& !Assimilation.hasWitnesses(level, e, e, stalker));
		return candidates.stream()
				.min(Comparator.<LivingEntity>comparingInt(e -> e instanceof Player ? 0 : Assimilation.isWitness(e) ? 1 : 2)
						.thenComparingDouble(stalker::distanceToSqr))
				.orElse(null);
	}
}
