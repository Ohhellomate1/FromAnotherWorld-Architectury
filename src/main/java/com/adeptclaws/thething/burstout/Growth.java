package com.adeptclaws.thething.burstout;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * One body part grown out of a host.
 *
 * @param type  what it is
 * @param slot  which spot on the body it grew from (see {@link BodyPlan})
 * @param x     where it sprouts, in blocks, relative to the host's feet. x is sideways, z is forwards.
 * @param y     height above the feet
 * @param z     forwards from the centre
 * @param yaw   which way it points, turning around the body (degrees, 0 = forwards)
 * @param pitch how far it tilts from straight up (degrees, 90 = level)
 * @param roll  twist around its own length (degrees)
 * @param size  scale; 1 is the size it was modelled at
 * @param born  world time it started growing, so every viewer sees it grow in at the same moment
 * @param seed  random number that keeps its wriggling out of step with the others
 */
public record Growth(GrowthType type, int slot, float x, float y, float z, float yaw, float pitch, float roll, float size, long born, int seed) {
	/** How long a part takes to push out of the body. */
	public static final int GROW_TICKS = 24;

	public static final Codec<Growth> CODEC = RecordCodecBuilder.create(i -> i.group(
			GrowthType.CODEC.fieldOf("type").forGetter(Growth::type),
			Codec.INT.fieldOf("slot").forGetter(Growth::slot),
			Codec.FLOAT.fieldOf("x").forGetter(Growth::x),
			Codec.FLOAT.fieldOf("y").forGetter(Growth::y),
			Codec.FLOAT.fieldOf("z").forGetter(Growth::z),
			Codec.FLOAT.fieldOf("yaw").forGetter(Growth::yaw),
			Codec.FLOAT.fieldOf("pitch").forGetter(Growth::pitch),
			Codec.FLOAT.fieldOf("roll").forGetter(Growth::roll),
			Codec.FLOAT.fieldOf("size").forGetter(Growth::size),
			Codec.LONG.fieldOf("born").forGetter(Growth::born),
			Codec.INT.fieldOf("seed").forGetter(Growth::seed)
	).apply(i, Growth::new));

	public static final StreamCodec<ByteBuf, Growth> STREAM_CODEC = new StreamCodec<>() {
		@Override
		public Growth decode(ByteBuf buf) {
			return new Growth(GrowthType.STREAM_CODEC.decode(buf), buf.readByte(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
					buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readLong(), buf.readInt());
		}

		@Override
		public void encode(ByteBuf buf, Growth g) {
			GrowthType.STREAM_CODEC.encode(buf, g.type);
			buf.writeByte(g.slot);
			buf.writeFloat(g.x);
			buf.writeFloat(g.y);
			buf.writeFloat(g.z);
			buf.writeFloat(g.yaw);
			buf.writeFloat(g.pitch);
			buf.writeFloat(g.roll);
			buf.writeFloat(g.size);
			buf.writeLong(g.born);
			buf.writeInt(g.seed);
		}
	};

	/** 0 when it has just started pushing out, 1 when fully grown. */
	public float progress(long gameTime, float partialTick) {
		return Math.clamp((gameTime - born + partialTick) / GROW_TICKS, 0F, 1F);
	}

	static final StreamCodec<ByteBuf, java.util.List<Growth>> LIST_STREAM_CODEC = STREAM_CODEC.apply(ByteBufCodecs.list(64));
}
