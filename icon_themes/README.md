# Remote Icon Themes (`icon_themes/`)

Any icon theme added to `icon_themes/catalog.json` on the `main` branch automatically appears inside **Settings → Themed Icons → Style** for all users without requiring an app update.

## Adding a New Theme

Add a new JSON object to the `themes` array in `icon_themes/catalog.json` (or put only `{ "id", "name", "namePt" }` in `catalog.json` and store the full style JSON in `icon_themes/styles/<id>.json`).

### Supported Properties

| Field | Values / Description |
| :--- | :--- |
| `id` | Unique lowercase identifier (cannot match built-ins: `material_you`, `minimalist`, `oled_dark`, `glass`) |
| `name` / `namePt` | Display name in English / Portuguese |
| `renderMode` | `"container"` (shaped background + glyph), `"flat"` (floating glyph), or `"glass"` (refractive glass container) |
| `background.type` | `"solid"`, `"gradient"`, or `"none"` |
| `background.effect` | Optional procedural texture: `"none"`, `"watercolor"`, `"marble"`, `"stellar"`, or `"dot_grid"` |
| `background.colorSource` | `"theme"` (default), `"app_vibrant"`, or `"app_pastel"` (extracts each app's dominant hue) |
| `background.color` | Hex (`"#RRGGBB"` / `"#AARRGGBB"`) or dynamic token |
| `background.gradientEndColor` | Second color when `background.type == "gradient"` |
| `background.gradientAngle` | Linear gradient angle in degrees (default `135`) |
| `background.alpha` | Opacity `0.0..1.0` |
| `border.widthDp` | Border thickness in dp (`0.0..6.0`) |
| `border.color` / `border.alpha` | Border color (hex or token) and opacity |
| `glyph.source` | `"monochrome"` (default), `"original"` (full original colored icon), `"color"` (sticker foreground), `"edge_mono"` (wireframe), `"edge_chroma"` (colored wireframe), or `"dots"` (dot-matrix) |
| `glyph.outlineWidthDp` / `outlineColor` | Optional die-cut silhouette contour width and color (for `sticker`) |
| `glyph.shadowRadiusDp` / `shadowAlpha` | Optional soft drop shadow behind die-cut glyphs |
| `glyph.dotGridSize` | Dot-matrix grid density (`8..24`, default `13`) when `glyph.source == "dots"` |
| `glyph.color` | Primary icon glyph tint (hex or token) |
| `glyph.gradientEndColor` | Optional second tint for dual-tone gradient icons |
| `glyph.scaleCircle` / `glyph.scaleDefault` | Glyph scale ratio inside circular vs rounded shapes |
| `glyph.glowRadiusDp` / `glowColor` / `glowAlpha` | Optional soft radial glow behind the glyph |
| `glass.*` | Optional `refraction`, `depth`, `dispersion`, `vibrancy`, `rim`, `tintOpacity`, `outlineWidth`, `outlineOpacity` when `renderMode == "glass"` |
| `folder.*` | Optional `backgroundColor`, `backgroundAlpha`, `borderColor`, `borderAlpha` for home/dock folders |

### Dynamic Color Tokens

Instead of fixed hex colors, you can use Material You / wallpaper-adaptive tokens:
`primary`, `onPrimary`, `primaryContainer`, `onPrimaryContainer`, `secondary`, `onSecondary`, `secondaryContainer`, `onSecondaryContainer`, `tertiary`, `onTertiary`, `tertiaryContainer`, `onTertiaryContainer`, `surface`, `onSurface`, `surfaceVariant`, `onSurfaceVariant`, `surfaceContainer`, `surfaceContainerHigh`, `outline`, `outlineVariant`, `error`, `black`, `white`, `transparent`, `auto_glyph`.
