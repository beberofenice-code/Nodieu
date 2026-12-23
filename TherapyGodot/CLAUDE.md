# Therapy in Godot 4.8

Horror game for phones, always landscape. All screens and nodes are made in code, so everything can be changed as text.

## Control Godot
- Get Godot and the Android tools (once per machine): `./get-godot.sh`, then `G=~/godot-tools/godot`
- After adding or changing files: `$G --headless --import`
- Tests, all without a screen (`T="$G --headless res://tests/test.tscn --"`): `$T play`, `$T mission1`, `$T puzzles`, `$T rooms 1 100`, `$T hunt 30`
- Two players: `$T host` prints a code, then `$T join CODE` in a second shell
- Pictures: `xvfb-run -a $G --rendering-driver opengl3 --audio-driver Dummy --resolution 1266x585 res://tests/test.tscn -- shots FOLDER 46`
- Android app: `$G --headless --export-debug Android therapy.apk`

- Pictures of all buildings: the same with `-- tour FOLDER yards 0 20` (or `halls`, `doors`)

## How a level is built
- One level is one building: the street with the front door (`yardA.bin`), the hallway with one named door per room (`hallA_K.bin`) and the rooms (`LEVEL_I.bin`), each with exactly one door back to the hallway. A is the area 0 to 19, K the number of rooms.
- `me.zi` and `Mind.z`: 0 is the hallway, 1 to K the rooms, 99 the street. The creeper cannot go to the street.
- Buildings, signs and hallways are listed in `B1` in `../TherapyGame/tools/export-page.js`. Doors always stand in a wall.

## Where things are
- `scripts/main.gd` rules, player, camera, scares, screens. `mind.gd` how the creeper hunts. `zone.gd` one room. `actor.gd` people and creeper. `puzzle.gd` puzzles. `net.gd` same Wi-Fi play. `ui.gd` colours and widgets. `sound.gd` sound.
- `shaders/ink.gdshader` turns the 3D picture into an ink sketch.
- `data/` is made by `node ../TherapyGame/tools/export-godot.mjs` from the sketches and missions. Never edit it by hand: change `../TherapyGame` and export again.
- The user plays on a phone and writes short, simple English. Answer the same way.
