package com.adeptclaws.thething.entity;

import com.adeptclaws.thething.TheThing;
import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.assimilation.FireFear;
import com.adeptclaws.thething.assimilation.RevealReason;
import com.adeptclaws.thething.burstout.BurstOut;
import com.adeptclaws.thething.burstout.TendrilLashGoal;
import com.adeptclaws.thething.config.ThingConfig;
import com.adeptclaws.thething.registry.ModItems;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.item.ItemStack;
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

	private static final EntityDataAccessor<Boolean> DATA_INCAPACITATED =
			SynchedEntityData.defineId(ThingEntity.class, EntityDataSerializers.BOOLEAN);

	/** Ticks left lying collapsed. Only fire or a cattle prod can finish it off meanwhile. */
	private int incapacitatedTicks;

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
		this.goalSelector.addGoal(2, new FearFireGoal());
		this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.2, false));
		this.goalSelector.addGoal(4, new TendrilLashGoal(this));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 1.0));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
		this.targetSelector.addGoal(1, new HurtByTargetGoal(this));
		this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true,
				(target, level) -> Assimilation.canBeAssimilated(target)));
		this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, true,
				(target, level) -> Assimilation.canBeAssimilated(target)));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder entityData) {
		super.defineSynchedData(entityData);
		entityData.define(DATA_INCAPACITATED, false);
	}

	// ---------------------------------------------------------------- collapsing instead of dying

	public boolean isIncapacitated() {
		return this.entityData.get(DATA_INCAPACITATED);
	}

	public int getIncapacitatedTicks() {
		return incapacitatedTicks;
	}

	public int getGrabTicks() {
		return grabTicks;
	}

	public @Nullable LivingEntity getGrabbed() {
		return grabbed;
	}

	private void collapse() {
		releaseVictim();
		this.entityData.set(DATA_INCAPACITATED, true);
		this.incapacitatedTicks = ThingConfig.get().incapacitatedSeconds * 20;
		this.setHealth(1.0F);
		this.setTarget(null);
		this.getNavigation().stop();
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_STUNNED, SoundSource.HOSTILE, 1.0F, 0.6F);
	}

	private void recover() {
		this.entityData.set(DATA_INCAPACITATED, false);
		this.incapacitatedTicks = 0;
		this.setHealth(getMaxHealth() * 0.5F);
		this.level().playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.2F, 0.7F);
	}

	/** Brief stun from a cattle prod on a Thing that's still up. */
	public void shock(int ticks) {
		releaseVictim();
		this.stunTicks = Math.max(stunTicks, ticks);
	}

	private int stunTicks;

	@Override
	protected boolean isImmobile() {
		return super.isImmobile() || isIncapacitated() || stunTicks > 0;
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
			if (reason == RevealReason.AMBUSH) {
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
		if (isIncapacitated() || stunTicks > 0) {
			return false;
		}
		// Once revealed it has nothing left to hide, so it grabs whoever it reaches, watched or not.
		if (!isHolding() && takeoverCooldown <= 0 && target instanceof LivingEntity victim
				&& Assimilation.canBeAssimilated(victim)) {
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

	// ---------------------------------------------------------------- burst-out body (see BurstOut)

	@Override
	protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
		var host = BurstOut.dimensions(this);
		return host != null ? host : super.getDefaultDimensions(pose);
	}

	@Override
	public boolean onClimbable() {
		return super.onClimbable() || BurstOut.canClimb(this);
	}

	@Override
	public void tick() {
		super.tick();
		BurstOut.tick(this);
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (takeoverCooldown > 0) {
			takeoverCooldown--;
		}
		if (stunTicks > 0) {
			stunTicks--;
			getNavigation().stop();
		}
		if (isIncapacitated()) {
			setTarget(null);
			getNavigation().stop();
			if (--incapacitatedTicks % 40 == 0) {
				level.sendParticles(Assimilation.FLESH, getX(), getY(0.3), getZ(), 6, 0.4, 0.2, 0.4, 0.01);
			}
			if (incapacitatedTicks <= 0) {
				recover();
			}
			return;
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
		boolean fire = source.is(DamageTypeTags.IS_FIRE);
		boolean absolute = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY); // /kill and the void
		ItemStack weapon = source.getWeaponItem();
		boolean prod = weapon != null && weapon.is(ModItems.CATTLE_PROD) && source.getDirectEntity() == source.getEntity();

		if (isIncapacitated()) {
			if (prod) {
				// The prod finishes a collapsed Thing without burning it.
				return super.hurtServer(level, Assimilation.damageSource(level, Assimilation.ELECTROCUTED, source.getEntity()), Float.MAX_VALUE);
			}
			if (!fire && !absolute) {
				return false; // ordinary weapons just churn the flesh
			}
			return super.hurtServer(level, source, damage);
		}
		if (!fire && !absolute && damage >= getHealth()) {
			// Only fire really kills it. Anything else knocks it down for a while.
			super.hurtServer(level, source, Math.max(0, getHealth() - 1.0F));
			collapse();
			return true;
		}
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
		output.putInt("incapacitated_ticks", isIncapacitated() ? incapacitatedTicks : 0);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		hostType = input.read("host_type", Identifier.CODEC).orElse(null);
		mass = input.getFloatOr("mass", 0F);
		incapacitatedTicks = input.getIntOr("incapacitated_ticks", 0);
		this.entityData.set(DATA_INCAPACITATED, incapacitatedTicks > 0);
	}

	/**
	 * Fire is the one thing it fears. It backs away from flames, lava and anyone with the blowtorch,
	 * and when it's burning it bolts. Cornered, with its attacker right on it, it lashes out instead.
	 */
	private class FearFireGoal extends Goal {
		private @Nullable Vec3 threat;
		private int recheck;

		FearFireGoal() {
			this.setFlags(EnumSet.of(Flag.MOVE));
		}

		@Override
		public boolean canUse() {
			if (isIncapacitated() || isHolding() || !(level() instanceof ServerLevel level)) {
				return false;
			}
			if (tickCount % 5 != 0 && !isOnFire()) {
				return false;
			}
			threat = FireFear.nearestThreat(level, ThingEntity.this, isOnFire() ? 8 : 5);
			if (threat == null && isOnFire()) {
				threat = getLastHurtByMob() != null ? getLastHurtByMob().position() : position();
			}
			if (threat == null) {
				return false;
			}
			// Cornered: its attacker is right on it. Fight instead of fleeing.
			LivingEntity target = getTarget();
			return !(target != null && distanceToSqr(target) < 2.5 * 2.5 && isOnFire());
		}

		@Override
		public void start() {
			flee();
		}

		@Override
		public boolean canContinueToUse() {
			return !getNavigation().isDone() && !isIncapacitated() && !isHolding();
		}

		@Override
		public void tick() {
			if (--recheck <= 0 && level() instanceof ServerLevel level) {
				Vec3 next = FireFear.nearestThreat(level, ThingEntity.this, isOnFire() ? 8 : 5);
				if (next != null) {
					threat = next;
					flee();
				}
			}
		}

		private void flee() {
			recheck = 10;
			if (threat == null) {
				return;
			}
			Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(ThingEntity.this, 12, 6, threat);
			if (away != null) {
				getNavigation().moveTo(away.x, away.y, away.z, isOnFire() ? 1.7 : 1.3);
				if (random.nextInt(3) == 0) {
					playSound(SoundEvents.RAVAGER_HURT, 1.0F, 0.6F);
				}
			}
		}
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
