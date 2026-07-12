package org.peekaddons.skyblock.mixin;

import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import org.peekaddons.skyblock.client.data.Nicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Redecorates tab-list entries through {@link Nicks}: {@code getNameForDisplay} is the one place the tab
 * list turns a {@link PlayerInfo} into the line it draws (the server-set display name when there is one,
 * else the profile name), so a nicks.json name inside it — with whatever rank prefix Hypixel added — gets
 * its decorated version spliced in.
 */
@Mixin(PlayerTabOverlay.class)
public class PlayerTabOverlayMixin {

    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void peekaddons$decorateTabName(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        Component name = cir.getReturnValue();
        if (name == null) {
            return;
        }
        Component decorated = Nicks.apply(name);
        if (decorated != name) {
            cir.setReturnValue(decorated);
        }
    }
}
