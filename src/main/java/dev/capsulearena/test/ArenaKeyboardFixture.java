package dev.capsulearena.test;
import net.minecraft.client.Minecraft;
import dev.capsulearena.client.ClientSetup;
import dev.capsulearena.client.camera.SourceKeyboardTestAccess;
import org.lwjgl.glfw.GLFW;
/** Actual keyPress callback, including source edge hook and vanilla key mapping. */
public final class ArenaKeyboardFixture {
    private ArenaKeyboardFixture() {}
    public static void key(int key,int action) {
        var mc=Minecraft.getInstance();
        ((SourceKeyboardTestAccess)(Object)mc.keyboardHandler).capsulearena$dispatchKey(mc.getWindow().getWindow(),key,0,action,0);
    }
    /** Check the actual controls list, including old options.txt overrides. */
    static void assertNoMenuShortcuts() {
        for (var binding : Minecraft.getInstance().options.keyMappings) {
            if (binding.getName().equals("key.capsulearena.hangar") || binding.getName().equals("key.capsulearena.room"))
                throw new IllegalStateException("retired menu mapping registered: " + binding.getName());
        }
    }
    public static void scope(boolean down) {key(ClientSetup.SNIPER_SCOPE_KEY.getKey().getValue(),down?GLFW.GLFW_PRESS:GLFW.GLFW_RELEASE);}
    public static void tapScope() {scope(true);scope(false);}
    public static void tapSlot(int slot) {
        int key=Minecraft.getInstance().options.keyHotbarSlots[slot].getKey().getValue();
        key(key,GLFW.GLFW_PRESS);key(key,GLFW.GLFW_RELEASE);
    }
}
