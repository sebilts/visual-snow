package hu.visualsnow;

import static net.minecraft.commands.Commands.literal;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import hu.visualsnow.net.OpenEditorPayload;
import hu.visualsnow.net.RequestEditorPayload;
import hu.visualsnow.net.SetZonesPayload;
import hu.visualsnow.net.ZonesSyncPayload;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.phys.Vec3;

public final class VisualSnow implements ModInitializer
{
	public static final String MOD_ID = "visualsnow";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	
	/** Biztonsági felső korlát dimenziónként (kb. 1000x1000 chunk = 16k x 16k blokk). */
	public static final int MAX_CHUNKS = 1_000_000;
	private static final int MAX_PACKET = 8 * MAX_CHUNKS + 64 * 1024;
	
	private static SnowZoneStorage storage;
	
	public static Identifier id(String path)
	{
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
	
	@Override
	public void onInitialize()
	{
		PayloadTypeRegistry.clientboundPlay().registerLarge(
			ZonesSyncPayload.TYPE, ZonesSyncPayload.CODEC, MAX_PACKET);
		PayloadTypeRegistry.clientboundPlay().register(OpenEditorPayload.TYPE,
			OpenEditorPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay()
			.register(RequestEditorPayload.TYPE, RequestEditorPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().registerLarge(
			SetZonesPayload.TYPE, SetZonesPayload.CODEC, MAX_PACKET);
		
		ServerLifecycleEvents.SERVER_STARTED
			.register(server -> storage = SnowZoneStorage.load(server));
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> storage = null);
		
		ServerPlayConnectionEvents.JOIN.register(
			(handler, sender, server) -> syncTo(handler.getPlayer()));
		
		ServerPlayNetworking.registerGlobalReceiver(RequestEditorPayload.TYPE,
			(payload, context) -> openEditor(context.player()));
		
		ServerPlayNetworking.registerGlobalReceiver(SetZonesPayload.TYPE,
			(payload, context) -> handleSetZones(context.player(), payload));
		
		CommandRegistrationCallback.EVENT.register(
			(dispatcher, buildContext, selection) -> registerCommands(
				dispatcher));
	}
	
	public static boolean isOperator(ServerPlayer player)
	{
		return player.permissions()
			.hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}
	
	private static String dimensionOf(ServerPlayer player)
	{
		return player.level().dimension().identifier().toString();
	}
	
	private static void syncTo(ServerPlayer player)
	{
		if(storage == null
			|| !ServerPlayNetworking.canSend(player, ZonesSyncPayload.TYPE))
			return;
		ServerPlayNetworking.send(player,
			new ZonesSyncPayload(storage.snapshot()));
	}
	
	private static void broadcast(MinecraftServer server)
	{
		for(ServerPlayer player : server.getPlayerList().getPlayers())
			syncTo(player);
	}
	
	private static boolean openEditor(ServerPlayer player)
	{
		if(!isOperator(player))
		{
			player.sendSystemMessage(Component.literal(
				"§cA hózónák szerkesztéséhez operátor jog kell."));
			return false;
		}
		
		if(!ServerPlayNetworking.canSend(player, OpenEditorPayload.TYPE))
		{
			player.sendSystemMessage(Component.literal(
				"§cA szerkesztőhöz a Visual Snow modnak a kliensen is fent kell lennie."));
			return false;
		}
		
		syncTo(player);
		ServerPlayNetworking.send(player, OpenEditorPayload.INSTANCE);
		return true;
	}
	
	private static void handleSetZones(ServerPlayer player,
		SetZonesPayload payload)
	{
		if(storage == null)
			return;
		
		if(!isOperator(player))
		{
			LOGGER.warn("{} tried to edit snow zones without permission",
				player.getName().getString());
			return;
		}
		
		String dim = payload.dimension();
		if(dim.isBlank())
			return;
		
		Set<Long> set = new HashSet<>();
		for(long chunk : payload.chunks())
			set.add(chunk);
		
		storage.set(dim, set);
		storage.save();
		broadcast(player.level().getServer());
		
		player.sendSystemMessage(Component.literal("§bHózónák mentve: §f"
			+ set.size() + " chunk §7(" + dim + ")"));
		LOGGER.info("{} saved {} snow chunks in {}",
			player.getName().getString(), set.size(), dim);
	}
	
	private static void registerCommands(
		CommandDispatcher<CommandSourceStack> dispatcher)
	{
		dispatcher.register(literal("havazas")
			.requires(source -> source.permissions()
				.hasPermission(Permissions.COMMANDS_GAMEMASTER))
			.then(literal("szerkeszt").executes(ctx -> {
				ServerPlayer player = ctx.getSource().getPlayerOrException();
				return openEditor(player) ? 1 : 0;
			})).then(literal("be").executes(ctx -> setHere(ctx, true)))
			.then(literal("ki").executes(ctx -> setHere(ctx, false)))
			.then(literal("torol").executes(VisualSnow::clearDimension))
			.then(literal("lista").executes(VisualSnow::list)));
	}
	
	private static int setHere(CommandContext<CommandSourceStack> ctx,
		boolean snow)
	{
		CommandSourceStack source = ctx.getSource();
		if(storage == null)
			return 0;
		
		Vec3 pos = source.getPosition();
		int cx = (int)Math.floor(pos.x) >> 4;
		int cz = (int)Math.floor(pos.z) >> 4;
		String dim = source.getLevel().dimension().identifier().toString();
		
		boolean changed = storage.setChunk(dim, ChunkKey.pack(cx, cz), snow);
		if(changed)
		{
			storage.save();
			broadcast(source.getServer());
		}
		
		String msg = "Chunk " + cx + ", " + cz + ": "
			+ (snow ? "§bhavazik" : "§7nem havazik")
			+ (changed ? "" : " §8(már így volt)");
		source.sendSuccess(() -> Component.literal(msg), false);
		return 1;
	}
	
	private static int clearDimension(CommandContext<CommandSourceStack> ctx)
	{
		CommandSourceStack source = ctx.getSource();
		if(storage == null)
			return 0;
		
		String dim = source.getLevel().dimension().identifier().toString();
		int count = storage.get(dim).size();
		storage.set(dim, Set.of());
		storage.save();
		broadcast(source.getServer());
		
		source.sendSuccess(() -> Component.literal(
			"§bTörölve: " + count + " havazó chunk §7(" + dim + ")"), true);
		return count;
	}
	
	private static int list(CommandContext<CommandSourceStack> ctx)
		throws CommandSyntaxException
	{
		CommandSourceStack source = ctx.getSource();
		if(storage == null)
			return 0;
		
		Map<String, Integer> counts = storage.counts();
		if(counts.isEmpty())
		{
			source.sendSuccess(
				() -> Component.literal("§7Sehol nem havazik."), false);
			return 0;
		}
		
		counts.forEach((dim, count) -> source.sendSuccess(
			() -> Component.literal("§b" + dim + "§f: " + count + " chunk"),
			false));
		return counts.size();
	}
}
