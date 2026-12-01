# Third-Party Notices & References

This project incorporates and adapts open-source code, and acknowledges visual/algorithmic references used during design:

## 1. Jab's Fixed Minecraft (`GreenJAB/fixed-minecraft`) — MIT License

- **Repository:** https://github.com/GreenJAB/fixed-minecraft
- **Author:** Joshua Baikie (`Green_Jab`), with upstream map book UI/rendering credits to `Nettakrim`
- **Adapted components:**
  - Biome-aware map colors, ground-cover skipping, flower/rail/redstone lamp map colors, lit copper bulb brightness overrides, and tinted glass shading rules (`MapItemMixin.java`, `MapColorEnhancer.java`, and the data profile `map_colors/default.json` — adapted from `MapItemMixin` and `BlocksMixin` in `fixed-minecraft`; the debug-only comparison profile `map_colors/green_jab.json` reproduces the original palette).
  - Map book persistent storage structure, client/server state management, and map center mutator (`MapBookItem.java`, `MapBookTiles.java`, `MapBookSync.java`, `MapBookState.java`, `MapBookStateManager.java`, `MapBookIdCountsState.java`, `MapStateAccessor.java`, `MapItemSavedDataMixin.java` — simplified to `scale = 0` with bundled center sync).
  - Boat map visibility, map book first-person preview, and pan/zoom map screen architecture (`FirstPersonHandsAndItemsMixin.java`, `MapTileWidget.java`, `MapBookScreen.java` — adapted from `ItemInHandRendererMixin`, `MapTile`, and `MapBookScreen`, originally credited to `Nettakrim`).
- **License:** MIT License

```text
MIT License

Copyright (c) 2025 Joshua Baikie

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## 2. Xaero's World Map (`xaero96`) — Visual & Conceptual Reference

- **Project:** Xaero's World Map (by `xaero96`)
- **Reference scope:** Used strictly as a visual and conceptual benchmark for 2D Northwest directional terrain slope shading (`Terrain Slopes`), dark map-screen framing, and natural biome/ocean color balance comparisons.
- **Implementation note:** No source code or assets were copied from Xaero's World Map; `MapSlopeShading.java` and `MapBookScreen.java` were implemented independently for Minecraft's 4-shade `MapColor.Brightness` format.
