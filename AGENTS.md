# Display Model Editor

## Sources and workflow

- `prompt.md` is the authoritative requirements document. This file is the living, unified requirements pool; update it whenever requirements are added, removed, or changed.
- Linear’s **display-model-creator** organization tracks remaining work and progress through phase projects. Requirements do not need phase-based sections here.
- Use Kotlin and Rebar; do not add a Pylon dependency.
- Keep implementation simple and documentation minimal, using KDocs only where useful.
- List anything requiring in-game verification and do not mark that item complete until it is tested.
- After each work item, audit the whole codebase against the unified requirements pool.

## Working agreement

Before implementation, record assumptions and ask about anything unclear or contradictory. For every new change, consider:

- What assumptions or decisions are being made, and do they need user input?
- Does this code need to exist?
- Is equivalent logic already present?
- What is the minimum code needed?
- What is the minimum verification needed?

Extract logic that does not require a server into testable units and write server-independent tests where appropriate. Re-run requirement verification after each completed work item.

## Unified requirements pool

### Editor and tools

- Provide an admin-only in-game display model editor with a display model creator block and entity-holder persistence.
- Provide create, material edit, text edit, translate, scale, rotate, grid, label, brightness, glow color, billboard, and delete tools.
- Preserve display ownership, clean up temporary displays and player sessions, and support export/import of models.
- Keep tool lore and UI text translated and consistent with Rebar/Pylon style.
- Creator block GUI, material selection, display previews, placement against blocks/displays, selection/tunneling, and cleanup must work.
- Support external displays, smooth rotation, admin creative-category behavior, labels, model info, text background, brightness, glow color, billboard controls, and action-bar feedback.

### Transformations and grids

- Translation, scaling, rotation, interpolation, grid snapping, and transform gizmos must work in local and global modes.
- Local grid, scaling, and translation are display-relative; global grid, scaling, and translation use a fixed global grid.
- Scaling uses the cursor's absolute position on its axis, without size-dependent delta falloff or a delta from the initial block scale. Scaling rebases preserve the original drag frame, scale baseline, and cursor reference to prevent cumulative scale growth.
- Grid crosses are removed; grid snapping remains available. Grid size persists per player across restarts, while grid remains disabled by default on startup. The grid menu includes a Custom option with anvil validation for any finite positive size; custom sizes persist like presets.
- Local rotation points align to cardinal directions, including correct major points.
- Local translation respects the grid; global translation snaps to a fixed global grid, not one relative to the starting point.
- Left-clicking Translate, Rotate, or Scale while actively dragging discards only the current transformation, preserving earlier axes; left-click after finishing does not revert it.
- Global/local switching retains the current display selection.

### Presentation and interaction

- Material selection must not leave the Rebar guide on Search materials.
- Grid menu has Clear, light-gray options, and lime selected size only while enabled; Clear is always a barrier.
- Model-info counts use appropriate plain/unit formatting; block-display counts are plain numbers.
- Highlights and grid visuals use display centers and correct rotations; rotation points have darker unselected styling and larger 45-degree points.
- Cyclic lore options use cyan selected and dark-gray unselected arrows; MiniMessage arrows render correctly.
- Scale cubes rotate with the display, and scaling must not intermittently do nothing.
- Scale action bar shows only the axis scale in yellow; rotate shows degrees; translate shows offset from the original position and remains visible.
- Tools default to global transformation mode; local mode remains available when selected.
- Created and rotated text displays face the player correctly as they move around the target, using consistent yaw and current left-rotation references.
- Highlight frames remain connected under non-uniform scaling.
- Delete glows red on the first right-click, deletes on the second, and cancels on left-click or scroll-off, restoring the previous glow on cancellation.
- Remove the successful-delete action-bar message and investigate/fix duplicate addon footers.

### Models and defaults

- Support model naming, versioned Java/Kotlin export, and model import.
- Item display default size is `0.2`; block display default size is `0.3`.

### Process and verification

- Phase 15 takes precedence on tests: write server-independent tests for pure logic and use in-game checks for server-dependent behavior.
- Maintain this unified requirements pool and ask directly about contradictions before work.
- Refactor for simplicity and verify every requirement after completion.
- Apply the assumptions/necessity/existing-code/minimum-code/minimum-testing checklist.
- Extract server-independent logic and write appropriate tests.
- Maintain `AGENTS.md`; use Linear tasks for remaining implementation work.

### Additional interaction and generation requirements

- Rotation rebases preserve the original transform baseline and applied angle; repeated global rotation on the same axis must preserve orientation when finishing and starting again at the same angle.
- The grid-disable option must be explicitly named Clear.
- Generated floats must round floating-point artifacts such as `0.29999924f` to `0.3f`.
- Generated code must use correct indentation, separate transformation operations onto lines, use XYZ Euler rotations instead of quaternions, and omit no-op operations.

- Investigate axis displays flipping during rotation interpolation.
- Make all editor tools use a clay ball item with item models; the placeable display model creator block retains a valid block material. Model mappings: create display `BLAZE_ROD`, edit material `BRUSH`, edit text `OAK_SIGN`, translate `ARROW`, scale `AMETHYST_SHARD`, rotate `MAGMA_CREAM`, grid `COPPER_GRATE`, label `PAPER`, brightness `GLOWSTONE_DUST`, glow color `YELLOW_DYE`, billboard `SPYGLASS`, delete `REDSTONE`.
- Local translation action-bar text must show absolute block offsets, not offsets relative to the display side.
- Sneak-right-clicking air must cycle all cycleable options instead of using scroll.
- Highlight edges must be orthogonally aligned with vertex-cube faces, not merely positioned correctly.
- Sneak-right-clicking with Create Display must duplicate the looked-at display in place.
- Sneaking must disable grid snapping for Scale and Translate.
- Highlight lines and vertices are half size; axis lines are twice their Phase 17 shortened length. Scale cubes and axis lines have slightly lower default brightness.
- Left-click cancellation discards only the active transformation and does not revert a transformation after it has been finished.
- Tools with local/global modes must show `Mode: [local/global]` in the action bar, with local red and global green.
- Generated code must use unqualified names, inbuilt display builders without direct modification of created displays, `TransformBuilder`, and direct materials such as `Material.BLUE_CONCRETE`. Do not call `tryRemoveAllEntities()` or `heldEntities.clear()` in generated code. Declare origin with `Location origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0)` in Java and `val origin = block.location.toCenterLocation().add(0.0, 0.5, 0.0)` in Kotlin, emit translation components unchanged, start every `TransformBuilder` with `.lookAlong(facing)`, inline display creation into direct `addEntity` calls without a `holder.` prefix, and pass `TransformBuilder` directly without calling `buildFor…`.
- Generated builder calls must not override defaults with identical values and must account for spawned defaults such as `persistent = true`. `ItemDisplayTransform` defaults to `NONE`; `FIXED` is omitted for every item display because it changes rendered scale, and its 0.5 scale is multiplied into the generated transformation scale. Only other transform modes are emitted.
- Block displays must compensate for Rebar’s automatic `-0.5` pivot adjustment by appending `+0.5` after the transformation operations, including identity transformations.

## Verification checklist

- [x] Trace every changed behavior to the unified requirements pool.
- [x] Check assumptions and request input where needed.
- [x] Remove duplicate or unnecessary logic where practical.
- [x] Run the full Gradle build and `git diff --check`.
- [x] Run server-independent tests for extracted pure logic.
- [ ] Add and complete the in-game verification list before marking visual behavior complete.
