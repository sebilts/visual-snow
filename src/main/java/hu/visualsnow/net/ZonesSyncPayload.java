package hu.visualsnow.net;

import java.util.HashMap;
import java.util.Map;

import hu.visualsnow.VisualSnow;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Szerver -> kliens: az összes havazó chunk, dimenziónként. */
public record ZonesSyncPayload(Map<String, long[]> zones)
	implements CustomPacketPayload
{
	public static final Type<ZonesSyncPayload> TYPE =
		new Type<>(VisualSnow.id("zones_sync"));
	public static final StreamCodec<FriendlyByteBuf, ZonesSyncPayload> CODEC =
		StreamCodec.ofMember(ZonesSyncPayload::write, ZonesSyncPayload::read);
	
	private static ZonesSyncPayload read(FriendlyByteBuf buf)
	{
		int dims = Math.min(buf.readVarInt(), 64);
		Map<String, long[]> zones = new HashMap<>();
		for(int i = 0; i < dims; i++)
		{
			String dim = buf.readUtf(256);
			int count = Math.min(buf.readVarInt(), VisualSnow.MAX_CHUNKS);
			long[] chunks = new long[count];
			for(int j = 0; j < count; j++)
				chunks[j] = buf.readLong();
			zones.put(dim, chunks);
		}
		return new ZonesSyncPayload(zones);
	}
	
	private void write(FriendlyByteBuf buf)
	{
		buf.writeVarInt(zones.size());
		for(Map.Entry<String, long[]> e : zones.entrySet())
		{
			buf.writeUtf(e.getKey(), 256);
			buf.writeVarInt(e.getValue().length);
			for(long l : e.getValue())
				buf.writeLong(l);
		}
	}
	
	@Override
	public Type<? extends CustomPacketPayload> type()
	{
		return TYPE;
	}
}
