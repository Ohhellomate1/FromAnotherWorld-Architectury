package com.adeptclaws.thething.command;

import com.adeptclaws.thething.assimilation.Assimilation;
import com.adeptclaws.thething.assimilation.Infection;
import com.adeptclaws.thething.assimilation.RevealReason;
import com.adeptclaws.thething.assimilation.ThingReveal;
import com.adeptclaws.thething.burstout.BurstOut;
import com.adeptclaws.thething.burstout.GrowthType;
import com.adeptclaws.thething.entity.ThingEntity;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collection;
import java.util.function.Predicate;

/**
 * Testing tools for operators:
 * /thething infect|imitate|reveal|cure targets, /thething check target, and
 * /thething grow targets tendril|maw|leg|claw|blister (makes a revealed Thing grow that part now, free of charge).
 */
public final class ThingCommand {
	private ThingCommand() {
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> register(dispatcher));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> growCommand() {
		var targets = Commands.argument("targets", EntityArgument.entities());
		for (GrowthType type : GrowthType.values()) {
			targets.then(Commands.literal(type.getSerializedName()).executes(c -> apply(c.getSource(),
					EntityArgument.getEntities(c, "targets"), "grew a " + type.getSerializedName(), e -> {
						if (!(e instanceof ThingEntity thing) || !(thing.level() instanceof net.minecraft.server.level.ServerLevel level)) {
							return false;
						}
						BurstOut.addBiomass(thing, type.cost);
						return BurstOut.grow(level, thing, type);
					})));
		}
		return Commands.literal("grow").then(targets);
	}

	private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal("thething")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("infect").then(Commands.argument("targets", EntityArgument.entities())
						.executes(c -> apply(c.getSource(), EntityArgument.getEntities(c, "targets"), "infected",
								Assimilation::infect))))
				.then(Commands.literal("imitate").then(Commands.argument("targets", EntityArgument.entities())
						.executes(c -> apply(c.getSource(), EntityArgument.getEntities(c, "targets"), "turned into copies", e -> {
							if (!Assimilation.canBeAssimilated(e) && !Assimilation.isThing(e)) {
								return false;
							}
							Assimilation.cure(e);
							Assimilation.becomeImitation(e);
							return true;
						}))))
				.then(Commands.literal("reveal").then(Commands.argument("targets", EntityArgument.entities())
						.executes(c -> apply(c.getSource(), EntityArgument.getEntities(c, "targets"), "revealed",
								e -> Assimilation.isImitation(e) && ThingReveal.reveal(e, RevealReason.COMMAND, null) != null))))
				.then(growCommand())
				.then(Commands.literal("cure").then(Commands.argument("targets", EntityArgument.entities())
						.executes(c -> apply(c.getSource(), EntityArgument.getEntities(c, "targets"), "cured", e -> {
							if (Assimilation.infection(e) == null) {
								return false;
							}
							Assimilation.cure(e);
							return true;
						}))))
				.then(Commands.literal("check").then(Commands.argument("target", EntityArgument.entity())
						.executes(c -> check(c.getSource(), EntityArgument.getEntity(c, "target"))))));
	}

	private static int apply(CommandSourceStack source, Collection<? extends Entity> targets, String verb, Predicate<LivingEntity> action) {
		int count = 0;
		for (Entity entity : targets) {
			if (entity instanceof LivingEntity living && action.test(living)) {
				count++;
			}
		}
		int done = count;
		source.sendSuccess(() -> Component.literal(done + " " + (done == 1 ? "creature" : "creatures") + " " + verb), true);
		return count;
	}

	private static int check(CommandSourceStack source, Entity target) throws CommandSyntaxException {
		Infection infection = Assimilation.infection(target);
		String name = target.getDisplayName().getString();
		String state;
		if (infection == null) {
			state = Assimilation.isThing(target) ? "is a revealed Thing" : "is clean";
		} else {
			state = switch (infection.stage()) {
				case INCUBATING -> "is infected, turning in " + (infection.ticksLeft() / 20) + " seconds";
				case REPLACING -> "is being replaced right now";
				case IMITATION -> "is a copy";
			};
		}
		source.sendSuccess(() -> Component.literal(name + " " + state), false);
		return infection == null ? 0 : 1;
	}
}
