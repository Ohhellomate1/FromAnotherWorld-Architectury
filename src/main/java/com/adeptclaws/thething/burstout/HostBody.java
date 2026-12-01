package com.adeptclaws.thething.burstout;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

/**
 * The body a Thing burst out of. The Thing keeps wearing it: clients draw the original creature
 * (same species, colours, skin, armour) and the growths sprout from it.
 *
 * @param type   the host's creature type
 * @param look   the host's saved appearance (variant, colours, profession, skin, worn gear)
 * @param width  the host's width in blocks, which becomes the Thing's hitbox
 * @param height the host's height in blocks
 */
public record HostBody(Identifier type, CompoundTag look, float width, float height) {
	public static final Codec<HostBody> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("type").forGetter(HostBody::type),
			CompoundTag.CODEC.fieldOf("look").forGetter(HostBody::look),
			Codec.FLOAT.fieldOf("width").forGetter(HostBody::width),
			Codec.FLOAT.fieldOf("height").forGetter(HostBody::height)
	).apply(i, HostBody::new));

	public static final StreamCodec<ByteBuf, HostBody> STREAM_CODEC = StreamCodec.composite(
			Identifier.STREAM_CODEC, HostBody::type,
			ByteBufCodecs.COMPOUND_TAG, HostBody::look,
			ByteBufCodecs.FLOAT, HostBody::width,
			ByteBufCodecs.FLOAT, HostBody::height,
			HostBody::new);

	/** Tall and narrow (people) rather than long and low (animals). */
	public boolean upright() {
		return height > width * 2.4F;
	}
}
