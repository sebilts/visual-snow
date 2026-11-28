package hu.visualsnow.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.minecraft.client.Minecraft;

/** A szervertől kapott havazó chunkok a kliensen. */
public final class ClientZones
{
	private static final Map<String, Set<Long>> ZONES = new HashMap<>();
	
	private ClientZones()
	{}
	
	public static void set(Map<String, long[]> zones)
	{
		ZONES.clear();
		zones.forEach((dim, chunks) -> {
			Set<Long> set = new HashSet<>(chunks.length * 2);
			for(long c : chunks)
				set.add(c);
			ZONES.put(dim, set);
		});
	}
	
	public static void clear()
	{
		ZONES.clear();
	}
	
	public static Set<Long> get(String dimension)
	{
		return ZONES.getOrDefault(dimension, Set.of());
	}
	
	public static String currentDimension(Minecraft mc)
	{
		return mc.level == null ? ""
			: mc.level.dimension().identifier().toString();
	}
}
