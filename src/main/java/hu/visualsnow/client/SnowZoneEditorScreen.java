package hu.visualsnow.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.joml.Matrix3x2fStack;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;

import hu.visualsnow.ChunkKey;
import hu.visualsnow.VisualSnow;
import hu.visualsnow.net.SetZonesPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Felülnézeti térkép a játékos környékéről (a blokkok térképszínével, így a
 * házak, utak, víz is látszanak). Bal egérgomb / húzás: hó be, jobb egérgomb /
 * húzás: hó ki, görgő: nagyítás, WASD: mozgatás.
 */
public final class SnowZoneEditorScreen extends Screen
{
	private static final int MIN_RADIUS = 2;
	private static final int MAX_RADIUS = 12;
	private static final int CHUNKS_PER_TICK = 24;
	private static final int REFRESH_TICKS = 100;
	
	private static final int COLOR_UNLOADED = 0xFF1A1A1A;
	private static final int COLOR_SNOW = 0x9066CCFF;
	private static final int COLOR_GRID = 0x30000000;
	
	private static final Identifier MAP_TEXTURE = VisualSnow.id("editor_map");
	
	private final Map<Long, int[]> colorCache = new HashMap<>();
	
	/** A térkép egyetlen textúrába rajzolva: így képkockánként csak 1 rajzolás. */
	private NativeImage mapImage;
	private DynamicTexture mapTexture;
	private int textureSize;
	private boolean mapDirty = true;
	private int lastCenterX = Integer.MIN_VALUE;
	private int lastCenterZ = Integer.MIN_VALUE;
	private int lastRadius = -1;
	private final Map<Long, Integer> cacheAge = new HashMap<>();
	
	private String dimension;
	private Set<Long> original;
	private Set<Long> edit;
	
	private int radius = 6;
	private int panX;
	private int panZ;
	private int ticks;
	
	/** 0 = nincs festés, 1 = hó be, 2 = hó ki */
	private int paintMode;
	
	private int mapX;
	private int mapY;
	private int mapSize;
	
	public SnowZoneEditorScreen()
	{
		super(Component.literal("Hózóna-szerkesztő"));
	}
	
	@Override
	public void init()
	{
		if(edit == null)
		{
			dimension = ClientZones.currentDimension(minecraft);
			original = new HashSet<>(ClientZones.get(dimension));
			edit = new HashSet<>(original);
		}
		
		mapSize = Math.max(64, Math.min(width - 40, height - 70));
		mapX = (width - mapSize) / 2;
		mapY = 30;
		
		int by = mapY + mapSize + 8;
		int cx = width / 2;
		addRenderableWidget(Button
			.builder(Component.literal("Mentés"), b -> save())
			.bounds(cx - 140, by, 90, 20).build());
		addRenderableWidget(Button
			.builder(Component.literal("Középre"), b -> panX = panZ = 0)
			.bounds(cx - 45, by, 90, 20).build());
		addRenderableWidget(Button
			.builder(Component.literal("Mégse"), b -> close())
			.bounds(cx + 50, by, 90, 20).build());
	}
	
	private void save()
	{
		if(ClientPlayNetworking.canSend(SetZonesPayload.TYPE))
		{
			long[] chunks = edit.stream().mapToLong(Long::longValue).toArray();
			ClientPlayNetworking.send(new SetZonesPayload(dimension, chunks));
		}
		close();
	}
	
	private void close()
	{
		minecraft.gui.setScreen(null);
	}
	
	// ---- térkép adatok ----
	
	private int centerChunkX()
	{
		return ((int)Math.floor(minecraft.player.getX()) >> 4) + panX;
	}
	
	private int centerChunkZ()
	{
		return ((int)Math.floor(minecraft.player.getZ()) >> 4) + panZ;
	}
	
