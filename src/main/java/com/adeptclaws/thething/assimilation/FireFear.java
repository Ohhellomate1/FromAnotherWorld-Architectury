package com.adeptclaws.thething.assimilation;

import com.adeptclaws.thething.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a Thing is afraid of: open flames, lava, burning creatures, and anyone carrying the blowtorch.
 * Ordinary torches don't count, or Things would never come near a base.
 */
public final class FireFear {
	private FireFear() {
	}

	/** Where the scariest nearby fire is, or null if there's none within the radius. */
	public static @Nullable Vec3 nearestThreat(ServerLevel level, LivingEntity entity, int radius) {
		Vec3 best = null;
		double bestDist = Double.MAX_VALUE;

		for (LivingEntity other : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(radius + 2),
				e -> e != entity && e.isAlive())) {
			boolean armed = other instanceof Player player
					&& (player.getMainHandItem().is(ModItems.BLOWTORCH) || player.getOffhandItem().is(ModItems.BLOWTORCH));
			// A blowtorch is feared from further away than a burning body.
			double reach = armed ? radius + 2 : other.isOnFire() ? radius : -1;
			double dist = other.distanceTo(entity);
			if (reach > 0 && dist <= reach && dist < bestDist) {
				best = other.position();
				bestDist = dist;
			}
		}

		BlockPos center = entity.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -2, -radius), center.offset(radius, 2, radius))) {
			BlockState state = level.getBlockState(pos);
			boolean fire = state.is(BlockTags.FIRE) || state.getFluidState().is(FluidTags.LAVA)
					|| (state.is(BlockTags.CAMPFIRES) && CampfireBlock.isLitCampfire(state));
			if (fire) {
				double dist = Math.sqrt(pos.distToCenterSqr(entity.position()));
				if (dist < bestDist && dist <= radius) {
					best = Vec3.atCenterOf(pos);
					bestDist = dist;
				}
			}
		}
		return best;
	}

	/** Is this creature armed with fire right now? */
	public static boolean isArmed(LivingEntity entity) {
		return entity.getMainHandItem().is(ModItems.BLOWTORCH) || entity.getOffhandItem().is(ModItems.BLOWTORCH);
	}
}
