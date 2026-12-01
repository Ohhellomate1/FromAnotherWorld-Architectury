package com.adeptclaws.thething.burstout;

import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.entity.ThingEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;

/**
 * Tendrils whip out at anyone a few blocks away and drag them in. It runs alongside walking and
 * biting, so a Thing with tendrils is dangerous at a distance too.
 */
public class TendrilLashGoal extends Goal {
	private final ThingEntity thing;
	private int cooldown;

	public TendrilLashGoal(ThingEntity thing) {
		this.thing = thing;
		this.setFlags(EnumSet.noneOf(Flag.class));
	}

	private float reach(int tendrils) {
		return Math.min(6.5F, 2.5F + tendrils * 0.6F) + thing.getBbWidth() * 0.5F;
	}

	@Override
	public boolean canUse() {
		if (cooldown > 0) {
			cooldown--;
			return false;
		}
		int tendrils = BurstOut.count(thing, GrowthType.TENDRIL);
		LivingEntity target = thing.getTarget();
		if (tendrils == 0 || target == null || !target.isAlive() || thing.isIncapacitated() || thing.isHolding()) {
			return false;
		}
		double dist = thing.distanceTo(target);
		return dist > 2.0 && dist <= reach(tendrils) && thing.getSensing().hasLineOfSight(target);
	}

	@Override
	public void start() {
		LivingEntity target = thing.getTarget();
		if (target == null || !(thing.level() instanceof ServerLevel level)) {
			return;
		}
		int tendrils = BurstOut.count(thing, GrowthType.TENDRIL);
		cooldown = Math.max(20, 60 - tendrils * 8);
		thing.getLookControl().setLookAt(target);
		target.hurtServer(level, thing.damageSources().mobAttack(thing), 1.5F + tendrils * 0.5F);
		// Drag them in towards the mouth.
		Vec3 pull = thing.position().subtract(target.position()).normalize().scale(0.6 + tendrils * 0.05).add(0, 0.2, 0);
		target.push(pull.x, pull.y, pull.z);
		target.needsSync = true;
		level.sendParticles(Assimilation.FLESH, target.getX(), target.getY(0.5), target.getZ(), 8, 0.2, 0.3, 0.2, 0.02);
		level.playSound(null, thing.getX(), thing.getY(), thing.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.HOSTILE, 0.8F, 0.5F);
		level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.0F, 0.6F);
	}

	@Override
	public boolean canContinueToUse() {
		return false;
	}
}
