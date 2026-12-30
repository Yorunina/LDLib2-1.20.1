package com.lowdragmc.lowdraglib2.integration.kjs.hud;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class HudStateTest {
    @Test void reloadRestoresLatestOnlyAndLogoutForgets() {
        var state = new HudState();
        state.save("a", "old");
        state.save("a", "new");
        state.save("b", "other");
        state.remove("b");
        assertNull(state.read("b"));
        assertEquals("new", state.read("a"));
        state.logout();
        assertNull(state.read("a"));
    }
}
