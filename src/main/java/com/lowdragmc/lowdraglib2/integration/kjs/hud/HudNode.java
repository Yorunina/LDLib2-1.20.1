package com.lowdragmc.lowdraglib2.integration.kjs.hud;

import com.lowdragmc.lowdraglib2.gui.texture.ItemStackTexture;
import com.lowdragmc.lowdraglib2.gui.texture.SpriteTexture;
import com.lowdragmc.lowdraglib2.gui.texture.TextTexture;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.Map;

public final class HudNode {
    private final UIElement element = new UIElement();
    private final Map<String, HudNode> nodes;
    private TextTexture label;
    private ItemStackTexture icon;
    private String lastTexture;
    private boolean right, bottom;
    private int width, height;

    private HudNode(Map<String, HudNode> nodes) {
        this.nodes = nodes;
        element.setAllowHitTest(false);
        element.setOverflowVisible(true);
    }

    static HudNode root(Map<String, HudNode> nodes) {
        var root = new HudNode(nodes);
        root.element.getLayout().widthPercent(100).heightPercent(100);
        return root;
    }

    public UIElement raw() { return element; }

    public HudNode panel(String id) {
        var child = new HudNode(nodes);
        if (nodes.putIfAbsent(id, child) != null) throw new IllegalArgumentException("Duplicate HUD node " + id);
        child.element.setId(id);
        child.element.lss("position", "absolute");
        element.addChild(child.element);
        return child;
    }

    public HudNode image(String id) { return panel(id); }
    public HudNode progress(String id) { return panel(id); }

    public HudNode item(String id) {
        var child = panel(id);
        child.icon = new ItemStackTexture(ItemStack.EMPTY);
        child.element.getStyle().background(child.icon);
        return child.visible(false);
    }

    public HudNode text(String id) {
        var child = panel(id);
        child.label = TextTexture.raw("").setWidth(0).setColor(-1);
        child.element.getStyle().background(child.label).zIndex(10);
        return child.visible(false);
    }

    public HudNode align(String align) {
        label.setType(switch (align) {
            case "right" -> TextTexture.TextType.RIGHT;
            case "left" -> TextTexture.TextType.LEFT;
            case "center" -> TextTexture.TextType.NORMAL;
            default -> throw new IllegalArgumentException(align);
        });
        return this;
    }

    public HudNode shadow(boolean enabled) { label.setDropShadow(enabled); return this; }
    public HudNode color(String hex) {
        var value = hex.startsWith("#") ? hex.substring(1) : hex;
        if (value.length() != 6 && value.length() != 8) throw new IllegalArgumentException(hex);
        label.setColor(Integer.parseUnsignedInt(value.length() == 6 ? "ff" + value : value, 16));
        return this;
    }

    public HudNode anchor(String corner) {
        switch (corner) {
            case "top_left", "top_right", "bottom_left", "bottom_right" -> {
                bottom = corner.startsWith("bottom");
                right = corner.endsWith("right");
            }
            default -> throw new IllegalArgumentException(corner);
        }
        return this;
    }

    public HudNode pos(int x, int y) {
        var layout = element.getLayout();
        if (right) layout.right(x); else layout.left(x);
        if (bottom) layout.bottom(y); else layout.top(y);
        return this;
    }

    public HudNode size(int w, int h) {
        width = w;
        height = h;
        element.getLayout().width(w).height(h);
        return this;
    }

    public HudNode fill(double fraction, boolean vertical) {
        double value = Math.max(0, Math.min(1, fraction));
        if (vertical) element.getLayout().height(Math.max(1, Math.round(height * value)));
        else element.getLayout().width(Math.max(1, Math.round(width * value)));
        return visible(value > 0);
    }

    public HudNode texture(String path) {
        if (!path.equals(lastTexture)) {
            element.getStyle().background(SpriteTexture.of(path));
            lastTexture = path;
        }
        return this;
    }

    public HudNode visible(boolean value) { element.setVisible(value); return this; }
    public HudNode opacity(float value) { element.getStyle().opacity(value); return this; }

    public boolean showItem(String itemId) {
        var key = itemId == null ? null : ResourceLocation.tryParse(itemId);
        var stack = key == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(key));
        icon.setItems(stack);
        visible(!stack.isEmpty());
        return !stack.isEmpty();
    }

    public void showText(String value) {
        label.setRawText(value == null ? "" : value);
        visible(value != null && !value.isEmpty());
    }
}
