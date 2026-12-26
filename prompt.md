Resources:
- Rebar: https://github.com/pylonmc/rebar
- Pylon: https://github.com/pylonmc/pylon
- Rebar/Pylon docs: https://pylonmc.github.io/
- Addon template: https://github.com/pylonmc/rebar-addon-template (see the kotlin branch too)
- Example incomplete addon in Kotlin - https://github.com/LordIdra/pyrotechnically

Start with the addon template. Use Kotlin. Remove dependency on Pylon.

## Problem

Currently, creating models using display entities is a painstaking process where the display entities must be specified in code, the project recompiled, and a test server run with a player joining to check, and the process repeated until the display model looks good. (For example, see the assembly table in Pylon).

## Task

To solve this problem, we are going to build a Rebar addon for editing display entities in-game. Once a model is complete, the addon will allow it to be exported as code to a file which can then be pasted into your project.

### Workflow

Use the display-model linear project to track progress. You will need to manage issues. Tiny changes can be done alongside other issues, but anything more substantial must have its own issue created which is then picked up later.

You should first aim to create an MVP which I can test.

Whenever you need something actually tested in game, add it to a list and block future progress on that item until said thing is tested. You should only ask me to test once enough items have accumulated that need testing, or you are significantly bottlenecked on me testing in-game. You should verify everything you add works by analyzing the code as a whole before moving on to the next step.

Do not write any automated tests.

You should parallelise work using subagents and the like, but keep in mind the potential for clashes, and that sometimes trying to compile may result in errors due to other agents working in parallel.

You should write the minimal amount of docs necessary. Keep in mind documentation and code comments are a liability should be used sparingly. All docs should be in the form of kdocs.

Prefer simplicity over over-engineering. If an approach is complicated, consider your other options and whether you can refactor things to be nicer. Do not worry about fixing corner cases.

### Phase 1

All items/block should be in a 'display model editor' category

