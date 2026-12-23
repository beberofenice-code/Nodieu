extends Node3D
## Therapy: the game. Rules of a level, the player, the camera, scares and the screens.
const Pack := preload("res://scripts/pack.gd")
const Zone := preload("res://scripts/zone.gd")
const Actor := preload("res://scripts/actor.gd")
const Mind := preload("res://scripts/mind.gd")
const Net := preload("res://scripts/net.gd")
const Puzzle := preload("res://scripts/puzzle.gd")
const Round := preload("res://scripts/round.gd")
const SAVE := "user://therapy.cfg"
var levels: Array
var save := {"max": 1, "ch": 0, "quiet": false, "all": false}
var net := Net.new()
var snd := preload("res://scripts/sound.gd").new()
var ui := preload("res://scripts/ui.gd").new()
var cam := Camera3D.new()
var ink := ShaderMaterial.new()
var spot := SpotLight3D.new()
var spot2 := SpotLight3D.new()
var zone: Zone
var cr := Mind.new()
var cr_at := Vector2.ZERO        # where the creeper is drawn
var cr_turn := 0.
var cr_sp := 0.
var cr_node := Actor.new()
var ghost := Actor.new()         # for jump scares
var hero: Actor
var mates := {}
# the level
var mode := "menu"
var lv := 1
var rn := 0
var L := {}
var cl := 0
var sv := 0
var lives := 3
var moving := false
var ended := false
var step := 0
var tries := 0
var sheet_open := false
var waiting := false
var paused := false
# feelings
var time := 0.
var fear := 0.
var blood := 0.
var dark := 0.
var scare := 0.
var scare_kind := ""
var glimpse := 0.
var calm := 25.
var flick := 0.
var heart := 0.
var say_t := 0.
var step_s := 1.
var breath := 3.
var last_md := -1
var last_z := -2
var last_catch := 0
var parts := []
# me
var me := {"id": 1, "ch": 0, "zi": 0, "p": Vector2.ZERO, "y": 0., "ry": 0., "sp": 0., "hid": false, "down": false, "light": true, "run": false, "busy": false, "out": false, "wr": 0, "ht": 0, "rv": [0, 0]}
var strike_t := 0.
var cool := 0.
var wind := 5.
var puff := 0.
var foot := 0.
var last_rv := 0
var yaw := 0.
var pitch := -.12
var dist := 2.4
var side := 1.
# touch
var stick := Vector2.ZERO
var walk_finger := -1
var look_finger := -1
var knob := Vector2.ZERO
var run_on := false
var holding := false
var hold_t := 0.
var act := {}
var pads: Array = []
var slow := 0.
var scale3d := 1.

func _ready() -> void:
	levels = JSON.parse_string(FileAccess.get_file_as_string("res://data/levels.json"))
	var c := ConfigFile.new()
	if c.load(SAVE) == OK: for k in save: save[k] = c.get_value("game", k, save[k])
	save.max = clampi(save.max, 1, 100); save.ch = clampi(save.ch, 0, 2)
	net.name = "Net"; add_child(net); add_child(snd); add_child(ui); net.changed.connect(func(): together())
	cam.fov = 62.; cam.near = .08; cam.far = 160.; add_child(cam); cam.make_current()
	var im := Image.create(256, 256, false, Image.FORMAT_L8); var rnd := RandomNumberGenerator.new(); rnd.seed = 7
	for i in 65536: im.set_pixel(i % 256, i / 256, Color.from_hsv(0, 0, rnd.randf()))
	ink.shader = preload("res://shaders/ink.gdshader"); ink.set_shader_parameter("tz", ImageTexture.create_from_image(im)); ink.render_priority = 100
	var quad := MeshInstance3D.new(); var qm := QuadMesh.new(); qm.size = Vector2(2, 2); quad.mesh = qm; quad.material_override = ink; quad.extra_cull_margin = 16000.; quad.position.z = -1.; quad.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_OFF; cam.add_child(quad)
	for s in [spot, spot2]: s.spot_range = 22.; s.spot_angle = 32.; s.spot_attenuation = 1.1; s.spot_angle_attenuation = .8; s.shadow_enabled = false; add_child(s)
	add_child(cr_node); add_child(ghost); cr_node.setup(3); ghost.setup(3); cr_node.hide(); ghost.hide()
	fit(); get_viewport().size_changed.connect(fit); quiet(); set_hero(); build(); menu()

func keep() -> void:
	var c := ConfigFile.new()
	for k in save: c.set_value("game", k, save[k])
	c.save(SAVE)
func fit() -> void: # not more than about 1.1 million pixels, and fewer when the phone is slow
	var s := Vector2(get_window().size); get_viewport().scaling_3d_scale = clampf(minf(1., sqrt(1.15e6 / maxf(1., s.x * s.y))) * scale3d, .25, 1.)
func quiet() -> void: AudioServer.set_bus_mute(0, save.quiet); for n in ["snd", "snd2"]: if ui.w.has(n): ui.w[n].text = "Sound: off" if save.quiet else "Sound: on"
func set_hero() -> void:
	if hero: hero.queue_free()
	me.ch = save.ch; hero = Actor.new(); add_child(hero); hero.setup(me.ch)

