package dev.capsulearena.api;
import java.util.concurrent.CopyOnWriteArrayList;

/** Client-side modal handlers. Stop at the first consumed key. */
public final class CombatInput {
    private CombatInput() {}
    @FunctionalInterface public interface Key { boolean accept(int key,int scan,int action); }
    private static final CopyOnWriteArrayList<Key> handlers = new CopyOnWriteArrayList<>();
    public static void register(Key handler) { handlers.addIfAbsent(java.util.Objects.requireNonNull(handler)); }
    public static boolean intercept(int key,int scan,int action) {
        for(var h:handlers) if(h.accept(key,scan,action)) return true;
        return false;
    }
}
