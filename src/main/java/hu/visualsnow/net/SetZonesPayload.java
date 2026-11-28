package hu.visualsnow.net;

import hu.visualsnow.VisualSnow;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Kliens -> szerver: az operátor elmenti egy dimenzió havazó chunkjait. */
public record SetZonesPayload(String dimension, long[] chunks)
	implements CustomPacketPayload
{
	public static final Type<SetZonesPayload> TYPE =
		new Type<>(VisualSnow.id("set_zones"));
	public static final StreamCodec<FriendlyByteBuf, SetZonesPayload> CODEC =
		StreamCodec.ofMember(SetZonesPayload::write, SetZonesPayload::read);
	
	private static SetZonesPayload read(FriendlyByteBuf buf)
	{
		String dim = buf.readUtf(256);
		int count = buf.readVarInt();
		if(count < 0 || count > VisualSnow.MAX_CHUNKS)
			throw new IllegalArgumentException("Too many snow chunks: " + count);
		long[] chunks = new long[count];
		for(int i = 0; i < count; i++)
			chunks[i] = buf.readLong();
		return new SetZonesPayload(dim, chunks);
	}
	
	private void write(FriendlyByteBuf buf)
	{
		buf.writeUtf(dimension, 256);
		buf.writeVarInt(chunks.length);
		for(long l : chunks)
			buf.writeLong(l);
	}
	
	@Override
	public Type<? extends CustomPacketPayload> type()
	{
		return TYPE;
	}
}
