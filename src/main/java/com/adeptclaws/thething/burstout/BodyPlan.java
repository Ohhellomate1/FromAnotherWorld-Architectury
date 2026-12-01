package com.adeptclaws.thething.burstout;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Where on a body things can sprout from. Positions are fractions of the host's size, so the same
 * plan fits a chicken or a horse. People (tall and narrow) and animals (long and low) get different
 * plans: a person's chest splits open, an animal's back sprouts legs, and so on.
 */
public final class BodyPlan {
	/**
	 * One spot on the body.
	 *
	 * @param x     sideways, as a fraction of width
	 * @param y     up, as a fraction of height
	 * @param z     forwards, as a fraction of width
	 * @param out   which way growths from here point
	 * @param fits  which growths look right here
	 */
	public record Slot(String name, float x, float y, float z, Vec3 out, Set<GrowthType> fits) {
	}

	private static final GrowthType T = GrowthType.TENDRIL, M = GrowthType.MAW, L = GrowthType.LEG, C = GrowthType.CLAW, B = GrowthType.BLISTER;

	private static Slot slot(String name, float x, float y, float z, double ox, double oy, double oz, GrowthType first, GrowthType... rest) {
		return new Slot(name, x, y, z, new Vec3(ox, oy, oz).normalize(), EnumSet.of(first, rest));
	}

	/** People: villagers, player copies, anything tall and narrow. */
	public static final List<Slot> UPRIGHT = List.of(
			slot("head", 0, 0.95F, 0.05F, 0, 1, 0.35, M, T),
			slot("face", 0, 0.84F, 0.75F, 0, 0.2, 1, M, T),
			slot("chest", 0, 0.66F, 0.7F, 0, 0.1, 1, M, T, B),
			slot("belly", 0, 0.5F, 0.7F, 0, -0.1, 1, T, M, B),
			slot("upper_back", 0, 0.7F, -0.7F, 0, 0.5, -1, T, L, C, B),
			slot("lower_back", 0, 0.52F, -0.7F, 0, -0.2, -1, T, L, B),
			slot("left_shoulder", 1.2F, 0.76F, 0, 1, 0.7, 0, C, T, B),
			slot("right_shoulder", -1.2F, 0.76F, 0, -1, 0.7, 0, C, T, B),
			slot("left_side", 0.9F, 0.5F, -0.1F, 1, -0.6, 0, L, C, T, B),
			slot("right_side", -0.9F, 0.5F, -0.1F, -1, -0.6, 0, L, C, T, B),
			slot("left_arm", 1.45F, 0.58F, 0.15F, 1, 0, 0.5, B, T),
			slot("right_arm", -1.45F, 0.58F, 0.15F, -1, 0, 0.5, B, T));

	/** Animals: cows, pigs, horses, dogs. Their heads stick out past the front of the hitbox. */
	public static final List<Slot> FOUR_LEGGED = List.of(
			slot("head", 0, 0.8F, 1.3F, 0, 0.4, 1, M, T),
			slot("neck", 0, 0.95F, 0.8F, 0, 1, 0.5, T, C, B),
			slot("back", 0, 1.0F, 0, 0, 1, 0, M, T, C, B),
			slot("rump", 0, 0.98F, -0.8F, 0, 1, -0.4, T, B, L),
			slot("left_front_flank", 0.9F, 0.6F, 0.6F, 1, -0.25, 0.2, L, C),
			slot("right_front_flank", -0.9F, 0.6F, 0.6F, -1, -0.25, 0.2, L, C),
			slot("left_rear_flank", 0.9F, 0.6F, -0.6F, 1, -0.25, -0.2, L, T, B),
			slot("right_rear_flank", -0.9F, 0.6F, -0.6F, -1, -0.25, -0.2, L, T, B),
			slot("left_side", 0.9F, 0.75F, 0, 1, 0.3, 0, M, B, T),
			slot("right_side", -0.9F, 0.75F, 0, -1, 0.3, 0, M, B, T),
			slot("belly", 0, 0.35F, 0, 0, -1, 0, L, T),
			slot("tail", 0, 0.75F, -1.4F, 0, 0.3, -1, T));

	public static List<Slot> of(HostBody body) {
		return body.upright() ? UPRIGHT : FOUR_LEGGED;
	}

	/**
	 * Pick where a new growth goes: a free spot that suits it, or failing that any spot that suits it
	 * (they pile up), or failing that anywhere.
	 */
	public static int pickSlot(List<Slot> plan, GrowthType type, Growths current, RandomSource random) {
		int[] used = new int[plan.size()];
		for (Growth g : current.parts()) {
			if (g.slot() >= 0 && g.slot() < used.length) {
				used[g.slot()]++;
			}
		}
		int best = -1;
		float bestScore = Float.MAX_VALUE;
		for (int i = 0; i < plan.size(); i++) {
			float score = used[i] * 10 + random.nextFloat() * 3;
			if (!plan.get(i).fits().contains(type)) {
				score += 100;
			}
			if (score < bestScore) {
				bestScore = score;
				best = i;
			}
		}
		return best;
	}

	/** Turn a spot on the body into an actual growth, jiggled a little so no two look alike. */
	public static Growth place(HostBody body, int slotIndex, GrowthType type, long now, RandomSource random) {
		Slot slot = of(body).get(slotIndex);
		float w = body.width(), h = body.height();
		float jitter = 0.12F;
		float x = slot.x() * w * 0.5F + (random.nextFloat() - 0.5F) * w * jitter;
		float y = slot.y() * h + (random.nextFloat() - 0.5F) * h * jitter;
		float z = slot.z() * w * 0.5F + (random.nextFloat() - 0.5F) * w * jitter;

		Vec3 out = slot.out();
		float pitch = (float) Math.toDegrees(Math.acos(Mth.clamp(out.y, -1, 1)));
		float yaw = (float) Math.toDegrees(Math.atan2(out.x, out.z));
		pitch += (random.nextFloat() - 0.5F) * 40;
		yaw += (random.nextFloat() - 0.5F) * 40;
		// Legs and arms keep their joints bending towards the ground; everything else twists any way.
		boolean jointed = type == GrowthType.LEG || type == GrowthType.CLAW;
		float roll = jointed ? (random.nextFloat() - 0.5F) * 30 : random.nextFloat() * 360;

		float hostScale = Mth.clamp((float) Math.sqrt(w * h) / 1.05F, 0.45F, 1.6F);
		float size = hostScale * (0.8F + random.nextFloat() * 0.4F);
		return new Growth(type, slotIndex, x, y, z, yaw, pitch, roll, size, now, random.nextInt());
	}

	private BodyPlan() {
	}
}