# ---------- screens ----------
func build() -> void:
	var m := ui.screen("menu", Color.TRANSPARENT); var shade := TextureRect.new(); var gt := GradientTexture2D.new(); var g := Gradient.new(); g.colors = [Color(ui.INK, .92), Color(ui.INK, 0.)]; g.offsets = [.35, 1.]; gt.gradient = g; shade.texture = gt; shade.expand_mode = TextureRect.EXPAND_IGNORE_SIZE; shade.set_anchors_preset(Control.PRESET_FULL_RECT); shade.anchor_right = .55; m.add_child(shade)
	var v := ui.column(m); v.anchor_right = 0.; v.offset_right = 440; ui.label("Therapy", "Big", v, "", false); ui.label("100 levels. One thing that hunts you.", "Hud", v)
	var cast := ui.line(v)
	for i in 3: ui.button(Actor.CAST[i].name, cast, func(): save.ch = i; keep(); set_hero(); show_cast(), "cast%d" % i)
	ui.label("", "Small", v, "castline"); var gl := ui.line(v); ui.button("Play", gl, func(): begin(save.max), "go", "MainButton")
	var l := ui.line(v); ui.button("Levels", l, show_levels); ui.button("Play together", l, func(): ui.w.mates.visible = not ui.w.mates.visible; together()); ui.button("", l, func(): save.quiet = not save.quiet; keep(); quiet(), "snd")
	var ma := VBoxContainer.new(); v.add_child(ma); ui.w.mates = ma; ma.hide(); var j := ui.line(ma); ui.w.join = j
	ui.button("Make a room", j, func(): ui.w.netmsg.text = net.make(); together(), "make"); var code := LineEdit.new(); code.max_length = 4; code.placeholder_text = "CODE"; code.custom_minimum_size = Vector2(92, 42); j.add_child(code); ui.w.codein = code
	ui.button("Join", j, func(): ui.w.netmsg.text = net.join(code.text.strip_edges()); together())
	var pa := ui.line(ma); ui.w.party = pa; ui.label("", "Hud", pa, "crew").custom_minimum_size.x = 330; ui.button("Leave", pa, func(): net.leave(); together()); ui.label("", "Small", ma, "netmsg"); ui.label("Jump scares, blood and loud sounds. Version %s" % ProjectSettings.get_setting("application/config/version"), "Small", v)
	var s := ui.screen("levels", ui.INK); v = ui.column(s); var h := ui.line(v); ui.label("Levels", "Head", h, "", false).size_flags_horizontal = Control.SIZE_EXPAND_FILL
	ui.button("", h, func(): save.all = not save.all; keep(); show_levels(), "all"); ui.button("Back", h, menu)
	var sc := ScrollContainer.new(); sc.size_flags_vertical = Control.SIZE_EXPAND_FILL; sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED; v.add_child(sc); var gr := GridContainer.new(); gr.columns = 3; gr.size_flags_horizontal = Control.SIZE_EXPAND_FILL; gr.add_theme_constant_override("h_separation", 14); gr.add_theme_constant_override("v_separation", 18); sc.add_child(gr); ui.w.areas = gr
	var t := ui.screen("title", Color(ui.INK, .85)); v = ui.column(t, 80, -80); ui.label("", "Hud", v, "t_n"); ui.label("", "Big", v, "t_title"); ui.label("", "Hud", v, "t_goal"); ui.label("", "Small", v, "t_note"); ui.label("Tap to start", "Small", v); t.gui_input.connect(func(e): if e is InputEventMouseButton and e.pressed: go()); v.mouse_filter = Control.MOUSE_FILTER_IGNORE
	var e := ui.screen("end", Color(ui.INK, .85)); v = ui.column(e, 80, -80); ui.label("", "Big", v, "e_head"); ui.label("", "Hud", v, "e_text"); ui.label("", "Hud", v, "e_more"); l = ui.line(v); ui.button("", l, func(): begin(lv if waiting else lv + 1), "next", "MainButton"); ui.button("Menu", l, menu)
	var hu := Control.new(); hu.set_anchors_preset(Control.PRESET_FULL_RECT); hu.mouse_filter = Control.MOUSE_FILTER_IGNORE; ui.root.add_child(hu); ui.w.hud = hu; hu.draw.connect(func(): if walk_finger >= 0: hu.draw_arc(knob, 52, 0, TAU, 48, Color(ui.PALE, .5), 2., true); hu.draw_circle(knob + stick * 34., 23, Color(ui.PALE, .7)))
	var tl := VBoxContainer.new(); tl.position = Vector2(14, 8); tl.add_theme_constant_override("separation", 0); tl.mouse_filter = Control.MOUSE_FILTER_IGNORE; hu.add_child(tl); ui.label("", "HudHead", tl, "where", false); ui.label("", "Hud", tl, "goal", false); ui.label("", "Hud", tl, "lives", false)
	pad("Pause", 1, 0, Vector2(-12, 10), 58, func(): pause(true)); pad("Light", 1, 1, Vector2(-22, -110), 58, func(): me.light = not me.light; snd.play("tap"), "lamp"); pad("Run", 1, 1, Vector2(-112, -14), 74, func(): run_on = not run_on, "run"); pad("Strike", 1, 1, Vector2(-14, -14), 88, strike, "hit")
	var a := pad("", .5, 1, Vector2(0, -22), 54, func(): holding = true; use(), "act"); a.bar = true; a.up.connect(func(): holding = false)
	var sy := ui.label("", "PaperText", hu, "say"); sy.add_theme_stylebox_override("normal", ui.box(ui.PAPER)); sy.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER; sy.hide()
	var ps := ui.screen("pause", Color(ui.INK, .88)); v = ui.column(ps, 80, -80); ui.label("Paused", "Big", v, "", false); l = ui.line(v); ui.button("Keep going", l, func(): pause(false), "", "MainButton"); ui.button("", l, func(): save.quiet = not save.quiet; keep(); quiet(), "snd2"); ui.button("Leave level", l, menu); ui.label("Left thumb walks. Right thumb looks around.", "Small", v)
	var sh := PanelContainer.new(); sh.add_theme_stylebox_override("panel", ui.box(ui.PAPER, ui.RED, 1, 0, 20, 14)); sh.set_anchors_preset(Control.PRESET_FULL_RECT); sh.offset_left = 10; sh.offset_right = -10; sh.offset_top = 10; sh.offset_bottom = -10; ui.root.add_child(sh); ui.w.sheet = sh; sh.hide(); sc = ScrollContainer.new(); sc.horizontal_scroll_mode = ScrollContainer.SCROLL_MODE_DISABLED; sh.add_child(sc)
	v = VBoxContainer.new(); v.size_flags_horizontal = Control.SIZE_EXPAND_FILL; sc.add_child(v); h = ui.line(v); ui.label("", "PaperHead", h, "s_title").size_flags_horizontal = Control.SIZE_EXPAND_FILL; ui.button("Step back", h, close_sheet, "", "InkButton")
	h = ui.line(v); h.add_theme_constant_override("separation", 26); var c1 := VBoxContainer.new(); var c2 := VBoxContainer.new()
	for q in [c1, c2]: q.size_flags_horizontal = Control.SIZE_EXPAND_FILL; q.size_flags_stretch_ratio = 1. if q == c1 else 1.15; h.add_child(q)
	ui.label("", "PaperText", c1, "s_text"); var cv := VBoxContainer.new(); c1.add_child(cv); ui.w.s_clues = cv; ui.label("", "PaperMsg", c2, "s_msg"); var pl := VBoxContainer.new(); c2.add_child(pl); ui.w.s_play = pl; ui.button("Show me the answer", c2, func(): ui.w.s_msg.text = L.solution, "answer", "PaperButton")
	var fd := ColorRect.new(); fd.color = Color("050608"); fd.set_anchors_preset(Control.PRESET_FULL_RECT); fd.mouse_filter = Control.MOUSE_FILTER_IGNORE; fd.modulate.a = 0.; ui.add_child(fd); ui.w.fade = fd; quiet()
