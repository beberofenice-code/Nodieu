extends VBoxContainer
## Draws one puzzle and reports right and wrong answers.
signal done
signal wrong(text)
signal sound(n)
signal tone(hz)
var p: Dictionary
var level := 0
var out := Label.new()
var row := HFlowContainer.new()
var foot := HFlowContainer.new()

func btn(t: String, f: Callable, box: Node, main := false) -> Button:
	var b := Button.new(); b.text = t; b.theme_type_variation = "InkButton" if main else "PaperButton"; b.focus_mode = Control.FOCUS_NONE; b.custom_minimum_size.y = 42
	b.pressed.connect(func(): sound.emit("tap"); f.call()); box.add_child(b); return b
func ints(a) -> Array: return Array(a).map(func(v): return int(v))
func mark(b: Button, yes: bool) -> void: b.theme_type_variation = "InkButton" if yes else "PaperButton"

func setup(puzzle: Dictionary, lv: int) -> void:
	p = puzzle; level = lv
	add_theme_constant_override("separation", 8)
	var ask := Label.new(); ask.text = p.ask; ask.theme_type_variation = "PaperBold"; ask.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	out.theme_type_variation = "PaperText"; out.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	for o in [ask, out, row, foot]: add_child(o)
	for o in [row, foot]: o.add_theme_constant_override("h_separation", 6); o.add_theme_constant_override("v_separation", 6)
	match p.t:
		"code": type("1234567890")
		"word": type("ABCDEFGHIJKLMNOPQRSTUVWXYZ")
		"pick": pick()
		"order": order()
		"sim": sim()
		"weigh": weigh()

func type(keys: String) -> void:
	var s := [""]; var answer: String = p.a; var form: String = p.get("f", "") if p.get("f") else "_".repeat(answer.length())
	out.theme_type_variation = "PaperBig"
	var show_it := func():
		var i := 0; var t := ""
		for c in form:
			if c == "_" and i < s[0].length(): t += s[0][i]; i += 1
			else: t += c
		out.text = t if form.contains(":") or keys.length() > 10 and form.contains(" ") else " ".join(t.split(""))
	for c in keys:
		var b := btn(c, func(): if s[0].length() < answer.length(): s[0] += c; show_it.call(), row); b.custom_minimum_size.x = 66 if keys.length() == 10 else 42
	btn("Delete", func(): s[0] = s[0].left(-1); show_it.call(), foot)
	btn("Try it", func():
		if s[0] == answer: done.emit()
		else: s[0] = ""; show_it.call(); wrong.emit(""), foot, true)
	show_it.call()

func pick() -> void:
	out.hide(); var a := ints(p.a); var s := []; var bs := []
	for i in p.o.size():
		bs.append(btn(str(p.o[i]), func():
			if a.size() == 1: s.clear()
			if i in s: s.erase(i)
			else: s.append(i)
			for j in bs.size(): mark(bs[j], j in s), row))
	btn("Try it", func():
		if s.is_empty(): return
		var g := s.duplicate(); g.sort(); a.sort()
		var say = p.get("say")
		if g == a: done.emit()
		else: wrong.emit(str(say.get(str(g[0]), "")) if say else ""), foot, true)

func order() -> void:
	var a := ints(p.a); var good := [a]; var s := []; var bs := []; var rep: bool = p.get("rep", 0) > 0
	if p.get("alt"): for v in p.alt: good.append(ints(v))
	var show_it := func():
		out.text = ", ".join(s.map(func(i): return str(p.o[i]))) if s.size() else "Choose %d in order." % a.size()
		for i in bs.size(): bs[i].disabled = not rep and i in s
	for i in p.o.size():
		bs.append(btn(str(p.o[i]), func():
			if s.size() >= a.size(): return
			if p.get("snd"): tone.emit(float(p.snd[i]))
			s.append(i); show_it.call(), row))
	btn("Undo", func(): s.pop_back(); show_it.call(), foot)
	btn("Try it", func():
		if s in good: done.emit()
		else: s.clear(); show_it.call(); wrong.emit(""), foot, true)
	show_it.call()

