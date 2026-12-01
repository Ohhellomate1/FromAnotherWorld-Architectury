package com.adeptclaws.thething.assimilation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Thing cells living inside a creature. Stored on the creature and saved with the world.
 *
 * @param stage      how far the takeover has gone
 * @param ticksLeft  ticks until the next stage (only used while incubating or being replaced)
 */
public record Infection(Stage stage, int ticksLeft) {
	public enum Stage {
		/** Cells are spreading. The host still behaves as itself and has no idea. */
		INCUBATING,
		/** Players only: fully taken over and alone, blacking out before the copy replaces them. */
		REPLACING,
		/** The host is now a perfect copy controlled by the Thing. */
		IMITATION
	}

	public static final Codec<Stage> STAGE_CODEC = Codec.STRING.xmap(Stage::valueOf, Stage::name);
	public static final Codec<Infection> CODEC = RecordCodecBuilder.create(i -> i.group(
			STAGE_CODEC.fieldOf("stage").forGetter(Infection::stage),
			Codec.INT.optionalFieldOf("ticks_left", 0).forGetter(Infection::ticksLeft)
	).apply(i, Infection::new));

	public static Infection imitation() {
		return new Infection(Stage.IMITATION, 0);
	}

	public Infection withTicksLeft(int ticks) {
		return new Infection(stage, ticks);
	}
}