func pad(t: String, ax: float, ay: float, off: Vector2, s: float, f: Callable, n := "") -> Round:
	var b := Round.new(); b.text = t; b.anchor_left = ax; b.anchor_right = ax; b.anchor_top = ay; b.anchor_bottom = ay; var x := off.x - s if ax == 1. else off.x; var y := off.y - s if ay == 1. else off.y
	b.offset_left = x; b.offset_right = x + s; b.offset_top = y; b.offset_bottom = y + s; b.down.connect(f); ui.w.hud.add_child(b); pads.append(b)
	if n: ui.w[n] = b
	return b
func show_cast() -> void:
	for i in 3: ui.w["cast%d" % i].theme_type_variation = "OnButton" if i == save.ch else "Button"
	ui.w.castline.text = Actor.CAST[save.ch].line
func show_levels() -> void:
	ui.w.all.text = "All levels open (testing): %s" % ("on" if save.all else "off"); var top: int = 100 if save.all else save.max; var gr: GridContainer = ui.w.areas
	for c in gr.get_children(): c.queue_free()
	for a in 20:
		var v := VBoxContainer.new(); v.size_flags_horizontal = Control.SIZE_EXPAND_FILL; gr.add_child(v); var im := Image.new(); im.load_webp_from_buffer(FileAccess.get_file_as_bytes("res://data/covers/%d.bin" % (a + 1))); var r := TextureRect.new(); r.texture = ImageTexture.create_from_image(im); r.expand_mode = TextureRect.EXPAND_IGNORE_SIZE; r.stretch_mode = TextureRect.STRETCH_KEEP_ASPECT_COVERED; r.custom_minimum_size.y = 108; r.mouse_filter = Control.MOUSE_FILTER_IGNORE; v.add_child(r); r.modulate.a = 1. if a * 5 < top else .35
		ui.label(levels[a * 5].area, "HudHead", v, "", false); var h := ui.line(v)
		for i in range(a * 5 + 1, a * 5 + 6): var b := ui.button(str(i), h, func(): begin(i)); b.disabled = i > top; b.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	ui.show_only("levels")
func together() -> void:
	if not ui.w.has("party"): return
	ui.w.party.visible = net.on(); ui.w.join.visible = not net.on()
	if net.on():
		var n := [Actor.CAST[me.ch].name]
		for o in net.others.values(): n.append(Actor.CAST[o.ch].name)
		ui.w.crew.text = "Room code %s. %s: %s. %s" % [net.code, "1 player" if n.size() == 1 else "%d players" % n.size(), ", ".join(n), "You choose the level." if net.host() else ("The host chooses the level." if net.linked() else "Connecting...")]
func say(t: String, s := 3.5) -> void: ui.w.say.text = t; ui.w.say.show(); say_t = s
func menu() -> void:
	close_sheet(); mode = "menu"; paused = false; moving = false; ended = false; L = {}; load_zone("menu.bin", []); lv = 1; clear_parts()
	for k in ["hid", "down", "out", "busy"]: me[k] = false
	me.p = Vector2(.55, 5.2); me.y = 0.; blood = 0.; dark = 0.; fear = 0.; scare = 0.; glimpse = 0.; cr = Mind.new(); ui.w.hud.hide(); ui.w.go.text = "Continue: level %d" % save.max if save.max > 1 else "Play"; ui.show_only("menu"); show_cast(); together()
func pause(on: bool) -> void:
	if mode != "play" or (on and (sheet_open or moving)): return
	paused = on; let_go(); ui.show_only("pause" if on else "")

# ---------- a level ----------
func rooms() -> int: return L.rooms.size()
func big() -> bool: return L.type == "Boss" or L.type == "Final"
func load_zone(file: String, names: Array) -> void:
	if zone: remove_child(zone); zone.queue_free()
	zone = Zone.new(); add_child(zone); zone.setup(file, names, lv / 100. if names.size() else 0.)
	ink.set_shader_parameter("paper", Vector3(zone.h.paper[0], zone.h.paper[1], zone.h.paper[2])); ink.set_shader_parameter("fog", zone.h.fog); ink.set_shader_parameter("is_out", zone.h.out); ink.set_shader_parameter("rain", zone.h.rain)
func area() -> int: return (lv - 1) / 5
func enter(z: int, door := 0) -> void: # z: 0 the hallway, 1 and up the rooms, OUTSIDE the street in front of the building
	clear_parts(); me.zi = z
	if z == Mind.OUTSIDE: load_zone("yard%d.bin" % area(), ["ENTRANCE"]); ui.w.where.text = zone.h.name.capitalize()
	elif z == 0: load_zone("hall%d_%d.bin" % [area(), rooms()], L.rooms + ["WAY OUT"]); ui.w.where.text = "Hallway"
	else: load_zone("%d_%d.bin" % [lv, z - 1], ["HALLWAY"]); ui.w.where.text = L.rooms[z - 1]
	var j := 0
	for c in L.at.size(): if int(L.at[c]) == z - 1 and j < zone.clues.size(): zone.clues[j].k = c; j += 1
	var at: Dictionary = zone.h.doors[door]; var out := Vector2(at.dx, at.dz); me.p = Vector2(at.x, at.z); var s := .25
	while s < (3. if zone.out else 1.7) and zone.open(at.x - out.x * s, at.z - out.y * s): me.p = Vector2(at.x, at.z) - out * s; s += .25
	if zone.h.start: me.p = zone.at(zone.near(zone.h.start.x, zone.h.start.z)); out = -out
	me.y = zone.y(me.p.x, me.p.y); me.ry = atan2(-out.x, -out.y); yaw = clearest(me.ry + PI); pitch = -.12; dist = .6; glimpse = 0.; cr.way.clear(); cr_node.hide()
