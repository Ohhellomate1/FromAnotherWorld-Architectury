package com.adeptclaws.thething.burstout;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything a revealed Thing has grown so far, plus the spare biomass it can still turn into new parts.
 */
public record Growths(List<Growth> parts, float biomass) {
	public static final Growths NONE = new Growths(List.of(), 0);

	public static final Codec<Growths> CODEC = RecordCodecBuilder.create(i -> i.group(
			Growth.CODEC.listOf().fieldOf("parts").forGetter(Growths::parts),
			Codec.FLOAT.fieldOf("biomass").forGetter(Growths::biomass)
	).apply(i, Growths::new));

	public static final StreamCodec<ByteBuf, Growths> STREAM_CODEC = StreamCodec.composite(
			Growth.LIST_STREAM_CODEC, Growths::parts,
			ByteBufCodecs.FLOAT, Growths::biomass,
			Growths::new);

	public int count(GrowthType type) {
		int n = 0;
		for (Growth g : parts) {
			if (g.type() == type) {
				n++;
			}
		}
		return n;
	}

	public Growths with(Growth growth, float cost) {
		List<Growth> list = new ArrayList<>(parts);
		list.add(growth);
		return new Growths(List.copyOf(list), biomass - cost);
	}

	public Growths without(Growth growth) {
		List<Growth> list = new ArrayList<>(parts);
		list.remove(growth);
		return new Growths(List.copyOf(list), biomass);
	}

	public Growths withBiomass(float value) {
		return new Growths(parts, value);
	}
}
