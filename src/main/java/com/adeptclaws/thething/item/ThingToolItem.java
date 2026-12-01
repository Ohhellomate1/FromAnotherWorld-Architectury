package com.adeptclaws.thething.item;

import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.assimilation.RevealReason;
import com.adeptclaws.thething.assimilation.ThingReveal;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Debug tool. Sneak and use in the air to switch mode; use on a creature to apply it.
 */
public class ThingToolItem extends Item {
	public enum Mode {
		INFECT("Infect"), MAKE_COPY("Make copy"), BURST_OUT("Burst out"), CURE("Cure");

		final String label;

		Mode(String label) {
			this.label = label;
		}
	}

	private static final Map<UUID, Mode> MODES = new ConcurrentHashMap<>();

	public ThingToolItem(Properties properties) {
		super(properties);
	}

	private static Mode mode(Player player) {
		return MODES.getOrDefault(player.getUUID(), Mode.INFECT);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!player.isShiftKeyDown()) {
			if (!level.isClientSide()) {
				player.sendOverlayMessage(Component.literal("Mode: " + mode(player).label + "  (sneak + use to switch)").withStyle(ChatFormatting.LIGHT_PURPLE));
			}
			return InteractionResult.PASS;
		}
		if (!level.isClientSide()) {
			Mode next = Mode.values()[(mode(player).ordinal() + 1) % Mode.values().length];
			MODES.put(player.getUUID(), next);
			player.sendOverlayMessage(Component.literal("Mode: " + next.label).withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
		if (player.level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		Mode mode = mode(player);
		boolean worked = switch (mode) {
			case INFECT -> Assimilation.infect(target);
			case MAKE_COPY -> {
				if (!Assimilation.canBeAssimilated(target) && !Assimilation.isThing(target)) {
					yield false;
				}
				Assimilation.cure(target);
				Assimilation.becomeImitation(target);
				yield true;
			}
			case BURST_OUT -> {
				if (!Assimilation.isImitation(target)) {
					if (!Assimilation.canBeAssimilated(target) && Assimilation.infection(target) == null) {
						yield false;
					}
					Assimilation.cure(target);
					Assimilation.becomeImitation(target);
				}
				yield target.isAlive() && ThingReveal.reveal(target, RevealReason.COMMAND, null) != null;
			}
			case CURE -> {
				if (Assimilation.infection(target) == null) {
					yield false;
				}
				Assimilation.cure(target);
				yield true;
			}
		};
		player.sendOverlayMessage(Component.literal(mode.label + (worked ? ": done" : ": can't do that to this creature"))
				.withStyle(worked ? ChatFormatting.GREEN : ChatFormatting.RED));
		return InteractionResult.SUCCESS;
	}
}