func clearest(a: float) -> float: # looks into the room, with space for the camera behind the player
	var best := a; var bd := 0.
	for o in [0., .5, -.5, 1., -1., 1.5, -1.5, 2.2, -2.2]:
		var d := 0.
		while d < 2. and not zone.block(me.p.x + sin(a + o) * (d + .3), me.p.y + cos(a + o) * (d + .3)): d += .1
		if d >= 1.6: return a + o
		if d > bd: bd = d; best = a + o
	return best
func begin(n: int, run := -1) -> void:
	if not net.host() and run < 0: say("The host chooses the level."); return
	close_sheet(); lv = clampi(n, 1, 100); L = levels[lv - 1]; rn = run if run >= 0 else randi() % 1000000 + 1; cl = 0; sv = 0; lives = 3; tries = 0; ended = false; waiting = false; paused = false; blood = 0.; dark = 1.2; calm = 25.; last_z = -2; last_catch = 0; scare = 0.; run_on = false; cool = 0.; say_t = 0.
	for k in ["hid", "down", "out", "busy"]: me[k] = false
	me.rv = [0, 0]; me.light = true; wind = Actor.CAST[me.ch].stamina; cr = Mind.new(lv, rooms(), big()); mode = "play"; enter(Mind.OUTSIDE); moving = true
	ui.w.t_n.text = "Level %d" % lv; ui.w.t_title.text = L.title; ui.w.t_goal.text = L.goal; ui.w.t_note.text = "%d rooms. %d %s.%s" % [rooms(), L.clues.size(), "clue" if L.clues.size() == 1 else "clues", " It is already awake." if big() else ""]; ui.w.hud.hide(); ui.show_only("title")
	var r := rn; await get_tree().create_timer(5.2).timeout
	if rn == r: go()
func go() -> void:
	if mode != "play" or not moving or not ui.screens.title.visible: return
	moving = false; ui.show_only(""); ui.w.hud.show(); hud()
	if lv == 1: say("Walk through the open front door. Every room has its own door in the hallway.", 4)
func hud() -> void:
	var n: int = L.clues.size(); var got := 0
	for i in n: got += cl >> i & 1
	ui.w.goal.text = "The front door is open. Get out." if sv else "Go in through the front door" if me.zi == Mind.OUTSIDE else ("Clues %d of %d" % [got, n] if got < n else "Open the lock: %s" % L.rooms[rooms() - 1]); ui.w.lives.text = "" if net.on() else "Lives %d" % lives
func pass_door(to: int) -> void:
	if moving: return
	moving = true; say_t = 0.; snd.play("door"); let_go(); var r := rn; var tw := create_tween(); tw.tween_property(ui.w.fade, "modulate:a", 1., .2); await tw.finished
	if mode == "play" and rn == r: enter(to, 0 if to > 0 else (me.zi - 1 if me.zi != Mind.OUTSIDE else rooms())); hud(); moving = false
	create_tween().tween_property(ui.w.fade, "modulate:a", 0., .25)
func opened() -> void: sv = 1; close_sheet(); hud(); say("The lock is open. Go back to the hallway and out through the front door.", 6); snd.play("good"); cr.t = minf(cr.t, 2.)
func solved() -> void: tries = 0; opened(); me.wr += 1
func complete() -> void:
	ended = true; mode = "end"; close_sheet()
	if lv >= save.max and lv < 100: save.max = lv + 1; keep()
	ui.w.e_head.text = "You beat it." if L.type == "Boss" else "You got out."; ui.w.e_text.text = L.solution; ui.w.e_more.text = ("You leave, and you remember her." if lv == 100 else "You found: %s" % ", ".join(L.gives)) + ("\nA letter is written on your hand: %s" % L.letter if L.letter else ""); finish(false, lv < 100, "Level %d" % (lv + 1)); snd.play("good")
func failed() -> void: ended = true; mode = "end"; close_sheet(); ui.w.e_head.text = "It is full now."; ui.w.e_text.text = "The Creeper was hollow. It is not hollow any more."; ui.w.e_more.text = "Level %d: %s" % [lv, L.title]; finish(true, true, "Try again")
func finish(again: bool, more: bool, t: String) -> void: waiting = again; cr_node.hide(); ui.w.hud.hide(); ui.w.next.visible = more; ui.w.next.disabled = not net.host(); ui.w.next.text = t if net.host() else "Waiting for the host"; ui.show_only("end")

# ---------- the puzzle sheet ----------
func open_sheet() -> void:
	sheet_open = true; step = 0; me.busy = true; let_go(); ui.w.sheet.show(); ui.w.s_title.text = L.title; ui.w.s_text.text = L.puzzle; list_clues(); ask(); snd.play("paper")
func list_clues() -> void:
	for c in ui.w.s_clues.get_children(): c.queue_free()
	for i in L.clues.size(): ui.label("•  " + L.clues[i] if cl >> i & 1 else "•  Not found yet. Look in: %s" % L.rooms[int(L.at[i])], "PaperText" if cl >> i & 1 else "PaperNo", ui.w.s_clues)
func ask() -> void:
	for c in ui.w.s_play.get_children(): c.queue_free()
	var n: int = L.play.size(); ui.w.s_msg.text = "Part %d of %d" % [step + 1, n] if n > 1 else ""; ui.w.answer.visible = tries >= 3; var z := Puzzle.new(); ui.w.s_play.add_child(z); ui.w.puzzle = z
	z.sound.connect(func(s): snd.play(s)); z.tone.connect(snd.tone); z.setup(L.play[step], lv)
	z.done.connect(func():
		step += 1
		if step < n: snd.play("good"); ask()
		else: solved(), CONNECT_DEFERRED)
	z.wrong.connect(func(t): tries += 1; me.wr += 1; snd.play("bad"); ui.w.s_msg.text = (t + " " if t else "Wrong. ") + "It heard you."; dark = maxf(dark, .8); ui.w.answer.visible = tries >= 3)
