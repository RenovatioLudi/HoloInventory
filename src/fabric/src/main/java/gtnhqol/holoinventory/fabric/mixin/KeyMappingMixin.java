package gtnhqol.holoinventory.fabric.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import gtnhqol.holoinventory.client.HoloClient;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Up to 1.21.1 vanilla gives each key to one mapping only, so our key and another mod's on the same key must not
 * take it from each other: the other mapping keeps the table entry and ours is told too. From 26.1 on every
 * mapping of a key is told.
 */
@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin {

    @Shadow @Final private static Map<String, KeyMapping> ALL;
    @Shadow @Final private static Map<InputConstants.Key, KeyMapping> MAP;
    @Shadow private InputConstants.Key key;
    @Shadow private int clickCount;

    /** Who the game is about to tell of the press it is handling. */
    @Unique
    private static KeyMapping holoinventory$told;

    /** Hands the table entry to the other mapping that wants the key, before the game looks it up. */
    @Unique
    private static void holoinventory$yield(InputConstants.Key pressed) {
        if (HoloClient.key != null && MAP.get(pressed) == HoloClient.key) {
            for (KeyMapping other : ALL.values()) {
                if (other != HoloClient.key && ((KeyMappingMixin) (Object) other).key.equals(pressed)) {
                    MAP.put(pressed, other);
                    break;
                }
            }
        }
        holoinventory$told = MAP.get(pressed);
    }

    /** Ours, if it is on this key and the game did not tell it. */
    @Unique
    private static KeyMapping holoinventory$missed(InputConstants.Key pressed) {
        KeyMapping ours = HoloClient.key;
        if (ours == null || holoinventory$told == ours) return null;
        return ((KeyMappingMixin) (Object) ours).key.equals(pressed) ? ours : null;
    }

    @Inject(method = "click", at = @At("HEAD"))
    private static void holoinventory$beforeClick(InputConstants.Key pressed, CallbackInfo ci) {
        holoinventory$yield(pressed);
    }

    @Inject(method = "click", at = @At("TAIL"))
    private static void holoinventory$click(InputConstants.Key pressed, CallbackInfo ci) {
        KeyMapping ours = holoinventory$missed(pressed);
        if (ours != null) ((KeyMappingMixin) (Object) ours).clickCount++;
    }

    @Inject(method = "set", at = @At("HEAD"))
    private static void holoinventory$beforeSet(InputConstants.Key changed, boolean down, CallbackInfo ci) {
        holoinventory$yield(changed);
    }

    @Inject(method = "set", at = @At("TAIL"))
    private static void holoinventory$set(InputConstants.Key changed, boolean down, CallbackInfo ci) {
        KeyMapping ours = holoinventory$missed(changed);
        if (ours != null) ours.setDown(down);
    }
}
