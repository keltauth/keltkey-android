# Logo

A trinity knot (triquetra) woven through a circle, forming the bow of a key.

| File | Use |
|---|---|
| `logo-transparent.svg` | Logo without background (used in the README) |
| `logo.svg` | Logo on a slate-blue disc |
| `gen_logo.py` | Generates both SVGs and the launcher icon layers |

The app icon is an adaptive icon with a transparent background: `app/src/main/res/drawable/ic_launcher_foreground.xml` (colour) and `ic_launcher_monochrome.xml` (themed icons). Both drawables are generated; change `gen_logo.py` and re-run it instead of editing them:

```sh
pip install cairosvg pillow
python3 design/gen_logo.py
```
