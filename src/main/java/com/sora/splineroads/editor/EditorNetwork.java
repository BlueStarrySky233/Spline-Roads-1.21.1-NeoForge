package com.sora.splineroads.editor;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class EditorNetwork {
    private static final LatestPreviewWork PREVIEWS=new LatestPreviewWork();
    private static final String VERSION = "3-dev-28";
    // 1024 bounded cubic spans plus 254 authored controls and the selected section.
    static final int COMMAND_LIMIT=262_144;
    public record Command(CompoundTag data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Command> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("splineroads", "editor_command"));
        public static final StreamCodec<FriendlyByteBuf, Command> CODEC =
            StreamCodec.of((buf, m) -> buf.writeNbt(m.data), buf -> new Command(read(buf, COMMAND_LIMIT)));
        @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public record Reply(CompoundTag data) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Reply> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("splineroads", "editor_reply"));
        public static final StreamCodec<FriendlyByteBuf, Reply> CODEC =
            StreamCodec.of((buf, m) -> buf.writeNbt(m.data), buf -> new Reply(read(buf, 1_000_000)));
        @Override public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public static void register(IEventBus bus) {
        bus.addListener(EditorNetwork::registerPayloads);
    }
    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);
        registrar.playToServer(Command.TYPE, Command.CODEC, EditorNetwork::command);
        registrar.playToClient(Reply.TYPE, Reply.CODEC, EditorNetwork::reply);
    }
    private static CompoundTag read(FriendlyByteBuf buf,int limit) {
        if (buf.readableBytes() > limit) throw new IllegalArgumentException("单个路网消息过大");
        var data = buf.readNbt();
        if (data == null) throw new IllegalArgumentException("缺少路网消息");
        return data;
    }
    private static void command(Command command, IPayloadContext context) {
        var sender = context.player() instanceof ServerPlayer p ? p : null;
        var input = command.data; LatestPreviewWork.Ticket preview=null;
        if(sender!=null){
            String action=input.getString("Action");var owner=sender.getUUID();
            boolean readOnly=action.equals("cameraView")||action.equals("terrainPage")
                    ||(action.equals("draftJob")||action.equals("job"))&&java.util.Set.of("list","page").contains(input.getString("Op"));
            if(action.equals("batchPrepare")&&input.getString("Op").equals("freeRamp"))
                preview=PREVIEWS.offer(owner,input.hasUUID("DraftId")?input.getUUID("DraftId"):null);
            else if(action.equals("cancel"))PREVIEWS.cancel(owner,input.hasUUID("FreeRampDraftId")?input.getUUID("FreeRampDraftId"):null);
            else if(!readOnly)PREVIEWS.seal(owner);
        }
        var ticket=preview;
        context.enqueueWork(() -> {
            var p = context.player() instanceof ServerPlayer sp ? sp : null;
            if(p!=null){
                if(ticket==null)EditorServer.handle(p,input);
                else PREVIEWS.run(ticket,()->EditorServer.handle(p,input));
            }
        });
    }
    static void forgetPreviews(java.util.UUID owner){PREVIEWS.cancel(owner,null);}
    static void clearPreviews(){PREVIEWS.clear();}
    private static void reply(Reply reply, IPayloadContext context) {
        context.enqueueWork(() -> {
            if(net.neoforged.fml.loading.FMLEnvironment.dist==net.neoforged.api.distmarker.Dist.CLIENT)
                com.sora.splineroads.editor.client.CityEditor.receive(reply.data);
        });
    }
    public static CompoundTag message(String action) {
        var t = new CompoundTag();
        t.putString("Action",action);
        return t;
    }
    public static void send(CompoundTag t) { PacketDistributor.sendToServer(new Command(t)); }
    public static void tell(ServerPlayer player, CompoundTag t) {
        t = t.copy();
        t.putString("Dimension", player.level().dimension().location().toString());
        PreviewTransfer.send(t, packet -> PacketDistributor.sendToPlayer(player, new Reply(packet)));
    }
    private EditorNetwork() {}
}