## The seven puzzles where buttons change something. Returns the new state, or null when the move is not possible.
static func turn(lv: int, i: int, s: Array):
	match lv:
		7: match i:
			0: return [5, s[1]]
			1: return [s[0], 3]
			2: return [0, s[1]]
			3: return [s[0], 0]
			4: var k := mini(s[0], 3 - s[1]); return [s[0] - k, s[1] + k]
			5: var k := mini(s[1], 5 - s[0]); return [s[0] + k, s[1] - k]
		10:
			var n := s.duplicate()
			for j in [[0, 1], [1, 2], [2, 3], [0, 1, 2]][i]: n[j] = 1 - n[j]
			return n
		27: return null if i == 2 and s[0] < 2 else [s[0] + [3, 5, -2][i], s[1] + 1]
		62: return [s[0] - [3, 5][i]]
		69: return [s[0] + [7, 11, 16][i], s[1] + 1]
		73:
			if i and s[i] != s[0]: return null
			var n := s.duplicate(); n[0] = 1 - n[0]
			if i: n[i] = 1 - n[i]
			return n
		88: return [s[0] + [15, -10][i]]
	return null
static func won(lv: int, s: Array) -> bool:
	match lv:
		7, 27: return s[0] == 4 and (lv == 7 or s[1] <= 3)
		10: return s == [0, 0, 0, 0]
		62: return s[0] == 0
		69: return s == [50, 4]
		73: return s == [1, 1, 1, 1]
		88: return s[0] == 65
	return false
static func dead(lv: int, s: Array) -> bool:
	match lv:
		27: return s[1] >= 3
		62: return s[0] < 0
		69: return s[1] >= 4
		73: return s[0] != s[2] and (s[1] == s[2] or s[2] == s[3])
		88: return s[0] > 70 or s[0] < 0
	return false
static func tell(lv: int, s: Array) -> String:
	match lv:
		7: return "5-litre can: %d. 3-litre can: %d." % s
		10: return ". ".join(range(4).map(func(i): return "Lamp %d %s" % [i + 1, "ON" if s[i] else "off"]))
		27: return "Water: %d steps. Turns left: %d." % [s[0], 3 - s[1]]
		62: return "You are at door %d." % s[0]
		69: return "Points: %d. Bullets left: %d." % [s[0], 4 - s[1]]
		73:
			var side := func(k): var n := range(4).filter(func(i): return s[i] == k).map(func(i): return ["You", "Fox", "Hen", "Corn"][i]); return ", ".join(n) if n.size() else "nobody"
			return "This side: %s. Far side: %s." % [side.call(0), side.call(1)]
		88: return "Pressure: %d." % s[0]
	return ""
func sim() -> void:
	var first := ints(p.s); var s := [first, 0]; var most: int = p.max if p.get("max") else 40
	out.text = tell(level, first)
	for i in p.acts.size():
		btn(p.acts[i], func():
			var n = turn(level, i, s[0])
			if n == null: tone.emit(90.); return
			s[0] = n; s[1] += 1; out.text = tell(level, n)
			if won(level, n): done.emit()
			elif dead(level, n) or s[1] >= most: s[0] = first; s[1] = 0; out.text = tell(level, first); wrong.emit(""), row)
	btn("Start again", func(): s[0] = first; s[1] = 0; out.text = tell(level, first), foot)

func weigh() -> void:
	var side := []; side.resize(9); side.fill(0); var v := {"heavy": randi() % 9, "left": 2, "say": "Tap a piece to put it left, right or away."}; var bs := []
	set_meta("v", v)
	var show_it := func():
		for i in 9: bs[i].text = "%d %s" % [i + 1, ["", "left", "right"][side[i]]]; mark(bs[i], side[i] > 0)
		out.text = "%s Weighings left: %d." % [v.say, v.left]
	for i in 9: var b := btn("", func(): side[i] = (side[i] + 1) % 3; show_it.call(), row); b.custom_minimum_size.x = 76; bs.append(b)
	btn("Weigh", func():
		if side.count(1) == 0 or side.count(1) != side.count(2): v.say = "Put the same number of pieces on each side."
		elif v.left > 0: v.left -= 1; v.say = ["Both sides are equal.", "The left side is heavier.", "The right side is heavier."][side[v.heavy]]
		show_it.call(), foot)
	btn("The left one has the poison", func():
		if side.count(1) != 1: v.say = "Put only the bad piece on the left."; show_it.call()
		elif side.find(1) == v.heavy: done.emit()
		else: v.heavy = randi() % 9; v.left = 2; side.fill(0); v.say = "Tap a piece to put it left, right or away."; show_it.call(); wrong.emit(""), foot, true)
	show_it.call()
