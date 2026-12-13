# Calcula • One key. Three moves.

The English vertical spot runs for 18 seconds at 1080 × 1920, 60 fps. The MP4 includes a stereo synth score. Cover.png is a separate social thumbnail.

Run `uv run promo/film.py` from the repository root with FFmpeg on your PATH to rebuild the MP4 and cover. Add `--proof` to render a contact sheet and cover without encoding video. The renderer overwrites those outputs.

The animated demonstration combines the repository's English screenshots with redrawn expressions, touch cues, plot paths, and temperature values. It uses the app's Google Sans Flex and math fonts and the store icon. Edit the scene functions in film.py to change copy or timing. The score and gesture sounds in score.py are synthesized from scratch at 48 kHz.
