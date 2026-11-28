package hu.visualsnow.client;

import com.mojang.blaze3d.platform.InputConstants;

import hu.visualsnow.VisualSnow;
import hu.visualsnow.net.OpenEditorPayload;
import hu.visualsnow.net.RequestEditorPayload;
import hu.visualsnow.net.ZonesSyncPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public final class VisualSnowClient implements ClientModInitializer
{
	private static KeyMapping editorKey;
	
	@Override
	public void onInitializeClient()
	{
		KeyMapping.Category category =
			KeyMapping.Category.register(VisualSnow.id("main"));
		editorKey = KeyMappingHelper.registerKeyMapping(
			new KeyMapping("key.visualsnow.editor", InputConstants.Type.KEYBOARD,
				InputConstants.KEY_H, category));
		
		ClientPlayNetworking.registerGlobalReceiver(ZonesSyncPayload.TYPE,
			(payload, context) -> ClientZones.set(payload.zones()));
		
		ClientPlayNetworking.registerGlobalReceiver(OpenEditorPayload.TYPE,
			(payload, context) -> {
				Minecraft mc = Minecraft.getInstance();
				mc.gui.setScreen(new SnowZoneEditorScreen());
			});
		
		ClientPlayConnectionEvents.DISCONNECT
			.register((listener, client) -> ClientZones.clear());
		
		ClientTickEvents.END_CLIENT_TICK.register(VisualSnowClient::onTick);
	}
	
	private static void onTick(Minecraft mc)
	{
		while(editorKey.consumeClick())
		{
			if(mc.player == null)
				continue;
			
			if(ClientPlayNetworking.canSend(RequestEditorPayload.TYPE))
				ClientPlayNetworking.send(RequestEditorPayload.INSTANCE);
			else
				mc.gui.hud.getChat().addClientSystemMessage(Component.literal(
					"§cEzen a szerveren nincs fent a Visual Snow mod."));
		}
		
		SnowParticles.tick(mc);
	}
}