func close_sheet() -> void:
	if sheet_open: sheet_open = false; me.busy = false; ui.w.sheet.hide()

# ---------- being caught, helping, fighting ----------
func jump(kind: String) -> void: scare = 1.5 if kind == "catch" else .6; scare_kind = kind; snd.play("scream", 1. if kind == "catch" else .85); Input.vibrate_handheld(400 if kind == "catch" else 120)
func team() -> Array: return net.others.values().filter(func(o): return o.play and o.lv == lv and o.rn == rn) if net.on() else []
func caught() -> void:
	close_sheet(); me.hid = false; jump("catch"); snd.play("gore"); blood = 1.; splat(me.p, 26); me.down = true
	if team().size(): say("You are down. A teammate can help you up.", 6); return
	lives -= 1; hud(); var r := rn; await get_tree().create_timer(1.7).timeout
	if mode != "play" or rn != r: return
	if lives <= 0: failed()
	else: me.down = false; dark = 1.2; enter(0, rooms()); say("You wake up at the front door. %s" % ("One life left." if lives == 1 else "%d lives left." % lives), 5)
func strike() -> void:
	if cool > 0. or me.hid or me.down or me.busy or mode != "play" or moving: return
	strike_t = 1.; cool = Actor.CAST[me.ch].strike; snd.play("strike")
	if cr.z == me.zi and cr.d < 0 and cr.md != Mind.EAT and cr_at.distance_to(me.p) < 2.5: me.ry = atan2(cr_at.x - me.p.x, cr_at.y - me.p.y); me.ht += 1; snd.play("hit"); splat(cr_at, 16); say("It is hurt. Run.", 2.5)
func splat(at: Vector2, n: int) -> void:
	var y := zone.y(at.x, at.y)
	for i in n:
		var b := MeshInstance3D.new(); var s := SphereMesh.new(); s.radial_segments = 6; s.rings = 3; s.radius = 1.; s.height = 2.; b.mesh = s; var m := StandardMaterial3D.new(); m.albedo_color = Color(.85, .1, .1); b.material_override = m; b.scale = Vector3.ONE * randf_range(.02, .07); b.position = Vector3(at.x, y + 1.1, at.y); add_child(b); parts.append({"m": b, "v": Vector3(randf_range(-2, 2), randf_range(1, 4), randf_range(-2, 2)), "y": y, "t": 14.})
func clear_parts() -> void:
	for q in parts: q.m.queue_free()
	parts.clear()

# ---------- what can I do here ----------
func options() -> Dictionary:
	if moving or me.down or me.out or me.busy: return {}
	if me.hid: return {"t": "Come out", "f": func(): me.hid = false; snd.play("door", .4)}
	var near := func(q, r: float) -> bool: return q != null and Vector2(q.x, q.z).distance_to(me.p) < r
	for a in team(): if a.down and a.zi == me.zi and a.p.distance_to(me.p) < 1.6: return {"t": "Hold: help %s" % Actor.CAST[a.ch].name, "hold": Actor.CAST[me.ch].fix, "f": func(): me.rv = [a.id, randi() % 100000]; snd.play("good")}
	for c in zone.clues: if not cl >> c.k & 1 and near.call(c, 1.35): return {"t": "Read", "f": func(): read(c.k)}
	if not sv and near.call(zone.h.lock, 1.3): return {"t": "Open the lock", "f": open_sheet}
	var best := {}; var bd := 1.35
	for i in zone.h.doors.size():
		var q: Dictionary = zone.h.doors[i]; var d: float = Vector2(q.x, q.z).distance_to(me.p)
		if d < bd: bd = d; best = through(i)
	for q in zone.h.hides:
		var at := Vector2(q.x, q.z); var d: float = at.distance_to(me.p)
		if d < bd: bd = d; best = {"t": "Hide", "f": func(): me.hid = true; me.p = at; snd.play("door", .4); say("You are in the bushes. Stay still." if zone.out else "You are in the wardrobe. Hold your breath.", 2.5)}
	return best
func through(i: int) -> Dictionary: # what a door does
	if me.zi == Mind.OUTSIDE: return {"t": "Go in", "f": pass_door.bind(0)}
	if me.zi > 0: return {"t": "Back to the hallway", "f": pass_door.bind(0)}
	if i < rooms(): return {"t": "Open: %s" % L.rooms[i], "f": pass_door.bind(i + 1)}
	if sv: return {"t": "Get out", "f": func(): me.out = true; snd.play("door"); say("You are out. Wait for the others.", 60)}
	return {"t": "It is locked", "f": func(): snd.play("knock", .6); say("The front door is locked. Find the clues and open the lock in: %s" % L.rooms[rooms() - 1], 5)}
func read(k: int) -> void:
	cl |= 1 << k; hud(); snd.play("paper"); say(L.clues[k], 7)
	if calm <= 0. and randf() < .22 + lv / 400.:
		calm = 50.; await get_tree().create_timer(1.3).timeout
		if mode == "play" and not me.down: jump("face")
func use() -> void: if act.size() and not act.has("hold"): act.f.call()

# ---------- touch and keys ----------
func let_go() -> void:
	walk_finger = -1; look_finger = -1; stick = Vector2.ZERO; holding = false; ui.w.hud.queue_redraw()
	for b in pads: b.let_go()
