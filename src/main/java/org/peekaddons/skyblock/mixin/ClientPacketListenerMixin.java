package org.peekaddons.skyblock.mixin;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;

import org.peekaddons.skyblock.client.dungeon.Countdowns;
import org.peekaddons.skyblock.client.dungeon.TickTimers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Drives the {@link TickTimers} and {@link Countdowns} countdowns off the server's clock. The server batches
 * each tick's entity updates into one {@link ClientboundBundlePacket}, so a bundle arrives once per server
 * tick during a fight — making it a reliable per-server-tick signal that stays in lockstep even when the
 * server's TPS dips.
 */
@Mixin(ClientPacketListener.class)
public class ClientPacketListenerMixin {

    @Inject(method = "handleBundlePacket", at = @At("TAIL"))
    private void peekaddons$onServerTick(ClientboundBundlePacket packet, CallbackInfo ci) {
        TickTimers.onServerTick();
        Countdowns.onServerTick();
    }
}
