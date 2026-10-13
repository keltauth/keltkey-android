# Logo

A trinity knot (triquetra) woven through a circle, forming the bow of a key.

| File | Use |
|---|---|
| `logo-transparent.svg` | Logo without background (used in the README) |
| `logo.svg` | Logo on the icon background disc, as the launcher shows it |
| `app/src/main/res/drawable/ic_logo.xml` | Logo without background, cropped, shown in the app's info page and passkey list |
| `gen_logo.py` | Generates both SVGs, the launcher icon layers and the in-app logo |

The app icon is an adaptive icon: `app/src/main/res/drawable/ic_launcher_foreground.xml` (colour) and `ic_launcher_monochrome.xml` (themed icons) on the `ic_launcher_background` colour (`#E3E4EE`, matched to the passkey sheet on a Pixel 7). Android always draws the background layer opaque (a transparent one comes out black), so the icon needs a solid background. The splash screen shows only the foreground layer, so the logo appears there without background.

`ic_logo.xml` is the same artwork without a background, cropped to the tight bounding box of the drawing (65 × 40 dp), so it can be placed next to text at any size.

All three drawables are generated; change `gen_logo.py` and re-run it instead of editing them:

```sh
pip install cairosvg pillow
python3 design/gen_logo.py
```
