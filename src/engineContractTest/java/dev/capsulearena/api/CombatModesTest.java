package dev.capsulearena.api;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class CombatModesTest {
    @Test void registrationsAreNamespacedAtomicAndReadOnly() {
        var id = ResourceLocation.fromNamespaceAndPath("example_arena","mode_"+UUID.randomUUID());
        var samePath = ResourceLocation.fromNamespaceAndPath("other_author",id.getPath());
        var initial = CombatModes.ids();
        CombatModes.register(id,(level,seconds,count)->{throw new AssertionError("lazy factory");},p->false);
        assertTrue(CombatModes.ids().contains(id));
        assertFalse(initial.contains(id));
        assertThrows(UnsupportedOperationException.class,()->CombatModes.ids().remove(id));
        assertThrows(IllegalStateException.class,()->CombatModes.register(id,(l,d,n)->null,p->false));
        assertThrows(IllegalArgumentException.class,()->CombatModes.create(samePath,null,1,1));
        assertThrows(NullPointerException.class,()->CombatModes.register(samePath,null,p->false));
        assertFalse(CombatModes.ids().contains(samePath));
        CombatModes.register(samePath,(l,d,n)->null,p->false);
        assertTrue(CombatModes.ids().containsAll(java.util.List.of(id,samePath)));
    }
}
