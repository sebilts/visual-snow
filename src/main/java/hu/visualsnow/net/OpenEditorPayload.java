package hu.visualsnow.net;

import hu.visualsnow.VisualSnow;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Szerver -> kliens: nyisd meg a szerkesztőt (csak operátornak küldjük). */
public record OpenEditorPayload() implements CustomPacketPayload
{
	public static final OpenEditorPayload INSTANCE = new OpenEditorPayload();
	public static final Type<OpenEditorPayload> TYPE =
		new Type<>(VisualSnow.id("open_editor"));
	public static final StreamCodec<FriendlyByteBuf, OpenEditorPayload> CODEC =
		StreamCodec.unit(INSTANCE);
	
	@Override
	public Type<? extends CustomPacketPayload> type()
	{
		return TYPE;
	}
}
