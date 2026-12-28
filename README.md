# PaperBloom

Generative paper relief for fine art prints. Processing 4 (Java mode) plus the G4P library.

1. Install G4P: Sketch > Import Library > Manage Libraries, search for `G4P`.
2. Keep all files in a folder named `PaperBloom` and open `PaperBloom.pde`.
3. Run the sketch. Preview and controls open in two windows.
4. Choose PNG and/or TIFF and press **Export**. Files go to `output/` unless you pick another folder.

Keys in the preview window: `n` new composition, `r` randomize style, `c` new color seed,
`e` export or cancel, `g` show the control window, `o` overview on/off, `0` reset placement.

Mouse in the preview window: drag a rosette or wheel to move it, drag the background (or use the
right button anywhere) to shift the picture, wheel to zoom, Shift + wheel to zoom one element.
Zoom, shift and placement are part of the picture and of the export. **Overview** only widens the
preview; the white frame marks the printed page. A new composition seed clears manual placement.

Each export writes a JSON sidecar with all parameters, output data and the resolved colors.
Seeds, dpi and custom sizes are text fields; they apply on Enter or when the field loses focus.
The control window stays open as long as the sketch runs.

**Load JSON** restores the exact picture. Because it is computed per sample, the motif is
identical at every resolution; the memory needed for an export does not depend on the page height.

| File | Purpose |
| --- | --- |
| `Params.java` | Parameter registry, drives GUI and JSON |
| `Palette.java` | Presets, OKLCH harmonies, tonal ramps |
| `View.java` | Zoom, shift and overview mapping |
| `Scene.java` | Composition, shadows, background, noise |
| `Rosette.java`, `Wheel.java`, `Ribbon.java`, `Arc.java` | Picture elements |
| `Renderer.java` | Multi-threaded rendering, PNG and TIFF writers |
| `Studio.java` | Preview thread, export, JSON sidecar |
| `Controls.pde` | G4P control window |
| `TrackSlider.java`, `ClickList.java` | G4P slider and drop-down list with larger click areas |

## License

Copyright (C) 2026 H3153nb3rg

PaperBloom is free software: you can redistribute it and/or modify it under the terms of the
GNU Lesser General Public License, version 3, as published by the Free Software Foundation.
It is distributed without any warranty. See [COPYING.LESSER](COPYING.LESSER) for the license and
[COPYING](COPYING) for the GNU GPL version 3, which it builds on.

SPDX-License-Identifier: LGPL-3.0-only
