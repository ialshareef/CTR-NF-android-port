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

![The editor: a live preview of the controls beside the Button Toggle settings](../../analysis/screenshots/launcher-1.0.0/editor-en.png)

The preview shows the controls as they are in the game. Touch a button to choose it, then drag it to move it. **Full
screen** shows the preview at the size of the game screen. The settings are in three tabs:

| Tab | What it does |
|---|---|
| **Chosen button** | **Size** and **Opacity** of the button you touched, and hiding or showing it. **▸ Advanced options**: **Further apart** / **Closer together** for the buttons of its group, and **Show all hidden buttons** |
| **Button Toggle** | One button with two functions (below) |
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

## Button Toggle (one button, two functions)

One touch button does two things, and a small **⇄** button switches between them. For example: ✕ to accelerate and □ to
brake under the same thumb. Off by default.

| Setting | Choices |
|---|---|
| **Primary function** | the button you touch in the game (default ✕) |
| **Secondary function** | what the same button does after switching (default D-pad ▼). Any two different buttons: ✕ ○ □ △, L1 R1 L2 R2, the D-pad, L3 R3, Options, the touchpad button |
| **How to switch** | **Tap to switch**: a tap on **⇄** changes the function, and it stays until you tap again. **Hold to switch**: the other function works while your finger is on **⇄**, and goes back when you lift it |
| **Function at the start** | which function the button starts with, and goes back to after the ☰ menu or leaving the app |

**Try it here**, further down the tab, lets you press both buttons before you save.

![In a race: the button sends ✕ (left); after a tap on ⇄ it is amber and shows □ (right)](../../analysis/screenshots/launcher-1.0.0/toggle.jpg)

- In the game the button shows the function it will send now, with the other one small below it. It turns **amber** while
  the second function is active, and the new function appears above it for a moment when you switch.
- A press keeps the function it started with until you lift your finger, even if you tap or release **⇄** meanwhile,
  so nothing gets stuck down and a held accelerator never changes into another button mid-turn.
- Everything is released and the button goes back to its **Function at the start** when you open the **☰** menu (which pauses the
  game), the app goes to the background or loses focus, the controls are hidden or the layout is reloaded. The game's
  own pause screen (Options) and its menus are drawn by the game, so the app can't see them: there the button simply
  keeps its current function (shown on it).
- **⇄** can be moved and resized like any control; it can't be hidden while Button Toggle is on.
- No delay is added: the button sends its function at the moment of the touch, like any other.
- Layouts saved by older versions open unchanged (Button Toggle off). Each layout keeps its own Button Toggle
  settings.

## Three fingers at once

Some phones open a screenshot tool when three fingers land at the same moment, and take the touches away from the game.
Seen on the REDMAGIC 9 Pro; fingers that land one after the other were not affected. If it happens while you play, turn
off the three-finger screenshot in the phone's settings.
