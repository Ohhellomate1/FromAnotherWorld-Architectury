package com.adeptclaws.thething.item;

import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.config.ThingConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Flamethrower built from an antique brass blowtorch. Hold use to spray fire in a short cone.
 * The fuel gauge is the durability bar. When it runs dry it refills itself from coal, charcoal
 * or blaze powder in your other hand.
 */
public class BlowtorchItem extends Item {
	private static final double CONE_COS = Math.cos(Math.toRadians(18));

	public BlowtorchItem(Properties properties) {
		super(properties);
	}

	private static boolean isEmpty(ItemStack stack) {
		return stack.getDamageValue() >= stack.getMaxDamage() - 1;
	}

	/** Pour fuel from the other hand into the tank. */
	private static boolean refuel(Player player, ItemStack torch, InteractionHand torchHand) {
		InteractionHand other = torchHand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
		ItemStack fuel = player.getItemInHand(other);
		int amount = fuel.is(Items.BLAZE_POWDER) ? 400 : fuel.is(Items.COAL) || fuel.is(Items.CHARCOAL) ? 200 : 0;
		if (amount == 0 || torch.getDamageValue() == 0) {
			return false;
		}
		torch.setDamageValue(Math.max(0, torch.getDamageValue() - amount));
		fuel.consume(1, player);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BUCKET_FILL_LAVA, SoundSource.PLAYERS, 0.8F, 1.2F);
		return true;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (isEmpty(stack) && !refuel(player, stack, hand)) {
			player.sendOverlayMessage(Component.literal("Out of fuel. Hold coal, charcoal or blaze powder in your other hand."));
			return InteractionResult.FAIL;
		}
		player.startUsingItem(hand);
		return InteractionResult.CONSUME;
	}

	@Override
	public int getUseDuration(ItemStack stack, LivingEntity user) {
		return 72000;
	}

	@Override
	public ItemUseAnimation getUseAnimation(ItemStack stack) {
		return ItemUseAnimation.NONE;
	}

	@Override
	public void onUseTick(Level level, LivingEntity user, ItemStack stack, int ticksRemaining) {
		if (!(level instanceof ServerLevel server)) {
			return;
		}
		if (isEmpty(stack)) {
			if (!(user instanceof Player player) || !refuel(player, stack, user.getUsedItemHand())) {
				user.stopUsingItem();
				return;
			}
		}
		int tick = 72000 - ticksRemaining;
		if (tick % 2 == 0 && !(user instanceof Player p && p.getAbilities().instabuild)) {
			stack.setDamageValue(Math.min(stack.getMaxDamage() - 1, stack.getDamageValue() + 1));
		}

		double range = ThingConfig.get().flamethrowerRange;
		Vec3 eye = user.getEyePosition();
		Vec3 look = user.getLookAngle();
		BlockHitResult blockHit = level.clip(new ClipContext(eye, eye.add(look.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, user));
		double reach = blockHit.getType() == HitResult.Type.MISS ? range : blockHit.getLocation().distanceTo(eye);

		// The flame jet.
		Vec3 nozzle = eye.add(look.scale(0.6)).add(0, -0.2, 0);
		for (int i = 0; i < 6; i++) {
			double d = user.getRandom().nextDouble() * reach;
			Vec3 p = nozzle.add(look.scale(d));
			double spread = 0.05 + d * 0.06;
			server.sendParticles(i % 3 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.FLAME, p.x, p.y, p.z, 1, spread, spread, spread, 0.01);
		}
		if (tick % 8 == 0) {
			level.playSound(null, user.getX(), user.getY(), user.getZ(), SoundEvents.BLAZE_BURN, SoundSource.PLAYERS, 0.7F, 0.6F);
		}

		// Everything in the cone burns.
		if (tick % 4 == 0) {
			for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(reach + 1), e -> e != user && e.isAlive())) {
				Vec3 to = target.getBoundingBox().getCenter().subtract(eye);
				double dist = to.length();
				if (dist > reach + 0.5 || to.normalize().dot(look) < CONE_COS || !user.hasLineOfSight(target)) {
					continue;
				}
				target.igniteForSeconds(8);
				target.hurtServer(server, Assimilation.damageSource(server, Assimilation.FLAMETHROWER, user), 2.0F);
			}
		}

		// And so does whatever it hits.
		if (ThingConfig.get().flamethrowerSetsBlocksOnFire && blockHit.getType() == HitResult.Type.BLOCK && user.getRandom().nextInt(6) == 0) {
			BlockPos firePos = blockHit.getBlockPos().relative(blockHit.getDirection());
			if (BaseFireBlock.canBePlacedAt(level, firePos, blockHit.getDirection())) {
				level.setBlockAndUpdate(firePos, BaseFireBlock.getState(level, firePos));
			}
		}
	}
}
