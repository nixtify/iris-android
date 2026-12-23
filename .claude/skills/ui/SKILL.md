---
name: ui
description: Build or change screens, cards, settings or components of the Iris app (Jetpack Compose). Use for any visual or interaction change.
---

Iris uses Material 3 Expressive with building blocks adapted from Orion Store (GPL-3.0). Before writing new UI, read `docs/DESIGN.md`: it fixes the terms, spacing, motion and components all UI packages share, and a change that departs from it says why in its PR. Then:

1. Look for an existing component first: `presentation/components/` (shared), `presentation/components/orion/` (adapted Orion blocks: `springClick`, `reveal`, `GroupItem`, `CtaButton`, `MorphShape`, `SwipeRow`, chat bubbles), `presentation/home/cards/` (chat cards), `app.iris.ui.header` (a header that collapses over any list, also a reversed one). `docs/ORION_UI.md` lists what was taken and why.
2. Follow the screen pattern already used: one `StateFlow<…UiState>` per screen, user input through one `onAction(…Action)` function.
3. Respect the three motion levels (`app.iris.ui.motion.IrisMotion`, the Orion blocks already do) and TalkBack: every swipe or gesture needs an accessibility action.
4. Text from string resources in English and German. Check German at 320 dp width and 160 % font size; German strings are longer.
5. Light and dark theme both.
6. Code adapted from another project keeps its source note in the file header and is added to `NOTICE.md` and Settings › About.
7. Add or update a render test (`-Piris.uiTests=true`) and look at the image before calling it done. Screenshots in docs use invented data.