Add a 'display model creator' block. This block allows a display model to be created. When right clicked, the block should open a GUI with the following options:
- Change material (opens a search menu which lets you choose the display model creator block's material)

(More options will be added later)

The display model block should hold the display entities using Rebar's entity holder interface which will automatically handle persistence, removing entities when the block's deleted, and more (check code/docs).

Everything is admin-only but you do not need comprehensive checks. Just don't add recipes for any tools so they are not obtainable in survival, and add a permission node for opening the display model block.

Then, add the following tools:
- Create display
  - Creates item/text/block displays
  - Item displays default to yellow stained glass
  - Block displays default to cyan stained glass
  - Text displays default to 'bruh'
  - You can cycle between the display type that will be created by sneak scrolling
  - The display should be created centered on where you right click
  - When the tool is held, a small item display indicator should be used to show where the display will be created
  - Importantly, the placement of the display must respect not only blocks, but other displays as well. So, when looking at a block display for instanec, the block display should be treated as solid and the indicator shown on the point on the display the player is looking at
- Edit display material
  - You will need to create some way to select displays. This will be reused in other tools. This is deceptively complicated. What if the player wants to select a display that's contained in a different display? 
  - Item displays should be used to highlight the outline of what it being selected
  - Right clicking should open a menu where you can search for the material you want to use using anvil GUI
  - The current mode should be highlighted in the lore, and all possible modes should be listed in the lore
- Edit text tool
  - Edits the text in an item display when right clicked.
  - Same selection logic as edit display material
  - Right clicking should open an GUI with the following options
    - Edit text -> opens an anvil to edit text, when done returns to the menu
    - Alignment -> cycles through the alignments when clicked
    - Billboard -> cycles through the billboard options when clicked

Selecting occluded displays should be done with a 'tunneling' mechanic. Middle clicking (if possible - otherwise flag) should hide the display the player is looking at by changing the material to stained glass depending on the previous material of the item. This should persist until the player right clicks to make an edit or deselects the material. So the envisioned workflow is want to select a hidden display -> middle click until occluding displays are all stained glass so you can see the previously occluded display -> right click the previously occluded display and make your edits -> deselect the tool to restore stained glass displays to normal

Remember to clean up properly in all instances of a server shutdown or player leaving.

### Phase 2

The item displays spawn vertically not at the center when placed
Please change the spawned display to actually match that of the preview, i.e. smaller
Please change the preview to have brightness 15
Please change the text display preview to actually be a text display
Please make right clicking a display with change material immediately open the anvil gui, no intermediary menu is needed, and immediately apply and close the gui when something is selected
Please make the default text display
Please align the lore style with that of Pylon's items
Please change the billboard style to be vertical by default and align to be center
Please change the highlight around selected displays to be made of cyan concrete with max brightness and appear always, not just when you right click to select something, so that you can always see what you're about to select
Please make the highlight wider and add slightly bigger red concrete displays on the corners too with max brightness
Please change in the rename GUI 'apply text' to be 'confirm' and lime concrete instead
Please make the highlight outline red for displays which cannot be interacted with by a tool, e.g. text edit tool cannot edit item displays.
Please explain how tunneling is implemented as middle clicking with edit text or edit display material does nothing
Oh yeah there's an issue where there are like infinite 'Display Model Editor' footers on items. Usually happens when you forget a clone somewhere?
Please change 'edit display material' to just 'edit material'
Please change the default materials to yellow concrete (for item display) and blue concrete (for block display)

### Phase 2.1

Please change the corners to purple and edges to pink
Please change the size of the edges/corners to be proportional to the the size of the display, so that small displays don't have massive edges/corners. You need to be careful here so that very small displays have small but still seeable edges/corners, while very large displays don't have ridiculously large edges/corners. You may want to go with a logarithmic relationship or similar.
Please change grayed out i.e. not selected stuff in the lore to be a custom gray darker than the current one, and use diamonds instead of arrows for the options
Please make display model creators unbreakable unless you right click and select a 'delete' button, to prevent accidental destruction
Edit material has item/block/text lore for some reason
Instead of spawning text with a billboard, spawn it facing the player on the vertical axis

### Phase 3

Please make the shade of gray used to gray stuff out lighter, i cant see lol
Please make the corners red too when making an invalid selection

This phase will add translation, scaling, and rotation. The location of the display entity itself should always remain as just above the display model editor, in the same position no matter where it was created, with the transformation being used to move the entity.

The 'Translate' tool should draw display lines going out from the center of the diplay being translated, at like 10 brightness, with all occluding blocks being turned into stained glass including the block itself. When hovered, the lines should increase to like 12 brightness and finally when they are right clicked they should go to max brightness and begin translating. The user can then move their cursor to translate the display on the selected axis. When they right click again, the translation stops. 

Issues with the translate tool:
- Brightness differences need to be bigger; try 5 to 10 to 15
- The lines should be shorter but wider, but scale proportionally to the size of the display
- The outline highlight should be displayed when hovering
- The lines should not show until I have right clicked the display, and should disappear when I left click
- There shouldn't be snapping

The scale tool should work in exactly the same way except obviously scaling.

The rotation tool should work in the same way, except when you start rotating, it should draw a circle of points around the axis and you should then be able to snap the rotation to them.

Shift+scrolling for each tool should swap between local and global transformation. Should default to local for translation, global for rotation/scaling.

### Issues with scaling/rotation tools

- Please change the scaling tool to show cubes you can click to start scaling, instead of lines
- Please change the rotation tool to have one display going through instead of one each side, and rotate it by 45 degrees on its axis.
- Please change the blue concrete to cyan
- Weirdly, after a bit of messing around I can now only see the blue axis on scaling tool whenever I right click two of the displays. Not sure what caused it or how to reproduce.
- Rotation tool appears to be rotating by the edge. So, for example the display will appear tilted at 45 degrees when I select the north rotation point, and becomes aligned cardinally when I choose a point at 45 degrees. The expected behaviour is that it's at zero degrees.

### Phase 4

Add snapping to a grid which all tools abide to. Add a grid tool which toggles grid on left click and allows you to right click and then select the grid size (0.01, 0.05, 0.1, 0.5, 1.0) from a GUI. You will have to account for local vs global transformations. Visualise the grid when translating/scaling with small yellow concrete 3d crosses, 3 concrete x/y/z

Add interpolation whenever the transformation is updated, translation/scale/rotation

Change the material selection menu to humanize the material names, ie capitalise first letter of all words

### Phase 5

Implement export functionality. Add an option to the editor GUI which lets you choose a name (displayed in the WAILA) using anvil GUI. Then a save button which lets you export the model as code by using ItemDisplayBuilder, BlockDisplayBuilder, TextDisplayBuilder. It should assume it is being called in the place constructor of a block which implements the entity holder rebar block interface, so use the add entity methods. The model should be exported to `plugins/display-model-editor/models/<name>/<name>_<version>.yml`. So for example, the first time you export a model 'bob' it should be saved in `bob/bob_1.java/kt`, then the next time `bob/bob_2.java or kt`, etc. When exporting, you should have an option for Java or Kotlin. You should then add an option to import an existing model, and show the available models in a GUI. And you can left click to load latest version, right click to select a previous version in a new GUI. The add entity calls should just use `display_1, display_2`, etc as the names

### Phase 6

Add a labelling tool which allows you to right click a display to enter the label in anvil GUI, and left click to clear. Hovering over a labelled display shows its label in the action bar as long as you're hovering.

Add a 'info' item in the display model editor GUI which has in its lore the number of item, block, and text displays

### Phase 7

Add background color to text edit tool, opens a color picker tool on right click and sets null on left click- you have freedom to design this as you want
Add brightness tool which allows you to right click to open an anvil gui to enter a brightness from 0-15 and left click to reset the brightness to null. anvil gui should validate input and revert to previous on exit with invalid input
Add a glow color tool which opens color picker on right click, and left click to null
Add a billboard tool which lets you right click to cycle the different billboard options

Add action bar messages when cycling a tool which send e.g. 'Horizontal', 'Item Display', etc

### Phase 8

Integrate labelling into the export/import functionality by using the addEntity methods with the labels.

### Phase 9

- Allow the tools to be used on display entities outside of the display model editor
- Make rotation smooth rather than snapping to points when sneaking, and join the points together with lines to visualise this
- Highlight the currently selected rotation point by making it brightness 15 and the others brightness 10
- Add all the items to a 'display model editor (Admin Only)' with (admin only) in red, and then hide the items for non-admins. Youi can check the creative items section in Pylon for how this is done there, do basically the same here.
- Do a comprehensive review of how the lore is written in Pylon and change the lore here to match as much as possible


### Phase 10

- What does sneak right click actually do? Why is it needed alongside middle click?
- Right clicking an axis while looking at the display model editor opens the display model editor
- There is some weird issue where the displays jolt back and forth while I'm completely still. If I sneak, there is a really big jolting motion between where I was previously looking and where I'm looking now for instance
- Grid just does not appear to work at all, nothing happens when I set a grid and use any tools
- Change the scaling points to move with the scaled entity please
- The rotation tool does smooth rotation by default
- Make the smooth rotation lines like half the size please and light gray
- change glow color to a different item please
- remove glow color left click and just add a none option to the menu
- Make brightness config change 'confirm' button to red concrete with error for invalid message
- remove default value frmo brightness config
- Change kotlin/java buttons to purple/pink respectively
- a lot of lore is in purple italics for some reason, please make sure you're using translation for everything

### Phase 11

- Confirm is still in red concrete, and the error should be displayed using the item name, not in chat. It should live update
- Axis lines should interpolate
- Light gray lines should only show when in smooth rotation mode
- Cyan rotation points should be lower brightness when in smooth mode and not be highlighted when you're at them
- Scale points should be a bit closer to the display
- If you look into the far distance with the scale tool the scale goes ridiculously high; should be capped to say 5 blocks away from you. The scaling also should move the point to exactly where you're looking at, unless you get close to a very small size in which case the current behaviour of the scale delta getting smaller as you get closer is OK.
- Add a 'delete' tool please
- The grid crosses should only be drawn orthogonal to the current translation/scaling axis
- The grid crosses should be sized to just about poke out of the translation axis / scaling points
- I don't see any grid crosses in global mode
- The scale tool should show the current size in action bar
- The scale tool (in local mode) shows completely the wrong grid points; they are in a 3d grid packed in the centre

### Phase 12

- selecting material for a display and then opening the rebar guide opens the guide to the search materials page
- please add a 'clear' option to grid, make the options display in light gray concrete, and make the selected grid size appear as lime concrete
- please format the block numbers using unitformat blocks
- the crosses are centered on a corner of the display not the center, for block displays
- The scaling tool is just utterly broken. If I try to scale more than a tiny bit then there is some diminishing returns mechanism which stops it from scaling pretty much at all. The crosses are completely in the wrong place, in a plane rather than in a line on the axis as with translation. 
- please make the unselected rotation points a bit darker
- please make the rotation points at 0, 45, 90, 135, etc degrees a bit larger
- When a display is rotated, the highlight rotation is completely incorrect in basically every case. The edges and corner have the right position, but wrong rotation. The corners always seem to be aligned to the cardinal directions
- please add little arrows (cyan if selected, darkish gray if unselected) to options in lore that can be cycled between, eg > Item <
- create display tool does not conform to snapping to grid

