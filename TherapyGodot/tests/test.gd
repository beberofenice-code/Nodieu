extends Node
## Plays the game by itself. godot res://tests/test.tscn -- shots <folder> | rooms <from> <to> | play | puzzles | hunt <level> | host | join <code>
const Zone := preload("res://scripts/zone.gd")
const Puzzle := preload("res://scripts/puzzle.gd")
const Mind := preload("res://scripts/mind.gd")
var g
var bad := 0
func ok(t: String, yes: bool) -> void:
	print("ok   " if yes else "BAD  ", t)
	if not yes: bad += 1
func wait(s: float) -> void: await get_tree().create_timer(s).timeout
func shot(n: String) -> void: await RenderingServer.frame_post_draw; get_viewport().get_texture().get_image().save_png(n)
func _ready() -> void:
	var a := OS.get_cmdline_user_args(); seed(5)
	if a[0] == "rooms": rooms(int(a[1]), int(a[2]))
	elif a[0] == "puzzles": await puzzles()
	elif a[0] == "hunt": hunt(int(a[1]))
	else:
		g = load("res://main.tscn").instantiate(); add_child(g); g.save.max = 1; await wait(.5); await call(a[0], a)
	print("done, bad: ", bad); get_tree().quit(1 if bad else 0)

func touch(i: int, p: Vector2, down: bool) -> void: var e := InputEventScreenTouch.new(); e.index = i; e.position = p; e.pressed = down; get_viewport().push_input(e, true)
func drag(i: int, p: Vector2, rel: Vector2) -> void: var e := InputEventScreenDrag.new(); e.index = i; e.position = p; e.relative = rel; get_viewport().push_input(e, true)
func press(b: Button) -> void: b.pressed.emit()
func opt(t: String) -> bool: # stands still until the action button offers this
	await wait(.1)
	for i in 90:
		if g.act.size() and g.act.t.begins_with(t): return true
		await get_tree().process_frame
	return false

func stand(i: int) -> void: var q: Dictionary = g.zone.h.doors[i]; g.me.p = Vector2(q.x, q.z)
func shots(a: Array) -> void:
	var d: String = a[1] + "/"; await wait(1.5); await shot(d + "g1.png"); g.show_levels(); await wait(.5); await shot(d + "g2.png")
	g.begin(5); await wait(.5); await shot(d + "g3.png"); g.go(); await wait(1.5); await shot(d + "g4.png")
	g.pass_door(0); await wait(1.5); await shot(d + "g4b.png"); g.enter(1); await wait(.6); await shot(d + "g4c.png"); g.cr.z = 1; g.cr.d = -1; var f: Vector2 = g.me.p + Vector2(-sin(g.yaw), -cos(g.yaw)) * 3.; var c: int = g.zone.near(f.x, f.y); g.cr.p = g.zone.at(c); g.cr.md = Mind.STUN; g.cr.still = 9.; g.cr.r = g.yaw; await wait(1.2); await shot(d + "g5.png")
	g.open_sheet(); await wait(.5); await shot(d + "g6.png"); g.close_sheet(); g.jump("catch"); await wait(.6); await shot(d + "g7.png")
	g.begin(int(a[2]) if a.size() > 2 else 46); g.go(); await wait(1.); await shot(d + "g8a.png"); g.enter(0, g.rooms()); await wait(1.); await shot(d + "g8b.png"); g.enter(3); await wait(1.5); await shot(d + "g8.png")

func one(a: Array) -> void: # pictures of mission 1
	g.begin(1); g.go(); g.cr.age = -999.; await wait(1.5); await shot(a[1] + "/m0.png"); g.me.p = Vector2(-.6, -2.2); g.yaw = 0.; await wait(.5); await shot(a[1] + "/m1.png"); g.enter(0, g.rooms()); await wait(1.); await shot(a[1] + "/m2.png")
	for i in [1, 4, 5]: g.enter(i); await wait(1.); await shot(a[1] + "/m%d.png" % (i + 2))
	g.me.p = Vector2(-.5, -3.2); g.yaw = 0.; await wait(.8); await shot(a[1] + "/m8.png"); g.menu(); await wait(.5); await shot(a[1] + "/m9.png")
func tour(a: Array) -> void: # pictures of buildings, hallways and room doors: tour <folder> <yards|halls|doors> <from> <to>
	for i in range(int(a[3]), int(a[4])):
		g.begin(i * 5 + 1 if a[2] != "doors" else i * 9 % 100 + 1); g.go(); g.cr.age = -999.; g.dark = 0.
		if a[2] == "halls": g.enter(0, g.rooms())
		if a[2] == "doors":
			g.enter(i % 4 + 1); var q: Dictionary = g.zone.h.doors[0]; g.yaw = atan2(-q.dx, -q.dz) + .25; g.me.ry = g.yaw + PI
		await wait(.8); await shot("%s/%s%d.png" % [a[1], a[2], i])
