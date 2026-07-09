package org.peekaddons.skyblock.mixin;

import com.mojang.authlib.SignatureState;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.yggdrasil.YggdrasilMinecraftSessionService;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Base64;

/**
 * Silences the skin-signature log spam authlib/vanilla produce on Hypixel. Hypixel fills tab-list / party
 * profiles with custom player-head skins whose {@code textures} property carries the legacy string
 * {@code SKULL_ITEM:3} where a real base64 Mojang signature belongs. Two log lines result per head:
 * <ul>
 *   <li>authlib base64-decodes that signature to verify it, throws {@link IllegalArgumentException}, and
 *       logs it at ERROR ("Malformed signature encoding on property ...");</li>
 *   <li>the signature state comes back {@code INVALID}, so vanilla's {@code SkinManager} logs a WARN
 *       ("Profile contained invalid signature for textures property ...").</li>
 * </ul>
 *
 * <p>Both stem from a signature that is not even valid base64. We intercept
 * {@code getPropertySignatureState} and, only for that malformed-encoding case, return {@link
 * SignatureState#UNSIGNED} — the honest classification (there is no real signature) — before the decode is
 * attempted. That skips the ERROR (no decode) and the WARN (state is no longer {@code INVALID}) in one
 * shot. A genuinely base64 signature that fails RSA verification still falls through to the normal path
 * and returns {@code INVALID}, so real tampering is still surfaced.
 *
 * <p>Targets the authlib library class directly, so {@code remap = false} on both the mixin and injector.
 */
@Mixin(value = YggdrasilMinecraftSessionService.class, remap = false)
public class YggdrasilSessionServiceMixin {

    @Inject(method = "getPropertySignatureState", at = @At("HEAD"), cancellable = true, remap = false)
    private void peekaddons$treatMalformedSignatureAsUnsigned(Property property,
                                                              CallbackInfoReturnable<SignatureState> cir) {
        String signature = property.signature();
        if (signature != null && !isValidBase64(signature)) {
            cir.setReturnValue(SignatureState.UNSIGNED);
        }
    }

    private static boolean isValidBase64(String s) {
        try {
            Base64.getDecoder().decode(s);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
