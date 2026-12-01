package com.adeptclaws.thething.assimilation;

import com.adeptclaws.thething.burstout.BurstOut;
import com.adeptclaws.thething.entity.PlayerCopyEntity;
import com.adeptclaws.thething.entity.ThingEntity;
import com.adeptclaws.thething.registry.ModEntities;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * The single moment a hidden Thing stops pretending.
 *
 * <p>The Thing that takes over keeps the host's body: {@link BurstOut} records how the host looked
 * and grows parts out of it, chosen from the {@link RevealReason}, the host's shape and its size.
 */
public final class ThingReveal {
	private ThingReveal() {
	}

	public static @Nullable ThingEntity reveal(LivingEntity host, RevealReason reason, @Nullable LivingEntity target) {
		if (!(host.level() instanceof ServerLevel level) || !host.isAlive() || host instanceof ThingEntity) {
			return null;
		}
		ThingEntity thing = ModEntities.THING.create(level, EntitySpawnReason.CONVERSION);
		if (thing == null) {
			return null;
		}
		thing.snapTo(host.getX(), host.getY(), host.getZ(), host.getYRot(), host.getXRot());
		thing.setHost(BuiltInRegistries.ENTITY_TYPE.getKey(host.getType()), host.getMaxHealth());
		if (host instanceof PlayerCopyEntity copy) {
			copy.dropStoredItems(level);
		}
		BurstOut.burst(thing, host, reason, target);
		// Damage done to the disguise carries over to the creature underneath.
		float healthShare = Math.max(0.35F, host.getHealth() / host.getMaxHealth());
		thing.setHealth(thing.getMaxHealth() * healthShare);
		if (host.isOnFire()) {
			thing.setRemainingFireTicks(host.getRemainingFireTicks());
		}

		level.sendParticles(Assimilation.FLESH, host.getX(), host.getY(0.5), host.getZ(), 60, 0.5, 0.8, 0.5, 0.1);
		level.playSound(null, host.getX(), host.getY(), host.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5F, 0.6F);
		level.playSound(null, host.getX(), host.getY(), host.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.5F, 0.4F);

		host.discard();
		level.addFreshEntity(thing);
		thing.onRevealed(reason, target);
		return thing;
	}
}