	@Override
	public void tick()
	{
		ticks++;
		ClientLevel level = minecraft.level;
		if(level == null || minecraft.player == null)
		{
			close();
			return;
		}
		
		// Ha a játékos dimenziót váltott, a szerkesztő már nem érvényes.
		if(!dimension.equals(ClientZones.currentDimension(minecraft)))
		{
			close();
			return;
		}
		
		int ccx = centerChunkX();
		int ccz = centerChunkZ();
		int budget = CHUNKS_PER_TICK;
		
		// Először a hiányzókat, utána a régieket frissítjük.
		for(int pass = 0; pass < 2 && budget > 0; pass++)
			for(int dz = -radius; dz <= radius && budget > 0; dz++)
				for(int dx = -radius; dx <= radius && budget > 0; dx++)
				{
					int cx = ccx + dx;
					int cz = ccz + dz;
					long key = ChunkKey.pack(cx, cz);
					Integer age = cacheAge.get(key);
					boolean needed = pass == 0 ? age == null
						: age != null && ticks - age > REFRESH_TICKS;
					if(!needed || !level.hasChunk(cx, cz))
						continue;
					
					colorCache.put(key, computeChunk(level, cx, cz));
					cacheAge.put(key, ticks);
					mapDirty = true;
					budget--;
				}
			
		// Memória: a nagyon távoli chunkokat kidobjuk.
		if(ticks % 200 == 0)
			cacheAge.keySet().removeIf(key -> {
				boolean far = Math.abs(ChunkKey.x(key) - ccx) > MAX_RADIUS + 4
					|| Math.abs(ChunkKey.z(key) - ccz) > MAX_RADIUS + 4;
				if(far)
					colorCache.remove(key);
				return far;
			});
		
		if(ccx != lastCenterX || ccz != lastCenterZ || radius != lastRadius)
		{
			lastCenterX = ccx;
			lastCenterZ = ccz;
			lastRadius = radius;
			mapDirty = true;
		}
		
		if(mapDirty)
		{
			updateTexture(ccx, ccz);
			mapDirty = false;
		}
	}
	
	private void updateTexture(int ccx, int ccz)
	{
		int cells = radius * 2 + 1;
		int size = cells * 16;
		
		if(mapTexture == null || textureSize != size)
		{
			releaseTexture();
			mapImage = new NativeImage(size, size, true);
			mapTexture = new DynamicTexture(() -> "visualsnow editor map", mapImage);
			minecraft.getTextureManager().register(MAP_TEXTURE, mapTexture);
			textureSize = size;
		}
		
		for(int j = 0; j < cells; j++)
			for(int i = 0; i < cells; i++)
			{
				int[] colors = colorCache
					.get(ChunkKey.pack(ccx - radius + i, ccz - radius + j));
				for(int z = 0; z < 16; z++)
					for(int x = 0; x < 16; x++)
						mapImage.setPixel(i * 16 + x, j * 16 + z,
							colors == null ? COLOR_UNLOADED : colors[z * 16 + x]);
			}
		
		mapTexture.upload();
	}
	
	private void releaseTexture()
	{
		if(mapTexture != null)
		{
			minecraft.getTextureManager().release(MAP_TEXTURE);
			mapTexture = null;
			mapImage = null;
		}
	}
	
	@Override
	public void removed()
	{
		releaseTexture();
		super.removed();
	}
	
	private static int[] computeChunk(ClientLevel level, int cx, int cz)
	{
		int[] colors = new int[256];
		for(int lz = 0; lz < 16; lz++)
			for(int lx = 0; lx < 16; lx++)
			{
				int wx = (cx << 4) + lx;
				int wz = (cz << 4) + lz;
				int h = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz);
				int hNorth =
					level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz - 1);
				
				BlockPos pos = new BlockPos(wx, h - 1, wz);
				BlockState state = level.getBlockState(pos);
				int rgb = state.getMapColor(level, pos).col;
				if(rgb == 0)
					rgb = 0x707070;
				
