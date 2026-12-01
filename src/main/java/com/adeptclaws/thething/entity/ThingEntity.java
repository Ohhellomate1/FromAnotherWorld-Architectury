package com.adeptclaws.thething.entity;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.assimilation.RevealReason;
import com.adeptclaws.thething.config.ThingConfig;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.EnumSet;

/**
 * A revealed Thing. It hunts anything that can be assimilated, and when it gets a victim alone it
 * grabs and absorbs it (the takeover). If nobody stops it, it vanishes into the victim, which gets
 * up as a copy.
 *
 * <p>The body is still a placeholder; step 3 (burst-out) replaces how it looks and what it grows.
 */
public class ThingEntity extends Monster {
	private static final Identifier PINNED = TheThing.id("pinned");

	/** What it burst out of, for the burst-out system. Null if it was spawned directly. */
	private @Nullable Identifier hostType;
	/** How much body it has to work with. For now this is the host's max health. */
	private float mass;

	private @Nullable LivingEntity grabbed;
	private int grabTicks;
	private float damageDuringGrab;
	private int takeoverCooldown;

	public ThingEntity(EntityType<? extends ThingEntity> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Monster.createMonsterAttributes()
				.add(Attributes.MAX_HEALTH, 40.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.ATTACK_DAMAGE, 6.0)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new HoldVictimGoal());
		this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.2, false));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 1.0));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true,
				(target, level) -> Assimilation.canBeAssimilated(target)));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, true,
				(target, level) -> Assimilation.canBeAssimilated(target)));
	}

	// ---------------------------------------------------------------- host info (for burst-out)

	public void setHost(@Nullable Identifier hostType, float mass) {
		this.hostType = hostType;
		this.mass = mass;
	}

	public @Nullable Identifier getHostType() {
		return hostType;
	}

	public float getMass() {
		return mass;
	}

	/** Called right after it bursts out of a disguise. */
	public void onRevealed(RevealReason reason, @Nullable LivingEntity target) {
		if (target != null && target.isAlive()) {
			this.setTarget(target);
			if (reason == RevealReason.AMBUSH && this.level() instanceof ServerLevel level
					&& !Assimilation.hasWitnesses(level, target, target, this)) {
				startTakeover(target);
			}
		}
	}

	// ---------------------------------------------------------------- the takeover

	public boolean isHolding() {
		return grabbed != null;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		if (!isHolding() && takeoverCooldown <= 0 && target instanceof LivingEntity victim
				&& Assimilation.canBeAssimilated(victim) && !Assimilation.hasWitnesses(level, victim, victim, this)) {
			startTakeover(victim);
			return true;
		}
		return super.doHurtTarget(level, target);
	}

	private void startTakeover(LivingEntity victim) {
		this.grabbed = victim;
		this.grabTicks = ThingConfig.get().takeoverSeconds * 20;
		this.damageDuringGrab = 0;
		this.setTarget(victim);
		pin(victim, true);
		pin(this, true);
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.0F, 0.8F);
	}

	private void releaseVictim() {
		if (grabbed != null) {
			pin(grabbed, false);
		}
		pin(this, false);
		grabbed = null;
		grabTicks = 0;
		takeoverCooldown = ThingConfig.get().takeoverCooldownSeconds * 20;
	}

	/** Stop something moving or jumping, without hurting it. Not saved, so a reload never leaves anyone stuck. */
	private static void pin(LivingEntity entity, boolean pinned) {
		for (var attribute : new net.minecraft.core.Holder[] {Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH}) {
			@SuppressWarnings("unchecked")
			AttributeInstance instance = entity.getAttribute(attribute);
			if (instance == null) {
				continue;
			}
			instance.removeModifier(PINNED);
			if (pinned) {
				instance.addTransientModifier(new AttributeModifier(PINNED, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
			}
		}
	}

	@Override
	public void tick() {
		super.tick();
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (takeoverCooldown > 0) {
			takeoverCooldown--;
		}
		if (grabbed == null) {
			return;
		}
		LivingEntity victim = grabbed;
		float breakDamage = (float) (getMaxHealth() * ThingConfig.get().takeoverBreakDamageFraction);
		if (!victim.isAlive() || victim.isRemoved() || victim.level() != level || distanceToSqr(victim) > 36
				|| isOnFire() || damageDuringGrab >= breakDamage || !Assimilation.canBeAssimilated(victim)) {
			releaseVictim();
			return;
		}

		// Hold on: drag the victim in close and keep both still.
		getNavigation().stop();
		victim.setDeltaMovement(Vec3.ZERO);
		victim.needsSync = true;
		getLookControl().setLookAt(victim);
		if (victim instanceof net.minecraft.world.entity.Mob mob) {
			mob.getNavigation().stop();
		}

		grabTicks--;
		if (grabTicks % 10 == 0) {
			level.sendParticles(Assimilation.FLESH, victim.getX(), victim.getY(0.6), victim.getZ(), 8, 0.3, 0.4, 0.3, 0.02);
			level.playSound(null, victim.getX(), victim.getY(), victim.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 0.8F,
					0.5F + random.nextFloat() * 0.3F);
		}
		if (grabTicks <= 0) {
			LivingEntity taken = victim;
			releaseVictim();
			Assimilation.completeTakeover(this, taken);
		}
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		float before = getHealth();
		boolean hurt = super.hurtServer(level, source, damage);
		if (hurt && isHolding()) {
			damageDuringGrab += Math.max(0, before - getHealth());
		}
		return hurt;
	}

	@Override
	public void remove(RemovalReason reason) {
		if (grabbed != null) {
			pin(grabbed, false);
		}
		super.remove(reason);
	}

	// ---------------------------------------------------------------- saving

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.storeNullable("host_type", Identifier.CODEC, hostType);
		output.putFloat("mass", mass);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		hostType = input.read("host_type", Identifier.CODEC).orElse(null);
		mass = input.getFloatOr("mass", 0F);
	}

	/** While holding a victim, the Thing doesn't wander or chase anyone else. */
	private class HoldVictimGoal extends Goal {
		HoldVictimGoal() {
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
		}

		@Override
		public boolean canUse() {
			return isHolding();
		}

		@Override
		public boolean canContinueToUse() {
			return isHolding();
		}
	}
}
