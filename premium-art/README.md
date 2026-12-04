# Original Moonlake Painted Layers

These **four actual 1600 × 1000 RGBA PNGs** are the default landscape artwork
for PianoPulse, included in every APK by `build.sh`.

- `scene.png`: full original painted lake with moon, distant ruins and moonlight
- `water.png`: transparent water/reflection area, with complete horizontal coverage
- `fog.png`: transparent middle-distance atmospheric layer
- `foreground.png`: transparent foreground plants/rocks and architecture details

The base illustration was created for the PianoPulse project using image generation,
then split and masked into game layers. It is **not sourced from other rhythm games**.
All layers derive from one illustrated composition, not four independently repainted
compositions; parallax movement is deliberately restrained to avoid tearing.

`tools/ValidateBundledArt.java` checks dimensions, transparency, and the water
region. The release build intentionally fails if the art is absent; it never silently
substitutes the procedural fallback as the standard premium art.

User-supplied background ZIPs and standalone images remain higher priority than
the bundled artwork. No song, score or imported save data is changed here.
