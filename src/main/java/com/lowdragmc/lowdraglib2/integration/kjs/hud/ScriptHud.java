package com.lowdragmc.lowdraglib2.integration.kjs.hud;

import com.lowdragmc.lowdraglib2.LDLib2;
import com.lowdragmc.lowdraglib2.gui.hud.ModularHudLayer;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UI;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.rhino.NativeJSON;
import dev.latvian.mods.rhino.json.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class ScriptHud implements ModularHudLayer {
    private static final Map<String, ScriptHud> layers = new LinkedHashMap<>();
    private static final HudState state = new HudState();

    public static void register(RegisterGuiOverlaysEvent event) {
        event.registerAboveAll("script_hud", (gui, graphics, partial, width, height) -> {
            var mc = Minecraft.getInstance();
            if (mc.player == null || mc.options.hideGui || mc.screen != null) return;
            for (var hud : List.copyOf(layers.values())) {
                if (hud.ui == null || !hud.shown) continue;
                try {
                    hud.resize(width, height);
                    if (hud.shown) hud.render(gui, graphics, partial, width, height);
                } catch (RuntimeException ex) {
                    hud.fail(ex);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent tick) -> {
            if (tick.phase != TickEvent.Phase.END || Minecraft.getInstance().player == null) return;
            for (var hud : List.copyOf(layers.values())) {
                try {
                    if (hud.ui == null) hud.restore();
                    if (hud.ui != null && hud.tick != null) hud.tick.accept(hud);
                } catch (Exception ex) {
                    hud.fail(ex);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            state.logout();
            List.copyOf(layers.values()).forEach(ScriptHud::release);
        });
    }

    public static Api bind() {
        var previous = List.copyOf(layers.values());
        layers.clear();
        previous.forEach(ScriptHud::release);
        return new Api();
    }

    public static final class Api {
        public ScriptHud create(String id) {
            if (id.isBlank()) throw new IllegalArgumentException("Expected HUD id");
            var hud = new ScriptHud(id);
            var old = layers.put(id, hud);
            if (old != null) old.release();
            return hud;
        }
    }

    public interface Update { void apply(ScriptHud view, Object model, boolean restored); }
    public interface Resize { void apply(ScriptHud view, int width, int height); }

    private final String id;
    private final Map<String, HudNode> nodes = new LinkedHashMap<>();
    private Consumer<HudNode> builder;
    private Consumer<ScriptHud> tick;
    private Resize layout;
    private Update painter;
    private ModularUI ui;
    private int width, height;
    private boolean shown;

    private ScriptHud(String id) { this.id = id; }

    public void build(Consumer<HudNode> callback) { builder = callback; }
    public void onUpdate(Update callback) { painter = callback; }
    public void onResize(Resize callback) { layout = callback; }
    public void onTick(Consumer<ScriptHud> callback) { tick = callback; }
    public void visible(boolean value) { shown = value; }
    public boolean shown() { return shown; }
    public HudNode node(String key) {
        var node = nodes.get(key);
        if (node == null) throw new IllegalArgumentException(id + ": missing node " + key);
        return node;
    }

    public void update(Object model) {
        if (layers.get(id) != this) return;
        var manager = ScriptType.CLIENT.manager.get();
        var json = NativeJSON.stringify(model, null, null, manager.context);
        try {
            paint(model, false);
            if (layers.get(id) == this) state.save(id, json);
        } catch (RuntimeException ex) {
            fail(ex);
        }
    }

    private void restore() throws JsonParser.ParseException {
        var json = state.read(id);
        if (json == null || layers.get(id) != this) return;
        var manager = ScriptType.CLIENT.manager.get();
        paint(new JsonParser(manager.topLevelScope).parseValue(manager.context, json), true);
    }

    private void paint(Object model, boolean restored) {
        if (ui == null) {
            var root = HudNode.root(nodes);
            builder.accept(root);
            ui = new ModularUI(UI.of(root.raw()));
            var win = Minecraft.getInstance().getWindow();
            resize(win.getGuiScaledWidth(), win.getGuiScaledHeight());
        }
        painter.apply(this, model, restored);
    }

    private void resize(int w, int h) {
        if (width == w && height == h) return;
        width = w;
        height = h;
        if (layout != null) layout.apply(this, w, h);
    }

    @Override public ModularUI getModularUI() { return ui; }

    public void remove() {
        if (!layers.remove(id, this)) return;
        state.remove(id);
        release();
    }

    private void fail(Exception ex) {
        LDLib2.LOGGER.error("Failed to update script HUD {}", id, ex);
        remove();
    }

    private void release() {
        shown = false;
        width = height = 0;
        nodes.clear();
        var old = ui;
        ui = null;
        if (old != null) {
            try {
                old.onRemoved();
            } catch (RuntimeException ex) {
                LDLib2.LOGGER.error("Failed to dispose script HUD {}", id, ex);
            }
        }
    }
}