				// Domborzat-árnyékolás, mint a vanilla térképen: így a
				// házfalak, tetők jól kivehetők.
				int shade = h > hNorth ? 255 : h == hNorth ? 220 : 180;
				int r = ((rgb >> 16) & 0xFF) * shade / 255;
				int g = ((rgb >> 8) & 0xFF) * shade / 255;
				int b = (rgb & 0xFF) * shade / 255;
				colors[lz * 16 + lx] = 0xFF000000 | r << 16 | g << 8 | b;
			}
		return colors;
	}
	
	// ---- koordináta-átváltás ----
	
	private float scale()
	{
		return mapSize / (float)((radius * 2 + 1) * 16);
	}
	
	/** A térkép rácsában (0..2r) lévő chunk-oszlop az egér alatt, vagy -1. */
	private int cellAt(double screen, int origin)
	{
		double rel = screen - origin;
		if(rel < 0 || rel >= mapSize)
			return -1;
		int cell = (int)(rel / (16 * scale()));
		return Math.min(cell, radius * 2);
	}
	
	private long chunkAt(double mouseX, double mouseY)
	{
		int i = cellAt(mouseX, mapX);
		int j = cellAt(mouseY, mapY);
		if(i < 0 || j < 0)
			return Long.MIN_VALUE;
		return ChunkKey.pack(centerChunkX() - radius + i,
			centerChunkZ() - radius + j);
	}
	
	private void paint(double mouseX, double mouseY)
	{
		if(paintMode == 0)
			return;
		long key = chunkAt(mouseX, mouseY);
		if(key == Long.MIN_VALUE)
			return;
		if(paintMode == 1)
			edit.add(key);
		else
			edit.remove(key);
	}
	
	// ---- bemenet ----
	
	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick)
	{
		if(chunkAt(event.x(), event.y()) != Long.MIN_VALUE)
		{
			// A 26.3 SDL-t használ, ott a gombkódok mások, mint régen (bal != 0).
			int button = event.button();
			paintMode = button == InputConstants.MOUSE_BUTTON_LEFT ? 1
				: button == InputConstants.MOUSE_BUTTON_RIGHT ? 2 : 0;
			paint(event.x(), event.y());
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}
	
	@Override
	public boolean mouseReleased(MouseButtonEvent event)
	{
		paintMode = 0;
		return super.mouseReleased(event);
	}
	
	@Override
	public boolean mouseScrolled(double mouseX, double mouseY,
		double horizontalAmount, double verticalAmount)
	{
		if(verticalAmount > 0)
			radius = Math.max(MIN_RADIUS, radius - 1);
		else if(verticalAmount < 0)
			radius = Math.min(MAX_RADIUS, radius + 1);
		return true;
	}
	
	@Override
	public boolean keyPressed(KeyEvent event)
	{
		switch(event.key())
		{
			case InputConstants.KEY_W:
			panZ--;
			return true;
			
			case InputConstants.KEY_S:
			panZ++;
			return true;
			
			case InputConstants.KEY_A:
			panX--;
			return true;
			
			case InputConstants.KEY_D:
			panX++;
			return true;
		}
		return super.keyPressed(event);
	}
	
	// ---- rajzolás ----
	
	@Override
	public void extractBackground(GuiGraphicsExtractor extractor, int mouseX,
		int mouseY, float partialTicks)
	{
		extractor.fill(0, 0, width, height, 0xE0101418);
	}
	
	@Override
	public void extractRenderState(GuiGraphicsExtractor extractor, int mouseX,
		int mouseY, float partialTicks)
	{
		if(minecraft.player == null)
			return;
		
		// Háttér + gombok először, hogy a háttér ne kerüljön a térkép fölé.
		super.extractRenderState(extractor, mouseX, mouseY, partialTicks);
		
		paint(mouseX, mouseY);
		
		Font font = minecraft.font;
		int ccx = centerChunkX();
		int ccz = centerChunkZ();
		int cells = radius * 2 + 1;
		float scale = scale();
		
		// Keret
		extractor.fill(mapX - 1, mapY - 1, mapX + mapSize + 1,
			mapY + mapSize + 1, 0xFF505860);
		
		// Térkép (egy textúra), felette a hózónák
		if(mapTexture != null)
			extractor.blit(RenderPipelines.GUI_TEXTURED, MAP_TEXTURE, mapX,
				mapY, 0, 0, mapSize, mapSize, mapSize, mapSize);
		
		// Új réteg: különben a Minecraft a textúrát a kijelölések fölé rajzolhatja.
		extractor.guiRenderState.up();
		
		Matrix3x2fStack pose = extractor.pose();
		pose.pushMatrix();
		pose.translate(mapX, mapY);
		pose.scale(scale, scale);
		for(int j = 0; j < cells; j++)
			for(int i = 0; i < cells; i++)
				if(edit.contains(
					ChunkKey.pack(ccx - radius + i, ccz - radius + j)))
					extractor.fill(i * 16, j * 16, i * 16 + 16, j * 16 + 16,
						COLOR_SNOW);
		pose.popMatrix();
		extractor.guiRenderState.up();
		
		// Chunk-rács
		if(16 * scale >= 5)
			for(int i = 1; i < cells; i++)
			{
				int p = Math.round(i * 16 * scale);
				extractor.fill(mapX + p, mapY, mapX + p + 1, mapY + mapSize,
					COLOR_GRID);
				extractor.fill(mapX, mapY + p, mapX + mapSize, mapY + p + 1,
					COLOR_GRID);
			}
		
		// Játékos jelölő
		double originX = (ccx - radius) * 16.0;
		double originZ = (ccz - radius) * 16.0;
		int plx = mapX + (int)((minecraft.player.getX() - originX) * scale);
		int plz = mapY + (int)((minecraft.player.getZ() - originZ) * scale);
		if(plx >= mapX && plx < mapX + mapSize && plz >= mapY
			&& plz < mapY + mapSize)
		{
			extractor.fill(plx - 3, plz - 3, plx + 3, plz + 3, 0xFFFFFFFF);
			extractor.fill(plx - 2, plz - 2, plx + 2, plz + 2, 0xFFE03030);
		}
		
		// Egér alatti chunk kiemelése
		String hoverText = "";
		long hover = chunkAt(mouseX, mouseY);
		if(hover != Long.MIN_VALUE)
		{
			int i = ChunkKey.x(hover) - (ccx - radius);
			int j = ChunkKey.z(hover) - (ccz - radius);
			int x1 = mapX + Math.round(i * 16 * scale);
			int z1 = mapY + Math.round(j * 16 * scale);
			int x2 = mapX + Math.round((i + 1) * 16 * scale);
			int z2 = mapY + Math.round((j + 1) * 16 * scale);
			int c = 0xFFFFFFFF;
			extractor.fill(x1, z1, x2, z1 + 1, c);
			extractor.fill(x1, z2 - 1, x2, z2, c);
			extractor.fill(x1, z1, x1 + 1, z2, c);
			extractor.fill(x2 - 1, z1, x2, z2, c);
			
			int hx = ChunkKey.x(hover);
			int hz = ChunkKey.z(hover);
			hoverText = "Chunk " + hx + ", " + hz + "  (X " + (hx << 4) + "…"
				+ ((hx << 4) + 15) + ", Z " + (hz << 4) + "…" + ((hz << 4) + 15)
				+ ")" + (edit.contains(hover) ? "  §b❄ havazik" : "");
		}
		
		// Szövegek
		extractor.centeredText(font, "Hózóna-szerkesztő  §7" + dimension,
			width / 2, 6, 0xFFFFFFFF);
		extractor.centeredText(font,
			"§7Bal klikk/húzás: hó be  •  Jobb klikk/húzás: hó ki  •  Görgő: nagyítás  •  WASD: mozgatás",
			width / 2, 17, 0xFFFFFFFF);
		
		boolean changed = !edit.equals(original);
		extractor.text(font, "Havazó chunkok: " + edit.size()
			+ (changed ? "  §e(nincs mentve)" : ""), 4, height - 12,
			0xFFFFFFFF);
		if(!hoverText.isEmpty())
			extractor.text(font, hoverText,
				width - 4 - font.width(hoverText), height - 12, 0xFFFFFFFF);
		
	}
	
	@Override
	public boolean isPauseScreen()
	{
		return false;
	}
}
