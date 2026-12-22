// How each of the 100 missions is played. The text (goal, clues, solution) stays in missions.json.
// code  : type digits            word : type letters
// pick  : choose exactly these   order: tap in this order (rep: a button may be used twice)
// sim   : buttons change a state until the goal is true      weigh: two weighings on a scale
// A list of puzzles is solved one after the other. ask = question, o = options, a = answer (option numbers start at 0).
const code = (a, ask, f) => ({ t: 'code', a: String(a), ask, f });
const word = (a, ask, f) => ({ t: 'word', a: a.replace(/ /g, ''), ask, f });
const L = s => Array.isArray(s) ? s : s.split(',').map(v => v.trim());
const pick = (o, a, ask, x) => ({ t: 'pick', o: L(o), a: [].concat(a), ask, ...x });
const order = (o, a, ask, x) => ({ t: 'order', o: L(o), a, ask, ...x });
const rep = (o, a, ask, x) => order(o, a, ask, { rep: 1, ...x });
const sim = (s, show, acts, goal, fail, ask, max) => ({ t: 'sim', s, show, acts, goal, fail, ask, max });
const nums = (a, b, w = '') => Array.from({ length: b - a + 1 }, (_, i) => w + (a + i));

/* fox, hen, corn: 0 = this side, 1 = far side; s = [you, fox, hen, corn] */
const names = ['You', 'Fox', 'Hen', 'Corn'];
const cross = i => s => { if (i && s[i] !== s[0]) return null; const n = [...s]; n[0] = 1 - n[0]; if (i) n[i] = 1 - n[i]; return n; };
const sides = s => { const f = k => names.filter((_, i) => s[i] === k).join(', ') || 'nobody'; return `This side: ${f(0)}. Far side: ${f(1)}.`; };
const lamps = (...k) => s => s.map((v, i) => k.includes(i + 1) ? 1 - v : v);