func _unhandled_input(e: InputEvent) -> void:
	if mode != "play" or moving or paused or sheet_open: return
	if e is InputEventScreenTouch:
		if e.pressed:
			for b in pads: if b.finger < 0 and b.hit(e.position): b.press(e.index); return
			if e.position.x < get_viewport().get_visible_rect().size.x * .45 and walk_finger < 0: walk_finger = e.index; knob = e.position - ui.w.hud.global_position; stick = Vector2.ZERO
			elif look_finger < 0: look_finger = e.index
		else:
			for b in pads: if b.finger == e.index: b.let_go()
			if e.index == walk_finger: walk_finger = -1; stick = Vector2.ZERO
			if e.index == look_finger: look_finger = -1
		ui.w.hud.queue_redraw()
	elif e is InputEventScreenDrag:
		if e.index == walk_finger: stick = ((e.position - ui.w.hud.global_position - knob) / 52.).limit_length(1.); ui.w.hud.queue_redraw()
		elif e.index == look_finger: yaw -= e.relative.x * .0062; pitch = clampf(pitch - e.relative.y * .0045, -.75, .55)
	elif e is InputEventKey and not e.echo:
		if e.keycode == KEY_E: holding = e.pressed; if e.pressed: use()
		if e.pressed: match e.keycode:
			KEY_SPACE: strike()
			KEY_F: me.light = not me.light
			KEY_SHIFT: run_on = not run_on
func _notification(what: int) -> void:
	if what == NOTIFICATION_WM_GO_BACK_REQUEST:
		if sheet_open: close_sheet()
		elif mode == "play" and not moving: pause(not paused)
		elif mode == "menu" and ui.screens.menu.visible: get_tree().quit()
		else: menu()
	elif what == NOTIFICATION_APPLICATION_PAUSED and mode == "play" and not net.on(): close_sheet(); pause(true)

# ---------- every frame ----------
func walk(dt: float) -> void:
	var v := stick
	if not sheet_open: v += Vector2(float(Input.is_physical_key_pressed(KEY_D)) - float(Input.is_physical_key_pressed(KEY_A)), float(Input.is_physical_key_pressed(KEY_S)) - float(Input.is_physical_key_pressed(KEY_W)))
	v = v.limit_length(1.); var l := v.length()
	if moving or me.hid or me.down or me.busy or me.out or l < .12: l = 0.
	if l == 0. and walk_finger < 0: run_on = false
	var want := l > .3 and run_on; me.run = want and wind > 0. and puff <= 0.
	if want and wind <= 0.: puff = 1.6; run_on = false
	puff = maxf(0., puff - dt); wind = clampf(wind + dt * (-1. if me.run else (.45 if l > 0. else .9)), 0., Actor.CAST[me.ch].stamina); me.sp = lerpf(me.sp, l * (4.15 if me.run else 2.35), minf(1., dt * 9.))
	if l > 0.:
		var d := (v / l).rotated(-yaw); var m: Vector2 = d * me.sp * dt
		if not zone.open(me.p.x, me.p.y): me.p = zone.at(zone.near(me.p.x, me.p.y))
		if zone.open(me.p.x + m.x, me.p.y + m.y): me.p += m
		elif absf(d.x) > .05 and zone.open(me.p.x + m.x, me.p.y): me.p.x += m.x
		elif absf(d.y) > .05 and zone.open(me.p.x, me.p.y + m.y): me.p.y += m.y
		me.ry = lerp_angle(me.ry, atan2(d.x, d.y), minf(1., dt * 11.)); foot -= dt * me.sp
		if foot <= 0.: foot = .95; snd.play("step", 1. if me.run else .5)
	me.y = lerpf(me.y, zone.y(me.p.x, me.p.y), minf(1., dt * 12.))
func camera(dt: float) -> void:
	if mode == "menu": var t := time * .12; cam.position = Vector3(-1.1 + sin(t) * .25, 1.35, 8.6); cam.look_at(Vector3(-.35, 2.05, 0)); me.ry = .12 + sin(t * 2.) * .1; return
	var h := Vector3(me.p.x, me.y + (.7 if me.down else 1.5), me.p.y); var b := Vector3(sin(yaw) * cos(pitch), -sin(pitch), cos(yaw) * cos(pitch)); var s := Vector3(cos(yaw), 0, -sin(yaw)) * .4
	var ok := func(q: Vector3) -> bool: return not zone.block(q.x, q.z) and q.y < zone.roof(q.x, q.z) - .14 and q.y > .25
	var k := 1. if ok.call(h + s * 1.5) else 0.; var d := 0.; var flat := Vector3(b.x, 0, b.z)
	while d < (3.3 if zone.out else 2.8) and ok.call(h + s * k + b * d + flat * .3): d += .08
	side = lerpf(side, k, minf(1., dt * 6.)); dist = lerpf(dist, d, minf(1., dt * (18. if d < dist else 4.))); var j := fear * .012 + (.05 if scare > 0. else 0.); var r := func(): return randf_range(-.5, .5) * j
	cam.position = h + s * side + b * dist + Vector3(r.call(), r.call(), r.call()); cam.rotation = Vector3(pitch, yaw, r.call())
func beam(o: SpotLight3D, p: Vector2, y: float, ry: float, a: float, up: float, on: bool) -> void:
	o.visible = on
	if on: o.light_energy = 5.; o.look_at_from_position(Vector3(p.x + sin(ry) * .3, y + 1.35, p.y + cos(ry) * .3), Vector3(p.x + sin(a) * 6., y + 1.1 + up * 6., p.y + cos(a) * 6.))
