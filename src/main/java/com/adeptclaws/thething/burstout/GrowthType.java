package com.adeptclaws.thething.burstout;

import com.adeptclaws.thething.TheThing;
import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.util.StringRepresentable;
import io.netty.buffer.ByteBuf;

/**
 * The kinds of body part a Thing can grow out of its host. Each one changes how it fights.
 *
 * <p>Each type has a Blockbench model at {@code assets/thething/geo/growth/<name>.geo.json} and a
 * texture at {@code assets/thething/textures/entity/growth/<name>.png}.
 */
public enum GrowthType implements StringRepresentable {
	/** Long whipping tentacle: lets it lash and drag victims from a distance. */
	TENDRIL("tendril", 1),
	/** The body splits open into a toothed mouth: harder bites that feed it. */
	MAW("maw", 2),
	/** Spindly jointed leg: faster, and with two or more it climbs walls. */
	LEG("leg", 1),
	/** Clawed arm: heavier hits that knock people back. */
	CLAW("claw", 2),
	/** Cluster of hardened blisters: armour. */
	BLISTER("blister", 1);

	public static final Codec<GrowthType> CODEC = StringRepresentable.fromEnum(GrowthType::values);
	public static final StreamCodec<ByteBuf, GrowthType> STREAM_CODEC = ByteBufCodecs.idMapper(i -> values()[i], Enum::ordinal);

	private final String name;
	/** Biomass it takes to grow one. */
	public final int cost;

	GrowthType(String name, int cost) {
		this.name = name;
		this.cost = cost;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	public Identifier model() {
		return TheThing.id("geo/growth/" + name + ".geo.json");
	}

	public Identifier texture() {
		return TheThing.id("textures/entity/growth/" + name + ".png");
	}
}
