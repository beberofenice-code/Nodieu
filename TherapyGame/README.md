# Therapy: environment sketches

400 sketches of the first environment, in 20 areas of 20.

- `sketches/001.webp` to `sketches/400.webp`: the images (1200 × 750).
- `scenes.json`: name, note and layout of every sketch, by area.
- `index.html`: gallery with search, area filter and stars. It loads `scenes.json`, so open it through a web server:

      cd TherapyGame
      python3 -m http.server 8000

  Then open http://localhost:8000.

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