func _process(raw: float) -> void:
	if raw < .2: slow = slow * .97 + (.03 if raw > .036 else 0.)
	if slow > .6 and scale3d > .5 and OS.has_feature("mobile"): scale3d *= .82; slow = 0.; fit()
	var dt := minf(.05, raw); time += dt; me.id = net.me()
	if net.on() and not net.host() and net.others.has(1): # follow the host into its level
		var b: Dictionary = net.others[1]
		if b.play and b.rn != rn: begin(b.lv, b.rn)
	if paused and not net.on(): return
	if mode == "play": play(dt)
	camera(dt); say_t -= dt; if say_t <= 0. and ui.w.say.visible: ui.w.say.hide()
	if ui.w.say.visible: var s: Label = ui.w.say; var fw: float = ui.w.hud.size.x; s.size = Vector2(minf(480., fw - 300.), 0); s.position = Vector2((fw - s.size.x) / 2., 64)
	hero.position = Vector3(me.p.x, me.y, me.p.y); hero.rotation.y = me.ry; hero.pose(dt, me.sp, {"light": me.light and mode == "play", "strike": strike_t, "down": me.down, "busy": me.busy}); hero.visible = mode == "menu" or (not me.hid and not me.out and dist > .5 and scare <= 0.)
	draw_mates(dt); beam(spot, me.p, me.y, me.ry, yaw + PI, pitch, mode == "play" and me.light and not me.hid and not me.out and not me.down)
	if mode == "play":
		if zone.shut: zone.shut.visible = not sv; zone.opened.visible = sv > 0
		for c in zone.clues: c.m.visible = not cl >> c.k & 1; c.m.position.y = zone.y(c.x, c.z) + .85 + sin(time * 2. + c.k) * .06; c.m.rotation.y = time * 1.2
	for i in range(parts.size() - 1, -1, -1):
		var q: Dictionary = parts[i]; q.t -= dt; var m: MeshInstance3D = q.m
		if q.t < 0.: m.queue_free(); parts.remove_at(i); continue
		if q.v != Vector3.ZERO:
			q.v.y -= 11. * dt; m.position += q.v * dt
			if m.position.y <= q.y + .012: m.position.y = q.y + .012; m.scale *= Vector3(2.3, .15, 2.); q.v = Vector3.ZERO
	scares(dt); blood = maxf(0., blood - dt * (0. if me.down else .22)); dark = maxf(0., dark - dt * .8); snd.mood(fear, zone.out, mode == "play"); draw_ink()
	if net.on(): net.send(dt, [me.ch, 0 if mode == "menu" else lv, rn, cl, sv, me.wr, me.ht, me.rv[0], me.rv[1], me.zi, flags(), snappedf(me.p.x, .01), snappedf(me.p.y, .01), snappedf(me.ry, .01), snappedf(me.sp, .1), 0, 0, cr.to_net() if boss_of_it() and mode == "play" else []])
func flags() -> int: return int(me.hid) | int(me.down) << 1 | int(me.light) << 2 | int(me.run) << 3 | int(me.busy) << 4 | int(me.out) << 5 | int(mode == "play") << 6 | int(strike_t > 0.) << 7
func draw_ink() -> void:
	var s := get_viewport().get_visible_rect().size; var un := minf(s.x, s.y) / 560.; var f := 280. / tan(deg_to_rad(cam.fov / 2.)); var r := cam.global_rotation; var at := cam.global_position + Vector3(-.42, .42, -.8).normalized() * 100.; var shown := zone.out and not cam.is_position_behind(at); var m := cam.unproject_position(at) / un if shown else Vector2.ZERO
	ink.set_shader_parameter("look", Vector2(-r.y * f, -r.x * f)); ink.set_shader_parameter("moon", Vector4(m.x, m.y, 30., 1. if shown else 0.)); ink.set_shader_parameter("sd", int(time * 5.) % 7 * 3.1); ink.set_shader_parameter("clock", fmod(time, 100.)); ink.set_shader_parameter("fear", fear if mode == "play" else 0.); ink.set_shader_parameter("dark", dark)
	ink.set_shader_parameter("blood", maxf(blood, maxf(.75 if me.down else 0., (3 - lives) * .12 if mode == "play" and not net.on() else 0.)))
func boss_of_it() -> bool: # does this phone decide what the creeper does?
	var here := [me] if cr.z == me.zi and not me.out else []
	for a in team(): if a.zi == cr.z and not a.out: here.append(a)
	if here.is_empty(): return net.host()
	for a in here: if a.id < me.id: return false
	return me in here
func play(dt: float) -> void:
	var t := team(); var c := cl; var s := sv
	for a in t: # everything the team has done counts for everybody
		c |= a.cl; s |= a.sv
		if a.cr.size() == 9 and int(a.cr[5]) > cr.q: var n: Array = a.cr; var new_room := int(n[0]) != cr.z; cr.z = int(n[0]); cr.p = Vector2(n[1], n[2]); cr.r = n[3]; cr.md = int(n[4]); cr.q = int(n[5]); cr.d = int(n[6]); cr.prey = int(n[7]); cr.count = int(n[8]); if new_room or cr.d >= 0: cr_at = cr.p
	if c != cl: cl = c; hud(); say("Your team found a clue."); if sheet_open: list_clues()
	if s and not sv: opened()
	walk(dt); var all := [me] + t; hunt(dt, all)
	for a in t: if me.down and a.rv[0] == me.id and a.rv[1] != last_rv: last_rv = a.rv[1]; me.down = false; blood = .3; say("You are up again. Run.", 3)
	if not ended and not moving:
		var left := all.filter(func(a): return not a.out); var down := left.all(func(a): return a.down)
		if left.size() < all.size() and down: complete()
		elif t.size() and left.size() and down: failed()
		if mode != "play": return
	if me.zi == Mind.OUTSIDE and not moving and me.p.distance_to(Vector2(zone.h.doors[0].x, zone.h.doors[0].z)) < .8: pass_door(0) # walking into the open front door is enough
	act = options(); var b: Round = ui.w.act; b.visible = act.size() > 0
	if act.size():
		if b.text != act.t: b.text = act.t; hold_t = 0.
		var bw: float = maxf(130., ui.BOLD.get_string_size(act.t, HORIZONTAL_ALIGNMENT_LEFT, -1, 18).x + 36.); b.offset_left = -bw / 2.; b.offset_right = bw / 2.
		hold_t = hold_t + dt if act.has("hold") and holding else 0.; b.used = hold_t / act.hold if act.has("hold") else 0.
		if act.has("hold") and hold_t >= act.hold: hold_t = 0.; act.f.call()
	strike_t = maxf(0., strike_t - dt * 2.6); cool = maxf(0., cool - dt); ui.w.hit.used = cool / Actor.CAST[me.ch].strike; ui.w.run.used = 1. - wind / Actor.CAST[me.ch].stamina; ui.w.run.on = run_on; ui.w.lamp.on = me.light; calm -= dt
	if calm < -28. and glimpse <= 0. and cr.z != me.zi and not me.busy and not me.hid and randf() < dt * .03: peek()
