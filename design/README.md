# Logo

A trinity knot (triquetra) woven through a circle, forming the bow of a key.

| File | Use |
|---|---|
| `logo-transparent.svg` | Logo without background (used in the README) |
| `logo.svg` | Logo on the icon background disc, as the launcher shows it |
| `app/src/main/res/drawable/ic_logo.xml` | Logo without background, cropped, shown in the app's info page and passkey list |
| `app/src/main/res/values/colors.xml` | The `ic_launcher_background` colour, generated from `BG`; other app colours must go into a different values file |
| `gen_logo.py` | Generates both SVGs, the launcher icon layers, the in-app logo and the background colour |

The app icon is an adaptive icon: `app/src/main/res/drawable/ic_launcher_foreground.xml` (colour) and `ic_launcher_monochrome.xml` (themed icons) on the `ic_launcher_background` colour (`#FFFFFF`). The colour is plain white and no longer tracks the passkey sheet of one particular phone: a white disc reads as clean and deliberate on every launcher and in every system passkey sheet, whereas a colour matched to a Pixel 7's sheet looks like an off-white mistake on any device whose sheet differs. Android always draws the background layer opaque (a transparent one comes out black), so the icon needs a solid background. The splash screen shows only the foreground layer, so the logo appears there without background.

`ic_logo.xml` is the same artwork without a background, cropped to the tight bounding box of the drawing (65 × 40 dp), so it can be placed next to text at any size.

All three drawables and `app/src/main/res/values/colors.xml` are generated; change `gen_logo.py` and re-run it instead of editing them:

```sh
pip install cairosvg pillow
python3 design/gen_logo.py
```