func mission1(_a) -> void: # from the street to the end, all inside the Therapy Center
	g.begin(1); g.go(); g.cr.age = -9999.; ok("starts in front of the Therapy Center", g.me.zi == Mind.OUTSIDE and g.zone.h.name == "THERAPY CENTER")
	var q: Dictionary = g.zone.h.doors[0]; touch(0, Vector2(150, 250), true); drag(0, Vector2(150, 180), Vector2(0, -70))
	for i in 160:
		if g.me.zi != Mind.OUTSIDE: break
		g.yaw = atan2(g.me.p.x - q.x, g.me.p.y - q.z); await wait(.05)
	touch(0, Vector2.ZERO, false); await wait(.6); ok("walking into the front door is enough to get inside", g.me.zi == 0)
	for i in g.rooms(): stand(i); ok("door says " + g.L.rooms[i], await opt("Open: " + g.L.rooms[i])); g.use(); await wait(.7); ok("room is inside", not g.zone.out and g.me.zi == i + 1); stand(0); ok("back", await opt("Back to")); g.use(); await wait(.7)
	for i in g.L.at.size():
		g.enter(int(g.L.at[i]) + 1)
		for c in g.zone.clues: if c.k == i: g.me.p = Vector2(c.x, c.z)
		ok("clue %d" % (i + 1), await opt("Read")); g.use()
	g.enter(g.rooms()); q = g.zone.h.lock; g.me.p = Vector2(q.x, q.z); ok("lock is in the " + g.L.rooms[-1], await opt("Open the lock")); g.use()
	for ch in "307": for b in g.ui.w.puzzle.row.get_children(): if b.text == ch: press(b)
	press(g.ui.w.puzzle.foot.get_child(1)); await wait(.3); g.enter(0); stand(g.rooms()); ok("front door opens", await opt("Get out")); g.use(); await wait(.3); ok("mission 1 is finished", g.mode == "end")
func play(_a) -> void:
	g.begin(5); ok("title is shown", g.ui.screens.title.visible); g.go(); var s: Vector2 = get_viewport().get_visible_rect().size
	var p0: Vector2 = g.me.p; var fw := Vector2(-sin(g.yaw), -cos(g.yaw)); touch(0, Vector2(150, 250), true); drag(0, Vector2(150, 190), Vector2(0, -60)); await wait(.8); ok("left thumb walks forward (%.2f m)" % (g.me.p - p0).dot(fw), (g.me.p - p0).dot(fw) > .5)
	var y0: float = g.yaw; touch(1, Vector2(s.x * .6, 150), true); drag(1, Vector2(s.x * .7, 150), Vector2(100, 0)); ok("right thumb turns at the same time", absf(g.yaw - y0 + .62) < .01 and g.walk_finger == 0); touch(1, Vector2.ZERO, false)
	touch(2, g.ui.w.run.get_global_rect().get_center(), true); ok("run button works while walking", g.run_on); touch(2, Vector2.ZERO, false); touch(0, Vector2.ZERO, false); ok("letting go stops", g.stick == Vector2.ZERO)
	ok("starts outside", g.me.zi == Mind.OUTSIDE); stand(0); await wait(.9); ok("and you are in the hallway", g.me.zi == 0 and g.zone.h.doors.size() == g.rooms() + 1)
	stand(g.rooms()); ok("the front door is locked behind you", await opt("It is locked")); stand(0); await wait(.2)
	for i in g.rooms():
		stand(i); ok("door says " + g.L.rooms[i], await opt("Open: " + g.L.rooms[i])); g.use(); await wait(.7); ok("and leads there, with one door", g.me.zi == i + 1 and g.zone.h.doors.size() == 1); stand(0); ok("and back", await opt("Back to the hallway")); g.use(); await wait(.7); ok("to the same door", g.me.p.distance_to(Vector2(g.zone.h.doors[i].x, g.zone.h.doors[i].z)) < 2.)
	for i in g.L.at.size():
		g.enter(int(g.L.at[i]) + 1); g.moving = false
		for c in g.zone.clues: if c.k == i: g.me.p = Vector2(c.x, c.z)
		ok("clue %d can be read" % (i + 1), await opt("Read")); g.use()
	ok("all clues counted", g.cl == (1 << g.L.at.size()) - 1); g.enter(g.rooms()); var q: Dictionary = g.zone.h.lock; g.me.p = Vector2(q.x, q.z); ok("lock can be opened", await opt("Open the lock")); g.use(); ok("sheet is open", g.ui.w.sheet.visible)
	var type := func(t: String): for ch in t: for b in g.ui.w.puzzle.row.get_children(): if b.text == ch: press(b)
	type.call("111"); press(g.ui.w.puzzle.foot.get_child(1)); await wait(.3); ok("a wrong answer calls the creeper", g.cr.md == Mind.HUNT and g.me.wr == 1)
	g.cr.z = -1; type.call("105"); press(g.ui.w.puzzle.foot.get_child(1)); await wait(.3); ok("the right answer opens the way out", g.sv == 1 and not g.sheet_open)
	g.enter(0, 0); stand(g.rooms()); ok("exit can be used", await opt("Get out")); g.use(); await wait(.3); ok("level is finished and the next one is open", g.mode == "end" and g.save.max == 6 and g.ui.screens.end.visible)
	g.begin(6); g.go(); g.enter(0, g.rooms()); g.cr.z = 0; g.cr.d = -1; g.cr.md = Mind.ROAM; g.cr.still = 9.; g.cr.p = g.me.p + Vector2(1.5, 0); await wait(.1); g.strike(); await wait(.2); ok("a strike stuns it", g.cr.md == Mind.STUN)
	g.me.hid = true; await wait(.1); ok("can come out of hiding", await opt("Come out")); g.use(); g.cr.md = Mind.HUNT; g.cr.tg = 1; g.cr.still = 0.; g.cr.p = g.me.p + Vector2(.3, 0); await wait(.5); ok("being caught costs a life", g.lives == 2 and g.me.down); await wait(2.); ok("and you wake up at the start", not g.me.down and g.me.zi == 0); g.menu()

