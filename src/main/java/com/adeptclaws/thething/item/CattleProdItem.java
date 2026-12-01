package com.adeptclaws.thething.item;

import com.adeptclaws.thething.entity.ThingEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * A jab with this stuns whatever it hits. On a Thing that has collapsed, it finishes the job
 * without burning it (the kill itself is handled in {@link ThingEntity#hurtServer}).
 */
public class CattleProdItem extends Item {
	public CattleProdItem(Properties properties) {
		super(properties);
	}

	@Override
	public void hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
		if (target.level() instanceof ServerLevel level) {
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(0.6), target.getZ(), 25, 0.3, 0.5, 0.3, 0.3);
			level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BEE_STING, SoundSource.PLAYERS, 1.0F, 0.5F);
		}
		if (target instanceof ThingEntity thing) {
			thing.shock(30);
		} else {
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 4), attacker);
			target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1), attacker);
		}
		stack.hurtAndBreak(1, attacker, EquipmentSlot.MAINHAND);
	}
}
