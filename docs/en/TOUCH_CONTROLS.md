# Touch controls guide

**English** · [العربية](../ar/TOUCH_CONTROLS.md)

## In the game

- The on-screen controls are the PS4 pad: sticks, D-pad, face buttons, L1/L2/R1/R2, L3/R3, OPTIONS and the touchpad
  button.
- **☰** (top left) opens the pause menu: Continue, Edit Touch Controls, **Exit Game**.
- **👆 Hide controls**, the small button at the top centre, hides every touch control so the whole picture is visible.
  - Tap it again (**👆 Show controls**) to bring them back.
  - While hidden, the screen presses nothing except ☰, so a stray touch cannot steer or brake.
  - Any button held at that moment is released.
  - A connected **gamepad keeps working** exactly as before.
  - The choice is remembered for the next game.
- When a gamepad is used, the touch controls hide themselves; touch the screen to show them again.

## Layouts

**Controls → Touch controls** has four layouts: **Default**, **Compact**, **Custom 1**, **Custom 2**. Pick one; it applies the
next time the game screen opens. **Restore the chosen layout to its original form** undoes your changes to it.

## The editor

Open it from **Controls → Touch controls → Open the touch controls editor**, or from the game's pause menu (**Edit Touch
Controls**). The game is paused while you edit, and goes on with the new layout when you come back.

![The editor in 1.0.0: a live preview of the controls beside the settings (its Button Toggle tab is gone since)](../../analysis/screenshots/launcher-1.0.0/editor-en.png)

The preview shows the controls as they are in the game. Touch a button to choose it, then drag it to move it. **Full
screen** shows the preview at the size of the game screen. The settings are in two tabs:

| Tab | What it does |
|---|---|
| **Chosen button** | **When you touch it**: Normal or **Toggle Hold** (below). **Size** and **Opacity** of the button you touched, and hiding or showing it. **▸ Advanced options**: **Further apart** / **Closer together** for the buttons of its group, and **Show all hidden buttons** |
| **Layout** | The layout you are editing, and **Reset this layout…** (it asks first) |

- **Saving:** the bar at the top says **Unsaved changes** or **Everything is saved**. The stored layout does not change
  until you touch **Save**.
- **Leaving with unsaved changes** (**Back**, or the Back gesture) asks: **Save and Exit**, **Discard Changes** or
  **Continue Editing**.
- **Nothing is lost if the app closes:** unsaved changes are kept, and offered again the next time you open the editor.
- **Overlapping buttons turn red**, and the layout is not saved until they are apart.
- ☰ is always shown, because it opens the pause menu and the way out.
- Controls are kept fully inside the screen; one can't be dragged off it.
- Positions are stored relative to the screen, so a layout keeps its shape on other aspect ratios (phones, tablets,
  portrait or landscape).
- **Settings → Restore Defaults** resets the layouts. Saves are never touched.

## Toggle Hold (a button that stays pressed)

Tap a button once and it stays pressed after you lift your finger; tap it again to release it. For example ✕: one tap keeps
you accelerating, and the thumb is free for D-pad ▼ and jump together in a U-turn. Each button is chosen on its own, and
every button is **Normal** until you change it.

**To set it up:** open the editor, touch the button, and under **When you touch it** choose:

| Choice | What it does |
|---|---|
| **Normal** | pressed while your finger is on it |
| **Toggle Hold** | one tap holds it, the next tap releases it |

- **A button's function never changes.** ✕ always sends ✕.
- Any of the 16 pad buttons can use it, and several can be held at once, each on its own. The sticks and all other
  buttons work as before while something is held.
- A Toggle Hold button shows a small **open lock**. While held it turns **amber**, with a second ring and the lock closed.
- **OFF**, a small button shown when the layout has a Toggle Hold button, releases every held button at once. Move and
  resize it like any control. It can't be hidden, and while something is held it is always clearly visible and answers first,
  even where another control lies over it.
- The button changes at the moment you touch it, on both taps. Sliding a finger over it is not a tap.
- **Everything held is released** when you open the ☰ menu or the quick settings, leave the app or get a call, lose the
  focus (the notification shade), hide the controls, edit or change the layout, use a gamepad, or exit the game, and when
  Android cancels a touch. Nothing is held again by itself when you return.
- Touching **OPT** (the game's own pause screen) also releases held buttons.
- **Known limitation: the end of a race does not release held buttons.** The app can't see the game's own screens, and the game
  gives no reliable sign when a race ends. When the results or a menu appear by themselves, tap the button or **OFF**.
- Each layout keeps its own choice. In layouts saved by older versions every button is Normal, with its place, size and
  opacity as saved.

**Replaces Button Toggle** (versions 0.9.0 to 1.2.0-beta.1), where a **⇄** button switched one button between two functions.
A layout that used it opens with that button in its primary function; the second function and **⇄** are gone.

## Three fingers at once

Some phones open a screenshot tool when three fingers land at the same moment, and take the touches away from the game.
Seen on the REDMAGIC 9 Pro; fingers that land one after the other were not affected. If it happens while you play, turn
off the three-finger screenshot in the phone's settings.