export const PLAY = {
  1: code(307, 'Set the clock lock.', '_:__'),
  2: code(419, 'Drawer code.'),
  3: pick('Drawer 1, Drawer 2, Drawer 3', 1, 'Which drawer do you open?'),
  4: order(['C (low)', 'E (middle)', 'G (high)'], [0, 2, 1], 'Play the three notes.', { snd: [262, 330, 392] }),
  5: code(105, 'Your patient number.'),
  6: order('Red, Blue, Yellow, White', [2, 1, 3, 0], 'Wire for socket 1, 2, 3 and 4.'),
  7: sim([0, 0], s => `5-litre can: ${s[0]}. 3-litre can: ${s[1]}.`, [
    ['Fill the 5', s => [5, s[1]]], ['Fill the 3', s => [s[0], 3]], ['Empty the 5', s => [0, s[1]]], ['Empty the 3', s => [s[0], 0]],
    ['Pour 5 into 3', s => { const k = Math.min(s[0], 3 - s[1]); return [s[0] - k, s[1] + k]; }], ['Pour 3 into 5', s => { const k = Math.min(s[1], 5 - s[0]); return [s[0] + k, s[1] - k]; }]
  ], s => s[0] === 4, null, 'Leave exactly 4 litres in the 5-litre can.', 14),
  8: rep('Red, Blue, Yellow', [0, 1, 1, 2], 'Two bottles for glass one, then two for glass two.', { alt: [[1, 0, 1, 2], [0, 1, 2, 1], [1, 0, 2, 1]] }),
  9: code(6235, 'Lab door code.'),
  10: sim([1, 1, 1, 1], s => s.map((v, i) => `Lamp ${i + 1} ${v ? 'ON' : 'off'}`).join('. '), [['Switch A', lamps(1, 2)], ['Switch B', lamps(2, 3)], ['Switch C', lamps(3, 4)], ['Switch D', lamps(1, 2, 3)]], s => s.every(v => !v), null, 'Turn all four lamps off.', 8),
  11: order('Mother, Daughter, Father, Son, Fifth plate', [2, 3, 0, 1], 'Plate by the stove, plate across from it, plate at Father\'s left, plate at Father\'s right.'),
  12: pick('MARY, NEIL, OTTO, ANNA', 2, 'Which jar do you break?'),
  13: pick('BOIL, STEAM, FREEZE', 2, 'Press one button.'),
  14: word('HOOK', 'What belongs on the empty place?'),
  15: order('Salt, Bone, Milk, Rust, Rose, Stir right, Stir left', [3, 1, 2, 0, 4, 6], 'Five things in the pot, then stir.'),
  16: pick('Coffee, Eggs, Soup, Pie, Toast', 3, 'Your usual order?'),
  17: code(125, 'Code for the box.'),
  18: pick('10 kg, 20 kg, 25 kg, 35 kg, 40 kg', [1, 2, 3], 'Put exactly three pieces on the plate.'),
  19: pick(nums(1, 6, 'Plate '), 3, 'Which plate is clean?'),
  20: pick(nums(1, 13, 'Chair '), 6, 'Where do you sit?'),
  21: pick(nums(1, 8), 3, 'How many times do you knock?'),
  22: pick(nums(1, 6, 'Door '), 4, 'Which door is safe?'),
  23: pick(nums(1, 7, 'After note '), 5, 'When do you close the piano?'),
  24: [pick('1911, 1922, 1933, 1945, 1955', 3, 'Which barrel is a door?'), code(407, 'Set the tall clock.', '_:__'), code(247, 'Set the kitchen clock.', '_:__'), code(853, 'Set the mirror clock.', '_:__')],
  25: order('Edgar, Ruth, Clara, Tom', [0, 2, 1, 3], 'Close the four pipes in order.'),
  26: [pick('The house with a shadow, The house without a shadow', 0, 'Which house is real?'), code(108, 'Code for the safe.')],
  27: sim([0, 0], s => `Water: ${s[0]} steps. Turns left: ${3 - s[1]}.`, [['Handle A (+3)', s => [s[0] + 3, s[1] + 1]], ['Handle B (+5)', s => [s[0] + 5, s[1] + 1]], ['Handle C (-2)', s => s[0] < 2 ? null : [s[0] - 2, s[1] + 1]]], s => s[0] === 4 && s[1] <= 3, s => s[1] >= 3, 'Raise the water by exactly 4 steps.'),
  28: pick('Ivy, Rose, Mrs. Vale', 2, 'Who was the killer?'),
  29: word('ATTIC', 'The word on the lock.'),
  30: order(['8 candles', 'Empty frame', '3 candles', '9 candles', '5 candles', '6 candles'], [2, 4, 5, 1, 0, 3], 'Hang the pictures from first to last.'),
  31: pick('North, East, South, West', 2, 'Which road do you take?'),
  32: code(4357, 'Dial the number.'),
  33: code(730, 'What does the tower clock show at 4:30?', '_:__'),
  34: code(16, 'Which house do you knock on?'),
  35: pick(nums(1, 9), 3, 'How many people are on the bus?'),
  36: word('LAUGHTER', 'The password.'),
  37: pick(nums(5, 12, ''), 4, 'How many blocks go on the right side?'),
  38: order('Comb, Glass eye, Needle, Clock', [1, 3, 2, 0], 'What do you give to the pawn shop, the tailor, the barber and the butcher?'),
  39: code(57, 'Row, then seat.', 'row _ seat _'),
  40: code(2143, 'Cut the key.'),
  41: rep(['The one that swings left', 'The one that swings right'], [0, 0, 1, 0], 'Four forks. Which lantern do you follow at each one?'),
  42: order('Mirror, Feather, Shell', [1, 2, 0], 'Hang three gifts on the oak.'),
  43: pick('Red, Blue, Green', 1, 'Which bottle is the poison?'),
  44: pick(nums(1, 12, ''), [0, 1, 4, 6, 9, 10], 'Which boards are safe? Choose all of them.'),
  45: order('Full moon, Thin moon, No moon, Half moon', [2, 1, 3, 0], 'Light the four stones.'),
  46: rep('From the left, From the right', [1, 0], 'Where do grab nine and grab ten come from?'),
  47: code(4000, 'The missing number.'),
  48: pick(nums(1, 9, 'Candle '), 5, 'Which candle do you steal?'),
  49: pick('Pump 4, Pump 6, Pump 9', [1, 2], 'Turn on the right pumps.'),
  50: order('Lever: north town, Lever: south town, Low door, Middle door, High door', [4, 3, 2], 'What do you open, and in which order?'),
  51: order('Anna, Beth, Clara, Dora, Eva', [3, 1, 0, 2, 4], 'Touch the angels in order.'),
  52: pick('1902 to 1961, 1931 to 1954, 1950 to 1949, 1888 to 1950', 2, 'Which grave is yours?'),
  53: order('Violin, Boots, Ring', [1, 2, 0], 'What do you give to Anna, to Ben and to Cora?'),
  54: order('0.9 m, 1.8 m, 0.6 m, 1.3 m', [1, 3, 0, 2], 'Coffins from the window to the altar.'),
  55: [word('DEAD', 'I was buried, but I am not...'), word('FACE', 'Come to the light and show your...'), code(37, 'Ring the bell: first count, then second count.')],
  56: code(111221, 'What comes next?'),
  57: order('Acid, Water, Blue salt', [1, 0, 2], 'Mix three bottles.'),
  58: word('LILY', 'Say her name.'),
  59: order('Red, Green, White, Blue, Black', [3, 0, 2], 'Paint the frame, the middle and the handle.'),
  60: word('LILY', 'Who did you leave behind?'),
  61: code(307, 'Your room number.'),
  62: sim([19], s => `You are at door ${s[0]}.`, [['Turn left (-3)', s => [s[0] - 3]], ['Turn right (-5)', s => [s[0] - 5]]], s => s[0] === 0, s => s[0] < 0, 'Reach door 0.'),
  63: pick(nums(1, 12, ''), [0, 2], 'Which buttons do you press together?'),
  64: rep('Forward, Back, Left, Right, Bow', [0, 2, 4, 1, 2, 4], 'Dance six steps.'),
  65: order('Room 307, Your own house, The isolation cell', [1, 2, 0], 'Go through three doors in order.'),
  66: pick('Wheel (1), Horses (3), Cars (4), Mirror maze (6)', [0, 1, 3], 'Choose three rides.'),
  67: pick('Watch shows 3:07 (left hall), Watch shows 3:07 (stairs), Watch shows 8:53 (red arch), Watch shows 3:07 (far wall)', 2, 'Which copy is your real reflection?'),
  68: code(7, 'Tell the children his number.'),
  69: sim([0, 0], s => `Points: ${s[0]}. Bullets left: ${4 - s[1]}.`, [['Duck (7)', s => [s[0] + 7, s[1] + 1]], ['Rabbit (11)', s => [s[0] + 11, s[1] + 1]], ['Doctor (16)', s => [s[0] + 16, s[1] + 1]]], s => s[0] === 50 && s[1] === 4, s => s[1] >= 4, 'Score exactly 50 with four bullets.'),
  70: code(11, 'How many times do you ring the bell?'),
  71: pick(Array.from({ length: 13 }, (_, i) => `${i + 1}: coat blows ${i === 8 ? 'west' : 'east'}`), 8, 'Which scarecrow is alive?'),
  72: rep('Left, Right', [0, 1, 1, 0], 'Four crossings. Which way do you go?'),
  73: sim([0, 0, 0, 0], sides, [['Cross alone', cross(0)], ['Take the fox', cross(1)], ['Take the hen', cross(2)], ['Take the corn', cross(3)]], s => s.every(v => v), s => s[0] !== s[2] && (s[1] === s[2] || s[2] === s[3]), 'Bring all three to the far side.'),
  74: pick('12 teeth, 16 teeth, 24 teeth', 2, 'Which wheel gear do you use?'),
  75: pick(nums(1, 7, 'Seat '), 2, 'Which plate gets the powder?'),
  76: { t: 'weigh', ask: 'Find the heavy piece. You can weigh twice.' },
  77: order('The silent valve, The dripping valve, The steam valve', [1, 2, 0], 'Turn three valves.'),
  78: code(307, 'When do both trains pass together again?', '_:__'),
  79: [rep('Step, Stop', [0, 0, 0, 1], 'One round of the wheels.'), pick('1931, 1935, 1938, 1947', 3, 'Which ticket do you punch?')],
  80: pick('Ada, Bruno, Carl, Dora, Emil, Fay, Gus', 3, 'Who had no bed?'),
  81: pick('Tunnel 1, Tunnel 2, Tunnel 3', 2, 'Which tunnel do you take?'),
  82: pick('10 kg, 20 kg, 25 kg, 35 kg, 40 kg', [0, 2, 4], 'Choose exactly three sacks.'),
  83: pick(['Open the door.', 'Please let me out.', 'I hope you never open.', 'Open, I said, open.'], 2, 'What do you say to the crystals?'),
  84: [pick(['One end of fuse one', 'Both ends of fuse one', 'One end of fuse two', 'Both ends of fuse two'], [1, 2], 'What do you light first?'), pick(['Wait', 'Light the other end of fuse two', 'Put out fuse two'], 1, 'Fuse one is gone. What now?')],
  85: pick(nums(1, 5, 'Pillar '), [2, 4], 'Where do you put two sticks of dynamite?'),
  86: pick('Platform 3, Platform 5, Platform 8, Platform 9', 3, 'Which platform is real?'),
  87: rep(['1: open the side track', '2: close the side track', '3: stop the slow train', '4: let the slow train go'], [0, 2, 1, 0, 3], 'Pull the levers.'),
  88: sim([30], s => `Pressure: ${s[0]}.`, [['Coal (+15)', s => [s[0] + 15]], ['Water (-10)', s => [s[0] - 10]]], s => s[0] === 65, s => s[0] > 70 || s[0] < 0, 'Bring the pressure to exactly 65.', 12),
  89: pick(['Blue ribbon, both shoes', 'Red ribbon, left foot bare', 'Blue ribbon, right foot bare', 'Blue ribbon, left foot bare', 'No ribbon, left foot bare'], 3, 'Which doll is not a doll?'),
  90: [pick('500 degrees, 1000 degrees, 1500 degrees', 1, 'Set the oven.'), pick('Red barrel, Black barrel', 0, 'What do you burn?')],
  91: pick('Step 30, Step 60, Step 90', 1, 'Where do you hide?'),
  92: word('LILY', 'Send the word back.'),
  93: order('North, East, South, West', [0, 1, 3, 2], 'Turn the compass.'),
  94: pick('Container 3, Container 7, Container 10', 1, 'Which container is missing?'),
  95: pick('North, Northeast, East, Southeast, South, Southwest, West, Northwest', 7, 'Where does the beam point when you blow the horn?'),
  96: pick(['Take the stairs up', 'Walk where the rain falls', 'Climb the lamp post', 'Wait for the feather to land'], 1, 'How do you go up?'),
  97: pick('The hall 3:07, The kitchen 3:07, The diner 3:07, The school 3:07, The hotel 3:07, The therapy circle 3:08', 5, 'Which door is real?'),
  98: rep('Forward, Back, Left, Right, Attack', [0, 0, 0, 0, 0], 'Five moves.'),
  99: word('THE NINTH CHAIR IS MINE', 'Read the sentence.', '___ _____ _____ __ ____'),
  100: [pick(['Run to the gate', 'Sit in the ninth chair', 'Give the chair to someone else'], 1, 'The Doctor counts to ten.', { say: { 0: 'You run. You wake up at the front gates again.', 2: 'Someone else sits down. The Doctor hands you his coat.' } }), word('LILY', 'Put the photo in the middle. Say her name.'), code(308, 'Set the lock on the gate.', '_:__')]
};
