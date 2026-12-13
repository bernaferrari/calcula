# Calcula • One key. Three moves.

The English vertical spot runs for 18 seconds at 1080 × 1920, 60 fps. The MP4 includes a stereo synth score. Cover.png is a separate social thumbnail.

Run `uv run promo/film.py` from the repository root with FFmpeg on your PATH to rebuild the MP4 and cover. Add `--proof` to render a contact sheet and cover without encoding video. The renderer overwrites those outputs.

The animated demonstration combines the repository's English screenshots with redrawn expressions, touch cues, plot paths, and temperature values. It uses the app's Google Sans Flex and math fonts and the store icon. Edit the scene functions in film.py to change copy or timing. The score and gesture sounds in score.py are synthesized from scratch at 48 kHz.

## Extended cut

Run `uv run promo/extended.py` for the 34-second `Calcula-Extended.mp4`. It reuses the 18-second master, building it first if missing. Run the original renderer first if you changed any scenes in film.py. Use `uv run promo/extended.py --proof` to inspect the two additions without encoding.

- At 9 seconds, three tenths illustrate `0.1 + 0.2`. At 11.5 seconds, the app shows `1 ÷ 3` as a repeating decimal. One tap switches the display to the exact fraction `1/3`.
- At 23 seconds, Settings moves from the system palette through amber, vivid styling and dark mode, then changes decimal places and function hints.

The new sequences animate real Android debug-build captures in `screens/`. The renderer crops system bars and prior calculations and adds touch indicators, graphic overlays and transitions. The full soundtrack is rendered separately to `extended.wav`.
