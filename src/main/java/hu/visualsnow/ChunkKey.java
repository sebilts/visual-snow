package hu.visualsnow;

/** Chunk-koordináták egyetlen long-ba csomagolva (saját formátum, nem a vanilla ChunkPos). */
public final class ChunkKey
{
	private ChunkKey()
	{}
	
	public static long pack(int chunkX, int chunkZ)
	{
		return ((long)chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
	}
	
	public static int x(long key)
	{
		return (int)(key >> 32);
	}
	
	public static int z(long key)
	{
		return (int)key;
	}
	
	public static long ofBlock(int blockX, int blockZ)
	{
		return pack(blockX >> 4, blockZ >> 4);
	}
}
