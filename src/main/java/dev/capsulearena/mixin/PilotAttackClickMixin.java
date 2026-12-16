package dev.capsulearena.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import dev.capsulearena.client.ClientSetup;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserve the render view on the mapped press before the next client tick. */
@Mixin(KeyMapping.class)
abstract class PilotAttackClickMixin {
    @Inject(method = "click", at = @At("HEAD"))
    private static void capsulearena$saveAttackView(InputConstants.Key key, CallbackInfo ci) {
        ClientSetup.onMappedAttackClick(key);
    }
}
