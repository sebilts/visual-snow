package hu.visualsnow.net;

import hu.visualsnow.VisualSnow;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Kliens -> szerver: a játékos megnyomta a szerkesztő gombját. */
public record RequestEditorPayload() implements CustomPacketPayload
{
	public static final RequestEditorPayload INSTANCE =
		new RequestEditorPayload();
	public static final Type<RequestEditorPayload> TYPE =
		new Type<>(VisualSnow.id("request_editor"));
	public static final StreamCodec<FriendlyByteBuf, RequestEditorPayload> CODEC =
		StreamCodec.unit(INSTANCE);
	
	@Override
	public Type<? extends CustomPacketPayload> type()
	{
		return TYPE;
	}
}
