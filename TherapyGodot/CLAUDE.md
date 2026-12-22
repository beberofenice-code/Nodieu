# Therapy in Godot 4.8

Horror game for phones, always landscape. All screens and nodes are made in code, so everything can be changed as text.

## Control Godot
- Get Godot and the Android tools (once per machine): `./get-godot.sh`, then `G=~/godot-tools/godot`
- After adding or changing files: `$G --headless --import`
- Tests, all without a screen (`T="$G --headless res://tests/test.tscn --"`): `$T play`, `$T puzzles`, `$T rooms 1 100`, `$T hunt 30`
- Two players: `$T host` prints a code, then `$T join CODE` in a second shell
- Pictures: `xvfb-run -a $G --rendering-driver opengl3 --audio-driver Dummy --resolution 1266x585 res://tests/test.tscn -- shots FOLDER 46`
- Android app: `$G --headless --export-debug Android therapy.apk`

## Where things are
- `scripts/main.gd` rules, player, camera, scares, screens. `mind.gd` how the creeper hunts. `zone.gd` one room. `actor.gd` people and creeper. `puzzle.gd` puzzles. `net.gd` same Wi-Fi play. `ui.gd` colours and widgets. `sound.gd` sound.
- `shaders/ink.gdshader` turns the 3D picture into an ink sketch.
- `data/` is made by `node ../TherapyGame/tools/export-godot.mjs` from the sketches and missions. Never edit it by hand: change `../TherapyGame` and export again.
- The user plays on a phone and writes short, simple English. Answer the same way.