func rooms(a: int, b: int) -> void: # every room loads, and everything in it can be reached
	var levels: Array = JSON.parse_string(FileAccess.get_file_as_string("res://data/levels.json")); var n := 0; var worst := 0
	for lv in range(a, b + 1):
		var k: int = levels[lv - 1].rooms.size(); var clues := 0
		for i in k:
			var t := Time.get_ticks_msec(); var z := Zone.new(); add_child(z); z.setup("%d_%d.bin" % [lv, i], ["a"], .5); worst = maxi(worst, Time.get_ticks_msec() - t); n += 1; clues += z.clues.size()
			var from := Vector2(z.h.doors[0].x, z.h.doors[0].z); var goals: Array = z.h.clues + z.h.hides; if z.h.doors.size() != 1: ok("level %d room %d has one door" % [lv, i], false)
			if i == k - 1: goals.append(z.h.lock)
			for q in goals:
				if q == null: ok("level %d room %d has everything" % [lv, i], false); continue
				var way := z.next_step(from, Vector2(q.x, q.z))
				if way.is_empty() or way[-1].distance_to(Vector2(q.x, q.z)) > 1.2: ok("level %d room %d: reach %s" % [lv, i, q], false)
			z.free()
		if clues != levels[lv - 1].clues.size(): ok("level %d has all clues" % lv, false)
	for ar in range((a - 1) / 5, (b - 1) / 5 + 1): for f in ["yard%d.bin" % ar, "hall%d_4.bin" % ar, "hall%d_5.bin" % ar, "hall%d_6.bin" % ar]:
		var z := Zone.new(); add_child(z); z.setup(f, [], 0.); var from: Vector2 = Vector2(z.h.start.x, z.h.start.z) if z.h.start else Vector2(z.h.doors[0].x, z.h.doors[0].z)
		for q in z.h.doors: var way := z.next_step(from, Vector2(q.x, q.z)); if from.distance_to(Vector2(q.x, q.z)) > .4 and (way.is_empty() or way[-1].distance_to(Vector2(q.x, q.z)) > .5): ok("%s: reach %s" % [f, q], false)
		z.free()
	print("rooms ", n, ", slowest ", worst, " ms")

