## v2.3.8
* Fixed dragging EMI favourites onto LDLib2 UIs
* Backported changes from upstream v2.2.53
  * Added `ModularUI#screenBackground(ScreenBackground)` to draw one of vanilla's backgrounds behind a UI (`DIMMED`, `BLURRED`) or none (`NONE`), for menu screens and plain ones
  * Added custom menu and screen classes for container UIs: override `createUIMenu` and `getUIScreenFactory` of `BlockUI`, `HeldItemUI` or `IContainerUIHolder`
  * Added a simulated network delay to UI tests (`ScenarioBuilder#networkDelay`)
  * Improved hovering in large UIs: only the elements a rule selects by the hover are matched against the stylesheets again, instead of the whole UI
  * Improved saving and loading persisted objects: what a class saves is looked up once, and nested objects are no longer encoded one more time per level
  * Fixed graph variables not being draggable from the blackboard, or within it, while the graph is docked in an editor (since v2.2.51), and ones dropped onto a port not being wired to it
  * Fixed the collapse arrow of graph nodes being cut off by themes
  * Fixed resources referenced by their location, such as the template of a HUD, not being read from the game folder, and the empty UIs shown in their place crashing the game by sharing one root element
  * Fixed LSS selectors: every combinator after a `>` meaning child, and states without a base selector, such as `:not(:disabled)`, matching nothing
  * Fixed a stylesheet added again leaving old values behind, a style listener that keeps changing styles freezing the game, and removed elements staying in memory until the menu closes
  * Fixed elements not being found by their id after their state is restored
  * Fixed loading enum fields from several threads at once hanging the game
  * Fixed the defines of a shader that failed to compile leaking into the next one, and its holder closing the base shader twice
  * Fixed the EMI recipe screen mixin loading on dedicated servers (thanks @QiuYe-QAQ)
## v2.3.7
* Fixed emissive faces of custom models being darkened by ambient occlusion, and quads rebuilt by LDLib2 ignoring their model's ambient occlusion setting
* Fixed a JVM crash from a scene renderer freeing its buffer twice (seen with ModernFix), and slow copying of large block sets in `WorldSceneRenderer`
* Backported changes from upstream v2.2.52
  * Added JOML double vectors (`Vector2d`, `Vector3d`, `Vector4d`) to synced and persisted fields, configurators and graph ports, with codecs in `LDLibExtraCodecs`
  * Added `GraphModel#adaptConstantValue` to convert a port's value when its type changes to one the value no longer fits; by default such a port resets to its default
  * Added `TypeHandleHelpers.setCustomCodec`, a codec every constant of a type persists with, so constant nodes and variables keep values outside the class the type resolves to
  * Fixed graph ports falling out of step with a node definition that changes their type, codec, default or serialization (from an option or a newer version of the node): retyped ports losing their settings or misreading their saved value on load, and values saved before a port had a codec failing to load and costing the port its wires
  * Fixed loaded ports losing their wires over a stale or unreadable saved default; a port's default is now always its definition's, and a saved value the port's codec rejects resets it to that default
  * Fixed nested objects in the scene editor being ticked, drawn and sent mouse events once more for every ancestor
  * Fixed parallel UI test runs sharing the OS clipboard, reading each other's copies and overwriting the user's
