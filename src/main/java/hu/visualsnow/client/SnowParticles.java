package hu.visualsnow.client;

import java.util.Random;
import java.util.Set;

import hu.visualsnow.ChunkKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Csak kliensoldali hópelyhek a kijelölt chunkokban. Semmi nem kerül a
 * világba, a szerver időjárása sem változik.
 */
public final class SnowParticles
{
	/** Ilyen távolságig (blokk) esik a hó a játékos körül. */
	private static final int RADIUS = 28;
	/** Ennyi próbálkozás tickenként; ez szabja meg a sűrűséget. */
	private static final int ATTEMPTS_PER_TICK = 220;
	private static final int HEIGHT_ABOVE = 22;
	private static final int HEIGHT_BELOW = 6;
	
	private static final Random RANDOM = new Random();
	
	private SnowParticles()
	{}
	
	public static void tick(Minecraft mc)
	{
		ClientLevel level = mc.level;
		Player player = mc.player;
		if(level == null || player == null)
			return;
		
		Set<Long> zones = ClientZones.get(ClientZones.currentDimension(mc));
		if(zones.isEmpty() || !anyZoneNearby(zones, player))
			return;
		
		double px = player.getX();
		double py = player.getY();
		double pz = player.getZ();
		
		for(int i = 0; i < ATTEMPTS_PER_TICK; i++)
		{
			double x = px + (RANDOM.nextDouble() * 2 - 1) * RADIUS;
			double z = pz + (RANDOM.nextDouble() * 2 - 1) * RADIUS;
			int bx = (int)Math.floor(x);
			int bz = (int)Math.floor(z);
			
			if(!zones.contains(ChunkKey.ofBlock(bx, bz))
				|| !level.hasChunk(bx >> 4, bz >> 4))
				continue;
			
			// Csak a legfelső szilárd blokk fölé, így házakba nem esik be.
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
			double minY = Math.max(top, py - HEIGHT_BELOW);
			double maxY = py + HEIGHT_ABOVE;
			if(minY >= maxY)
				continue;
			
			double y = minY + RANDOM.nextDouble() * (maxY - minY);
			level.addParticle(ParticleTypes.SNOWFLAKE, x, y, z,
				(RANDOM.nextDouble() - 0.5) * 0.04,
				-0.06 - RANDOM.nextDouble() * 0.05,
				(RANDOM.nextDouble() - 0.5) * 0.04);
		}
	}
	
	private static boolean anyZoneNearby(Set<Long> zones, Player player)
	{
		int pcx = (int)Math.floor(player.getX()) >> 4;
		int pcz = (int)Math.floor(player.getZ()) >> 4;
		int r = (RADIUS >> 4) + 1;
		for(int cx = pcx - r; cx <= pcx + r; cx++)
			for(int cz = pcz - r; cz <= pcz + r; cz++)
				if(zones.contains(ChunkKey.pack(cx, cz)))
					return true;
		return false;
	}
}
