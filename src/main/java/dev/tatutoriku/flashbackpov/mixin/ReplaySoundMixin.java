package dev.tatutoriku.flashbackpov.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.moulberry.flashback.playback.ReplayServer;
import com.moulberry.flashback.state.EditorState;
import dev.tatutoriku.flashbackpov.PovKeyframe;
import dev.tatutoriku.flashbackpov.PovTimeline;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.tatutoriku.flashbackpov.PovPlatform;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.UUID;

/** Flashback filters positional sounds on its replay server before the client can hear them. */
@Mixin(targets="com.moulberry.flashback.playback.ReplayServer$1", remap=false)
abstract class ReplaySoundMixin {
    // Mojang and intermediary names for PlayerList.broadcast in 1.21.1.
    @ModifyExpressionValue(method={"broadcast","method_14605"}, at=@At(value="FIELD",
            target="Lcom/moulberry/flashback/state/EditorState;audioSourceEntity:Ljava/util/UUID;"))
    private UUID pov$listener(UUID explicit, @Local(argsOnly=true) Packet<?> packet,
                              @Local(argsOnly=true) ResourceKey<Level> dimension, @Local EditorState state) {
        if (!(packet instanceof ClientboundSoundPacket || packet instanceof ClientboundSoundEntityPacket)
                || explicit!=null || !(((PlayerList)(Object)this).getServer() instanceof ReplayServer server))
            return explicit;
        // Use the server tick, not the last rendered frame. Leave the actual editor setting untouched.
        UUID listener=PovTimeline.soundSource(state,server.getReplayTick());
        if (!PovKeyframe.SELF.equals(listener)) return listener;
        var level=server.getLevel(dimension);
        var player=level==null ? null : level.getEntity(server.getLocalPlayerId());
        return player==null ? null : player.getUUID();
    }

    @WrapOperation(method={"broadcast","method_14605"},at=@At(value="INVOKE",remap=true,
            target="Lnet/minecraft/server/network/ServerGamePacketListenerImpl;send(Lnet/minecraft/network/protocol/Packet;)V"))
    private void pov$send(ServerGamePacketListenerImpl connection, Packet<?> packet, Operation<Void> original,
                          @Local UUID listener, @Local EditorState state) {
        // The client drops entity sounds for untracked sources. Only in that case use the
        // source's position at emission. Keep the seed, category and vanilla attenuation.
        if (packet instanceof ClientboundSoundEntityPacket sound && listener!=null && state.audioSourceEntity==null) {
            var entity=connection.player.level().getEntity(sound.getId());
            if (entity!=null && !PovPlatform.isTracking(entity,connection.player)) {
                packet=new ClientboundSoundPacket(sound.getSound(),sound.getSource(),entity.getX(),entity.getY(),
                        entity.getZ(),sound.getVolume(),sound.getPitch(),sound.getSeed());
            }
        }
        original.call(connection,packet);
    }
}
