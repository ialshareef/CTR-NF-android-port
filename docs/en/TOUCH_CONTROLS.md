# Touch controls guide

**English** · [العربية](../ar/TOUCH_CONTROLS.md)

## In the game

- The on-screen controls are the PS4 pad: sticks, D-pad, face buttons, L1/L2/R1/R2, L3/R3, OPTIONS and the touchpad
  button.
- **☰** (top left) opens the pause menu: Resume, Edit Touch Controls, **Exit Game**.
- **👆 Hide controls**, the small button at the top centre, hides every touch control so the whole picture is visible.
  - Tap it again (**👆 Show controls**) to bring them back.
  - While hidden, the screen presses nothing except ☰, so a stray touch cannot steer or brake.
  - Any button held at that moment is released.
  - A connected **gamepad keeps working** exactly as before.
  - The choice is remembered for the next game.
- When a gamepad is used, the touch controls hide themselves; touch the screen to show them again.

## Layouts

**Settings → Touch** has four layouts: **Default**, **Compact**, **Custom 1**, **Custom 2**. Pick one; it applies the next
time the game screen opens.

## The editor

Open it from **Settings → Touch → Open the touch controls editor**, or from the game's pause menu (**Edit Touch
Controls**). The game is paused while you edit.

| Action | How |
|---|---|
| Move | drag a control |
| Resize | select it, then the **Size** slider |
| Opacity | the **Opacity** slider (one control or all) |
| Spacing | the **Spacing** slider for button groups |
| Hide / show | **Hide** on a selected control; **Show all** brings every one back |
| Save | **Save**, into the chosen layout |
| Reset | **Restore** returns that layout to its defaults |
| Cancel | **Cancel** leaves without saving (it asks if there are changes) |

- Controls are kept fully inside the screen; one can't be dragged off it.

## Button Toggle (one button, two functions)

Off by default. In the editor, the **Button Toggle** row turns it on and sets it up:

| Setting | Choices |
|---|---|
| On / Off | Off keeps the layout exactly as before |
| **Button** | the touch button that gets two functions (default ✕) |
| **Second** | its second function (default D-pad ▼). Any two different buttons: ✕ ○ □ △, L1 R1 L2 R2, the D-pad, L3 R3, Options |
| Mode | **Tap to toggle**: tap the **⇄** switch to swap functions, tap again to swap back. **Hold to switch**: the second function works only while you hold **⇄** |
| **Default** | which function the button starts with (also after the ☰ menu or when the game screen comes back) |

- When it is on, a small **⇄** switch appears (move and resize it like any control; it can't be hidden while Button
  Toggle is on). The two-function button shows the function it will send now, and turns **amber** while the second
  function is active.
- A press keeps the function it started with until you lift your finger, even if you tap or release **⇄** meanwhile,
  so nothing gets stuck down and a held accelerator never changes into another button mid-turn.
- Everything is released and the button goes back to its default when you open the **☰** menu (which pauses the
  game), the app goes to the background or loses focus, the controls are hidden or the layout is reloaded. The game's
  own pause screen (Options) and its menus are drawn by the game, so the app can't see them: there the button simply
  keeps its current function (shown on it).
- No delay is added: the button sends its function at the moment of the touch, like any other.
- Layouts saved by older versions open unchanged (Button Toggle off). Each layout keeps its own Button Toggle
  settings.
- The editor warns before saving when two controls overlap.
- Positions are stored relative to the screen, so a layout keeps its shape on other aspect ratios (phones, tablets,
  portrait or landscape).
- What you see in the editor is what you get in the game.
- **Settings → Defaults** resets the layouts. Saves are never touched.
