package hu.visualsnow;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * A havazó chunkok szerveroldali tárolása. A világ mappájában, a
 * data/visualsnow_zones.json fájlban van, így világonként külön.
 */
public final class SnowZoneStorage
{
	private static final Gson GSON =
		new GsonBuilder().setPrettyPrinting().create();
	
	private final Path file;
	private final Map<String, Set<Long>> zones = new HashMap<>();
	
	private SnowZoneStorage(Path file)
	{
		this.file = file;
	}
	
	public static SnowZoneStorage load(MinecraftServer server)
	{
		Path file = server.getWorldPath(LevelResource.DATA)
			.resolve("visualsnow_zones.json");
		SnowZoneStorage storage = new SnowZoneStorage(file);
		
		if(!Files.exists(file))
			return storage;
		
		try(Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8))
		{
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			JsonObject dims = root.getAsJsonObject("zones");
			if(dims != null)
				for(Map.Entry<String, JsonElement> e : dims.entrySet())
				{
					Set<Long> set = new HashSet<>();
					for(JsonElement el : e.getValue().getAsJsonArray())
					{
						JsonArray pair = el.getAsJsonArray();
						set.add(ChunkKey.pack(pair.get(0).getAsInt(),
							pair.get(1).getAsInt()));
					}
					if(!set.isEmpty())
						storage.zones.put(e.getKey(), set);
				}
			
		}catch(Exception e)
		{
			VisualSnow.LOGGER.error("Could not read {}", file, e);
		}
		
		return storage;
	}
	
	public void save()
	{
		JsonObject dims = new JsonObject();
		for(Map.Entry<String, Set<Long>> e : zones.entrySet())
		{
			JsonArray arr = new JsonArray();
			for(long key : e.getValue())
			{
				JsonArray pair = new JsonArray();
				pair.add(ChunkKey.x(key));
				pair.add(ChunkKey.z(key));
				arr.add(pair);
			}
			dims.add(e.getKey(), arr);
		}
		JsonObject root = new JsonObject();
		root.addProperty("version", 1);
		root.add("zones", dims);
		
		try
		{
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			try(Writer writer =
				Files.newBufferedWriter(tmp, StandardCharsets.UTF_8))
			{
				GSON.toJson(root, writer);
			}
			Files.move(tmp, file,
				java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			
		}catch(IOException e)
		{
			VisualSnow.LOGGER.error("Could not save {}", file, e);
		}
	}
	
	public Set<Long> get(String dimension)
	{
		return zones.getOrDefault(dimension, Set.of());
	}
	
	public void set(String dimension, Set<Long> chunks)
	{
		if(chunks.isEmpty())
			zones.remove(dimension);
		else
			zones.put(dimension, new HashSet<>(chunks));
	}
	
	public boolean setChunk(String dimension, long chunk, boolean snow)
	{
		Set<Long> set = zones.computeIfAbsent(dimension, d -> new HashSet<>());
		boolean changed = snow ? set.add(chunk) : set.remove(chunk);
		if(set.isEmpty())
			zones.remove(dimension);
		return changed;
	}
	
	public Map<String, Integer> counts()
	{
		Map<String, Integer> result = new HashMap<>();
		zones.forEach((dim, set) -> result.put(dim, set.size()));
		return result;
	}
	
	public Map<String, long[]> snapshot()
	{
		Map<String, long[]> result = new HashMap<>();
		zones.forEach((dim, set) -> result.put(dim,
			set.stream().mapToLong(Long::longValue).toArray()));
		return result;
	}
}
