# Therapy: environment sketches

400 sketches of the first environment, in 20 areas of 20.

- `sketches/001.webp` to `sketches/400.webp`: the images (1200 × 750).
- `scenes.json`: name, note and layout of every sketch, by area.
- `index.html`: gallery with search, area filter and stars. It loads `scenes.json`, so open it through a web server:

      cd TherapyGame
      python3 -m http.server 8000

  Then open http://localhost:8000.

## The game

`play.html` is the playable game: 100 levels, one for each mission, for phones and computers. Start the web server above and open http://localhost:8000/play.html.

- Each level uses its mission's sketches and more rooms of the same area, 4 to 7 rooms in a ring.
- Find the clues, open the lock, then go back to the first room to get out.
- Always landscape: on an upright phone the picture is turned.
- Controls: left thumb walks, right thumb looks. Keyboard: WASD, mouse, Shift (run), E (use), Space (strike), F (light).
- Playing together uses the live room of the published claude.ai page. From another web server the game runs for one player.

| File | What it does |
| --- | --- |
| `game/levels.js` | how each mission is answered |
| `game/world.js` | turns a sketch layout into a place to walk in |
| `game/creep.js` | how the Hollow Creeper hunts |
| `game/actors.js` | Jason, Merber, Ella and the Creeper |
| `game/look.js` | the ink look |
| `game/net.js`, `game/sound.js`, `game/puzzle.js`, `game/main.js` | playing together, sound, puzzle sheet, everything else |

## Missions

`missions/missions.txt` holds 100 mission puzzles, 5 for each area, one per line. `missions.json` is made from it for the gallery page.

    node tools/missions.mjs

This checks that every item is found before it is needed, solves the number and logic puzzles by brute force to confirm the written answers, and then writes `missions.json`.

## Changing a sketch

Each sketch is one line in `tools/scenes/*.txt`. It describes a real 3D layout, with sizes in metres:

    Name | note for the level | shell(sizes); prop(options) x,z,rotation @height *scale; ...

- `x` is left/right, and negative `z` is away from the camera.
- `B`, `L`, `R` and `F` place a prop against the back, left, right or front wall.
- `cam(x,y,z, lookX,lookY,lookZ, fov)` sets the camera.
- Shells such as `room`, `tunnel` and `street` are in `tools/engine.js`. Props are in `tools/props.js`.

To render again, you need Node, Playwright with Chromium, and three.js 0.170.0:

    cd TherapyGame/tools
    npm install --prefix /tmp/three three@0.170.0
    export THREE_DIR=/tmp/three/node_modules/three/build
    node check.mjs              # finds unknown props and duplicate names
    node data.mjs               # updates scenes.json
    node render.mjs =12 =35     # sketches 12 and 35
    node render.mjs 1 400       # all of them

Put `DRAFT=1` before `node render.mjs` for a quick, rougher render.

## Therapy in Godot 4

`TherapyGodot/` is the same game as a Godot 4.8 project. Open `TherapyGodot/project.godot` in Godot, or see `TherapyGodot/CLAUDE.md` to build and test it from the command line. Its `data/` folder is made by `node TherapyGame/tools/export-godot.mjs`.
