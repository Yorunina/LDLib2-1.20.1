package com.lowdragmc.lowdraglib2.gui.ui.style;

import com.google.common.collect.Sets;
import com.lowdragmc.lowdraglib2.gui.ui.ModularUI;
import com.lowdragmc.lowdraglib2.gui.ui.UIElement;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import lombok.Getter;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;

public final class StyleEngine {
    public static final int SHEET_RULE_ORDER = 1 << 30;

    public final ModularUI modularUI;
    public final List<Stylesheet> globalSheets = new CopyOnWriteArrayList<>();

    // runtime
    private final Set<UIElement> dirtyElements = ConcurrentHashMap.newKeySet();
    // dirty along with their descendants, which are only collected in calculateStyle: until then the tree may change
    private final Set<UIElement> dirtySubtrees = ConcurrentHashMap.newKeySet();
    // what each registered element was selected by when it last changed
    private final Map<UIElement, ClassId> elementClassIds = new ConcurrentHashMap<>();
    private final Set<UIElement> localStylesheetOwners = ConcurrentHashMap.newKeySet();
    // edits of a sheet up to this revision are matched, or will be by the next calculateStyle
    private int stylesheetRevision = Stylesheet.REVISIONS.get();
    private final Set<StyleBag> queue = ConcurrentHashMap.newKeySet();
    private int styleEpoch = 0;
    @Getter
    private final Map<UIElement, Map<Stylesheet, List<StyleRule>>> elementStyleRules = new ConcurrentHashMap<>();

    public StyleEngine(ModularUI modularUI) {
        this.modularUI = modularUI;
        StylesheetManager.INSTANCE.registerEngine(this);
    }

    /** Called when the owning ModularUI is closed/disposed. */
    public void dispose() {
        StylesheetManager.INSTANCE.unregisterEngine(this);
    }

    /**
     * Schedule all registered elements for style re-matching.
     * Called after a resource pack reload so elements pick up updated stylesheet rules.
     */
    public void scheduleFullReload() {
        stylesheetRevision = Stylesheet.REVISIONS.get();
        dirtyElements.addAll(modularUI.getAllElements());
    }

    private boolean anyStylesheet(Predicate<Stylesheet> predicate) {
        for (var sheet : globalSheets) {
            if (predicate.test(sheet)) return true;
        }
        for (var owner : localStylesheetOwners) {
            for (var sheet : owner.getLocalStylesheets()) {
                if (predicate.test(sheet)) return true;
            }
        }
        return false;
    }

    public void addStylesheets(Stylesheet... stylesheets) {
        addStylesheets(Arrays.asList(stylesheets));
    }

    public void addStylesheets(List<Stylesheet> stylesheets) {
        if (stylesheets.isEmpty()) return;
        globalSheets.addAll(stylesheets);
        modularUI.getAllElements().forEach(this::applyStyleRules);
    }

    public void addStylesheet(Stylesheet stylesheet) {
        globalSheets.add(stylesheet);
        modularUI.getAllElements().forEach(this::applyStyleRules);
    }

    public void removeStylesheet(Stylesheet sheet) {
        globalSheets.remove(sheet);
        for (var element : List.copyOf(elementStyleRules.keySet())) {
            var rulesMap = elementStyleRules.get(element);
            if (rulesMap != null && rulesMap.containsKey(sheet)) {
                applyStyleRules(element);
            }
        }
    }

    public void clearAllStylesheets() {
        globalSheets.clear();
        List.copyOf(elementStyleRules.keySet()).forEach(this::applyStyleRules);
    }

    public void enqueue(StyleBag bag) {
        queue.add(bag);
    }

    public boolean inQueue(StyleBag bag) {
        return queue.contains(bag);
    }

    public boolean requireCalculate() {
        return !queue.isEmpty() || !dirtyElements.isEmpty() || !dirtySubtrees.isEmpty();
    }

    public void remove(StyleBag bag) {
        queue.remove(bag);
    }

    public void calculateStyle() {
        dirtySubtrees.forEach(this::addDirtySubtree);
        dirtySubtrees.clear();
        // a style listener may change the classes of any element while these are matched
        var elements = new ArrayList<>(dirtyElements);
        dirtyElements.clear();
        elements.forEach(this::updateElementStyle);

        if (queue.isEmpty()) return;
        styleEpoch++;
        var bags = new ArrayList<>(queue);
        queue.clear();
        for (StyleBag bag : bags) {
            bag.compute(styleEpoch);
        }
    }

    public void onElementRegister(UIElement element) {
        enqueue(element.getStyleBag());
        elementClassIds.put(element, ClassId.of(element));
        if (!element.getLocalStylesheets().isEmpty()) {
            localStylesheetOwners.add(element);
        }
        applyStyleRules(element);
    }

    /**
     * Add a local stylesheet scoped to the given owner element's subtree.
     * The stylesheet will only be applied to the owner and its descendants.
     */
    public void addLocalStylesheet(UIElement owner, Stylesheet stylesheet) {
        localStylesheetOwners.add(owner);
        forEachRegisteredDescendantAndSelf(owner, this::applyStyleRules);
    }