func puzzles() -> void: # every one of the 100 levels can be solved with its own buttons
	var levels: Array = JSON.parse_string(FileAccess.get_file_as_string("res://data/levels.json")); var n := 0
	for L in levels: for p in L.play:
		var z := Puzzle.new(); add_child(z); var got := [0, 0]; z.done.connect(func(): got[0] += 1); z.wrong.connect(func(_t): got[1] += 1); z.setup(p, int(L.n)); var b := z.row.get_children(); var go: Button = z.foot.get_child(z.foot.get_child_count() - 1)
		match p.t:
			"code", "word":
				press(go)
				for ch in p.a: for o in b: if o.text == ch: press(o)
				press(go)
			"pick":
				for i in p.a if p.a is Array else [p.a]: press(b[int(i)])
				press(go)
			"order":
				for i in p.a: press(b[int(i)])
				press(go)
			"sim": for i in solve(int(L.n), Array(p.s).map(func(v): return int(v)), p.acts.size()): press(b[i])
			"weigh":
				var v: Dictionary = z.get_meta("v"); press(go); press(b[v.heavy]); press(go)
		n += 1
		if got[0] != 1 or got[1] != (1 if p.t in ["code", "word"] else 0): ok("level %d puzzle %s: right %d, wrong %d" % [L.n, p.t, got[0], got[1]], false)
		z.free()
	print("puzzles ", n)
func solve(lv: int, s: Array, n: int) -> Array:
	var seen := {s: []}; var todo := [s]
	while todo.size():
		var c: Array = todo.pop_front()
		for i in n:
			var q = Puzzle.turn(lv, i, c)
			if q == null or seen.has(q): continue
			seen[q] = seen[c] + [i]
			if Puzzle.won(lv, q): return seen[q]
			if not Puzzle.dead(lv, q) and seen.size() < 5000: todo.append(q)
	return []

func hunt(lv: int) -> void: # how often it finds somebody who stands still for 100 seconds, and somebody who hides
	var levels: Array = JSON.parse_string(FileAccess.get_file_as_string("res://data/levels.json")); var k: int = levels[lv - 1].rooms.size(); var z := Zone.new(); add_child(z); z.setup("%d_1.bin" % lv, ["a"], .5)
	for hid in [false, true]:
		var n := 0
		for r in 12:
			var m := Mind.new(lv, k, false); m.z = 2; m.d = 0; m.md = Mind.ROAM; var c := z.any_free(); var a := {"id": 1, "zi": 2, "p": c, "wr": 0, "ht": 0, "hid": hid, "down": false, "out": false, "light": true, "run": false, "busy": false}
			for i in 1000:
				m.step(.1, [a], z if m.z == 2 else null, true, false)
				if not z.open(m.p.x, m.p.y) and m.z == 2 and m.d < 0 and z.near(m.p.x, m.p.y) >= 0 and z.at(z.near(m.p.x, m.p.y)).distance_to(m.p) > .6: ok("level %d: creeper stays on the floor" % lv, false); break
				if m.md == Mind.EAT: n += 1; break
		print("level ", lv, " hidden " if hid else " standing ", n, "/12")
		if hid: ok("a hidden player is not found", n == 0)

func host(_a) -> void:
	g.net.fixed = "127.0.0.1"
	print(g.net.make()); print("CODE ", g.net.code); for i in 200: if g.net.others.is_empty(): await wait(.1)
	ok("a second player joined", g.net.others.size() == 1); g.begin(9); g.go(); g.enter(0, g.rooms()); await wait(3.); ok("the other player is in the same level", g.team().size() == 1); g.cl = 1; g.me.p = g.me.p; await wait(1.); g.cr.md = Mind.EAT; g.cr.z = 0; g.cr.d = -1; g.cr.prey = g.team()[0].id; g.cr.count += 1; g.cr.still = 1.; await wait(1.); ok("the other player is down", g.team()[0].down)
	g.me.p = g.team()[0].p; g.me.p.x += .2; ok("help is offered", await opt("Hold: help")); g.act.f.call(); await wait(1.); ok("the other player is up", not g.team()[0].down); g.solved(); g.cr.z = -1; g.cr.age = -99.; g.me.out = true; await wait(3.); ok("both got out", g.mode == "end"); await wait(1.); g.begin(10); g.go(); await wait(2.); ok("next level together", g.team().size() == 1); await wait(1.5)
func join(a: Array) -> void:
	g.net.fixed = "127.0.0.1"
	print(g.net.join(a[1])); g.save.ch = 1; g.set_hero(); await wait(2.); ok("connected", g.net.linked()); g.begin(3); ok("only the host starts a level", g.lv != 3); for i in 60: if g.mode != "play": await wait(.1)
	ok("follows the host", g.mode == "play" and g.lv == 9); g.go(); g.enter(0, 0); for i in 60: if g.cl == 0: await wait(.05)
	ok("sees the clue of the team", g.cl == 1); for i in 100: if g.sv == 0: await wait(.05)
	ok("sees the open lock", g.sv == 1); g.me.out = true; for i in 60: if g.mode != "end": await wait(.05)
	ok("finished too", g.mode == "end"); for i in 80: if g.lv != 10: await wait(.05)
	ok("goes on to the next level", g.lv == 10 and g.mode == "play"); await wait(4.)
