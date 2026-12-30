package com.lowdragmc.lowdraglib2.integration.kjs.hud;

import java.util.HashMap;
import java.util.Map;

final class HudState {
    private final Map<String, String> snapshots = new HashMap<>();

    void save(String id, String json) {
        snapshots.put(id, json);
    }

    String read(String id) {
        return snapshots.get(id);
    }

    void remove(String id) {
        snapshots.remove(id);
    }

    void logout() {
        snapshots.clear();
    }
}
