package com.adeptclaws.thething.entity;

import com.adeptclaws.thething.assimilation.Infection;
import com.adeptclaws.thething.registry.ModAttachments;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

/**
 * What's left walking around after a player is assimilated: the Thing wearing their face.
 * It looks like the player, carries their belongings, tags along with other players and waits
 * for one of them to be alone. Its reveals and stalking are handled with every other copy in
 * {@link com.adeptclaws.thething.assimilation.AssimilationEvents}.
 */
public class PlayerCopyEntity extends PathfinderMob {
	private static final EntityDataAccessor<ResolvableProfile> DATA_PROFILE =
			SynchedEntityData.defineId(PlayerCopyEntity.class, EntityDataSerializers.RESOLVABLE_PROFILE);

	private final List<ItemStack> storedItems = new ArrayList<>();

	public PlayerCopyEntity(EntityType<? extends PlayerCopyEntity> type, Level level) {
		super(type, level);
		this.getNavigation().setCanOpenDoors(true);
		this.setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 20.0)
				.add(Attributes.MOVEMENT_SPEED, 0.3)
				.add(Attributes.FOLLOW_RANGE, 32.0);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder entityData) {
		super.defineSynchedData(entityData);
		entityData.define(DATA_PROFILE, ResolvableProfile.Static.EMPTY);
	}

	@Override
	protected void registerGoals() {
		this.goalSelector.addGoal(0, new FloatGoal(this));
		this.goalSelector.addGoal(1, new OpenDoorGoal(this, true));
		this.goalSelector.addGoal(4, new TagAlongGoal(this));
		this.goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.8));
		this.goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
		this.goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	public ResolvableProfile getProfile() {
		return this.entityData.get(DATA_PROFILE);
	}

	public void setProfile(ResolvableProfile profile) {
		this.entityData.set(DATA_PROFILE, profile);
		profile.name().ifPresent(name -> {
			this.setCustomName(Component.literal(name));
			this.setCustomNameVisible(true);
		});
	}

	public void storeItem(ItemStack stack) {
		storedItems.add(stack);
	}

	/** Drop everything the player was carrying, when the copy dies or bursts. */
	public void dropStoredItems(ServerLevel level) {
		for (ItemStack stack : storedItems) {
			this.spawnAtLocation(level, stack);
		}
		storedItems.clear();
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
		// Not super: the worn items are display copies of what's in storedItems.
		dropStoredItems(level);
	}

	@Override
	public void tick() {
		super.tick();
		// A player copy is always the Thing in disguise, however it was spawned.
		if (!this.level().isClientSide() && !this.hasAttached(ModAttachments.INFECTION)) {
			this.setAttached(ModAttachments.INFECTION, Infection.imitation());
		}
	}

	@Override
	public boolean removeWhenFarAway(double distSqr) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.store("profile", ResolvableProfile.CODEC, getProfile());
		ValueOutput.TypedOutputList<ItemStackWithSlot> items = output.list("stored_items", ItemStackWithSlot.CODEC);
		for (int i = 0; i < storedItems.size(); i++) {
			items.add(new ItemStackWithSlot(i, storedItems.get(i)));
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		input.read("profile", ResolvableProfile.CODEC).ifPresent(this::setProfile);
		storedItems.clear();
		for (ItemStackWithSlot item : input.listOrEmpty("stored_items", ItemStackWithSlot.CODEC)) {
			storedItems.add(item.stack());
		}
	}

	/** Hang around players at a friendly distance, like a teammate would. */
	private static class TagAlongGoal extends Goal {
		private final PathfinderMob mob;
		private @Nullable Player player;

		TagAlongGoal(PathfinderMob mob) {
			this.mob = mob;
			this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			if (mob.getRandom().nextInt(40) != 0) {
				return false;
			}
			player = mob.level().getNearestPlayer(mob, 24.0);
			return player != null && !player.isSpectator() && mob.distanceToSqr(player) > 25.0;
		}

		@Override
		public boolean canContinueToUse() {
			return player != null && player.isAlive() && mob.distanceToSqr(player) > 9.0 && !mob.getNavigation().isDone();
		}

		@Override
		public void start() {
			if (player != null) {
				mob.getNavigation().moveTo(player, 0.9);
			}
		}

		@Override
		public void tick() {
			if (player != null) {
				mob.getLookControl().setLookAt(player);
			}
		}

		@Override
		public void stop() {
			player = null;
			mob.getNavigation().stop();
		}
	}
}