func hunt(dt: float, all: Array) -> void:
	if boss_of_it() and not ended and not (moving and not net.on()):
		var here: bool = cr.z == me.zi and not moving; cr.step(dt, all.filter(func(a): return not a.out), zone if here else null, cl > 0, sv > 0); cr.q += 1; cr_at = cr.p; cr_turn = cr.r; cr_sp = cr.sp
	else: var o := cr_at; var k := minf(1., dt * 9.); cr_at = cr_at.lerp(cr.p, k); cr_turn = lerp_angle(cr_turn, cr.r, k); cr_sp = o.distance_to(cr_at) / maxf(dt, .001)
	if cr.count != last_catch:
		last_catch = cr.count
		if cr.prey == me.id and cr.md == Mind.EAT and not me.down and not me.out: caught()
	var near: bool = cr.z == me.zi and cr.d < 0 and not moving; var d: float = cr_at.distance_to(me.p) if near else 99.; cr_node.visible = near and scare <= 0.
	if near: cr_node.position = Vector3(cr_at.x, zone.y(cr_at.x, cr_at.y), cr_at.y); cr_node.rotation.y = cr_turn; cr_node.scale = Vector3.ONE * minf(1., (zone.roof(cr_at.x, cr_at.y) - .1) / 2.5); cr_node.creep(dt, cr_sp, cr.md)
	if last_z != cr.z:
		if cr.z == me.zi and not moving: snd.play("door", .8); snd.play("knock", .5); flick = 1.2; if cr.md != Mind.HUNT: say("The door opens. Hide.", 2.5)
		last_z = cr.z
	var pan := sin(yaw + PI - atan2(cr_at.x - me.p.x, cr_at.y - me.p.y)) if near else 0.; var close := clampf(1. - d / 14., 0., 1.); step_s -= dt * maxf(.5, cr_sp); breath -= dt
	if near and step_s <= 0.: step_s = 1.25; snd.play("heavy", close, pan)
	if near and breath <= 0.: breath = randf_range(1.6, 4.6); snd.play("click" if randf() < .6 else "breath", close, pan)
	if near and cr.md == Mind.HUNT and last_md != Mind.HUNT and d < 12.: snd.play("sting"); snd.play("howl", .6, pan)
	if near and cr.md == Mind.STUN and last_md != Mind.STUN: snd.play("howl", 1., pan)
	last_md = cr.md if near else -1; var f := clampf(1.15 - d / 11., .25, 1.) * (1. if cr.md == Mind.HUNT else .75) if near else (.14 if cr.z >= 0 and cr.gap(cr.z, me.zi) == 1 else 0.); fear = lerpf(fear, f, minf(1., dt * 2.)); heart -= dt
	if heart <= 0. and fear > .1: heart = lerpf(1.35, .48, fear); snd.play("heart", .25 + fear * .75); if fear > .7: Input.vibrate_handheld(18)
func peek() -> void:
	for i in 40:
		var c := zone.any_free(); var v: Vector2 = c - me.p; var d := v.length()
		if d > 3.5 and d < 13. and v.dot(Vector2(-sin(yaw), -cos(yaw))) / d > .8 and zone.sees(me.p, c): glimpse = .75; ghost.position = Vector3(c.x, zone.y(c.x, c.y), c.y); ghost.scale = Vector3.ONE * minf(1., (zone.roof(c.x, c.y) - .1) / 2.5); ghost.rotation = Vector3(0, atan2(-v.x, -v.y), 0); snd.play("sting"); calm = 20.; return
func scares(dt: float) -> void:
	if scare > 0.:
		scare -= dt; ghost.show(); var big_one := scare_kind == "catch"; pitch = lerpf(pitch, 0., .3); ghost.scale = Vector3.ONE; ghost.rotation = Vector3(0, yaw, randf_range(-.05, .05)); ghost.creep(dt, 0., Mind.HUNT); ghost.position = Vector3.ZERO; var head: Vector3 = ghost.j.head.global_position; var want := cam.position + Vector3(-sin(yaw), 0, -cos(yaw)) * ((.74 - minf(.2, (1.5 - scare) * .4)) if big_one else .62) - Vector3(0, .1, 0); ghost.position = want - head + Vector3(randf_range(-.02, .02), randf_range(-.02, .02), 0)
		spot.show(); spot.light_energy = .8; spot.look_at_from_position(cam.position + Vector3(0, .25, 0), want)
		if scare <= 0.: dark = 1.; ghost.hide()
	elif glimpse > 0.:
		glimpse -= dt; ghost.show()
		if glimpse <= 0.: ghost.hide(); dark = .5
	else: ghost.hide()
	flick = maxf(0., flick - dt); var low := .72 + .28 * sin(time * 3.1) * sin(time * 1.7) if fear > .45 and mode == "play" else 1.
	for o in zone.lamps: o.light_energy = lerpf(o.light_energy, o.get_meta("e") * low * (.35 if flick > 0. else 1.), minf(1., dt * 7.))
func draw_mates(dt: float) -> void:
	var seen := {}; var best = null
	for a in (team() if mode == "play" else []):
		seen[a.id] = 1
		if mates.has(a.id) and mates[a.id].kind != a.ch: mates[a.id].queue_free(); mates.erase(a.id)
		if not mates.has(a.id): var n := Actor.new(); add_child(n); n.setup(a.ch); n.position = Vector3(a.p.x, 0, a.p.y); n.set_meta("zi", a.zi); n.set_meta("st", 0.); mates[a.id] = n
		var m: Actor = mates[a.id]; var k := 1. if m.get_meta("zi") != a.zi else minf(1., dt * 9.); m.set_meta("zi", a.zi); var q := Vector2(m.position.x, m.position.z).lerp(a.p, k); m.position = Vector3(q.x, zone.y(q.x, q.y), q.y); m.rotation.y = lerp_angle(m.rotation.y, a.ry, k); m.visible = a.zi == me.zi and not a.hid and not a.out and not moving
		var st: float = m.get_meta("st"); if a.strike and st <= 0.: st = 1.
		m.set_meta("st", maxf(0., st - dt * 2.6)); m.pose(dt, a.sp, {"light": a.light, "down": a.down, "busy": a.busy, "strike": st}); if m.visible and a.light and not a.down: best = m
	for i in mates.keys(): if not seen.has(i): mates[i].queue_free(); mates.erase(i)
	if best: beam(spot2, Vector2(best.position.x, best.position.z), best.position.y, best.rotation.y, best.rotation.y, 0., true)
	else: spot2.hide()