    /**
     * Remove a local stylesheet that was scoped to the given owner element's subtree.
     */
    public void removeLocalStylesheet(UIElement owner, Stylesheet stylesheet) {
        forEachRegisteredDescendantAndSelf(owner, this::applyStyleRules);
        if (owner.getLocalStylesheets().isEmpty()) {
            localStylesheetOwners.remove(owner);
        }
    }

    private void forEachRegisteredDescendantAndSelf(UIElement root, Consumer<UIElement> action) {
        if (root.getModularUI() == modularUI) {
            action.accept(root);
            for (var child : root.getSafeChildren()) {
                forEachRegisteredDescendantAndSelf(child, action);
            }
        }
    }

    public void onElementUnregister(UIElement element) {
        if (elementStyleRules.containsKey(element)) {
            element.setStylesheetRules(List.of());
            elementStyleRules.remove(element);
        }
        elementClassIds.remove(element);
        localStylesheetOwners.remove(element);
        // last: removing the rules queues the bag again, and on a server nothing ever empties these
        remove(element.getStyleBag());
        dirtyElements.remove(element);
        dirtySubtrees.remove(element);
    }

    public void scheduleReloadElementStyles(UIElement element) {
        dirtySubtrees.add(element);
    }

    private void addDirtySubtree(UIElement element) {
        dirtyElements.add(element);
        for (var child : element.getChildren()) {
            // one scheduled itself is walked on its own
            if (!dirtySubtrees.contains(child)) {
                addDirtySubtree(child);
            }
        }
    }

    /**
     * Schedule an element whose classes or id changed for style re-matching. Its descendants are only
     * re-matched when a rule selects them by that change, as {@code .row:hover .icon} does.
     */
    public void onElementClassIdChanged(UIElement element) {
        // editing a sheet in place does not tell the engine, so its rules are picked up by the next change
        if (anyStylesheet(sheet -> sheet.revision > stylesheetRevision)) {
            scheduleFullReload();
        }
        var classId = ClassId.of(element);
        var previous = elementClassIds.replace(element, classId);
        if (previous == null) {
            scheduleReloadElementStyles(element);
            return;
        }
        var changed = classId.changedFrom(previous);
        if (anyStylesheet(sheet -> sheet.mayAffectDescendants(element, changed))) {
            scheduleReloadElementStyles(element);
        } else {
            dirtyElements.add(element);
        }
    }

    private void updateElementStyle(UIElement element) {
        if (element.getModularUI() != modularUI) return;
        applyStyleRules(element);
    }

    private void applyStyleRules(UIElement element) {
        var newRulesMap = new LinkedHashMap<Stylesheet, List<StyleRule>>();
        for (var stylesheet : globalSheets) {
            matchStylesheet(element, stylesheet, newRulesMap);
        }
        var ancestors = new ArrayList<UIElement>();
        for (var ancestor = element; ancestor != null; ancestor = ancestor.getParent()) {
            ancestors.add(ancestor);
        }
        for (int i = ancestors.size() - 1; i >= 0; i--) {
            for (var sheet : ancestors.get(i).getLocalStylesheets()) {
                matchStylesheet(element, sheet, newRulesMap);
            }
        }

        var oldRulesMap = elementStyleRules.getOrDefault(element, Map.of());
        var oldSheetRules = flatten(oldRulesMap, StyleOrigin.STYLESHEET);
        var oldUserRules = flatten(oldRulesMap, StyleOrigin.USER);
        var newSheetRules = flatten(newRulesMap, StyleOrigin.STYLESHEET);
        var newUserRules = flatten(newRulesMap, StyleOrigin.USER);
        if (oldSheetRules.equals(newSheetRules) && oldUserRules.equals(newUserRules)) return;

        if (newRulesMap.isEmpty()) {
            elementStyleRules.remove(element);
        } else {
            elementStyleRules.put(element, Collections.unmodifiableMap(newRulesMap));
        }
        element.setStylesheetRules(newSheetRules, StyleOrigin.STYLESHEET);
        element.setStylesheetRules(newUserRules, StyleOrigin.USER);
        enqueue(element.getStyleBag());
    }

    private static void matchStylesheet(UIElement element, Stylesheet sheet,
                                        Map<Stylesheet, List<StyleRule>> rulesMap) {
        rulesMap.remove(sheet);
        var rules = sheet.calculateValues(element);
        if (!rules.isEmpty()) {
            rulesMap.put(sheet, rules);
        }
    }

    private static List<StyleRule> flatten(Map<Stylesheet, List<StyleRule>> rulesMap, StyleOrigin origin) {
        var rules = new ArrayList<StyleRule>();
        rulesMap.forEach((sheet, sheetRules) -> {
            if (sheet.getOrigin() == origin) {
                rules.addAll(sheetRules);
            }
        });
        return rules;
    }

    private record ClassId(Set<String> classes, String id) {
        static ClassId of(UIElement element) {
            return new ClassId(new ObjectArraySet<>(element.getClasses()), element.getId());
        }

        Set<String> changedFrom(ClassId previous) {
            var names = new HashSet<>(Sets.symmetricDifference(classes, previous.classes));
            if (!Objects.equals(id, previous.id)) {
                names.add(id);
                names.add(previous.id);
            }
            return names;
        }
    }
}
