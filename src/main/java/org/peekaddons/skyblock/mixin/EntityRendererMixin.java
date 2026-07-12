package org.peekaddons.skyblock.mixin;

import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import org.peekaddons.skyblock.client.data.Nicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Redecorates in-world name tags through {@link Nicks}: when the tag a renderer is about to show contains
 * a nicks.json name, the decorated version is spliced over it (any prefix/suffix around the name stays).
 *
 * <p>Targets the base {@code EntityRenderer#getNameTag} — every entity renderer inherits it un-overridden
 * (including {@code AvatarRenderer}, the player renderer), and its result is what
 * {@code extractRenderState} stores as the render state's {@code nameTag}. Hooking the base also catches
 * Hypixel's stand-in name tags: in dungeons the visible "name" is often an armor stand whose custom name
 * carries the player's name inside rank/class decorations.
 */
@Mixin(EntityRenderer.class)
public class EntityRendererMixin {

    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void peekaddons$decorateNameTag(Entity entity, CallbackInfoReturnable<Component> cir) {
        Component tag = cir.getReturnValue();
        if (tag == null) {
            return;
        }
        Component decorated = Nicks.apply(tag);
        if (decorated != tag) {
            cir.setReturnValue(decorated);
        }
    }
}
