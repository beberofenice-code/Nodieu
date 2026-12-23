extends Node3D
## One room: its meshes and lamps, and a floor grid to walk, see and hide on.
const Pack := preload("res://scripts/pack.gd")
const C := .25
const FELL := preload("res://fonts/fell.ttf")
static var things                      # doors, clues, locks and hiding places
var h: Dictionary
var g: Dictionary
var bits: PackedByteArray
var floors: PackedByteArray
var roofs: PackedByteArray
var free_cells := PackedInt32Array()
var path := AStarGrid2D.new()
var nx := 0
var nz := 0
var x0 := 0.
var z0 := 0.
var out := false
var lamps: Array[OmniLight3D] = []
var clues := []
var shut: Node3D
var opened: Node3D

static func thing(k: String) -> MeshInstance3D:
	if things == null: things = Pack.open("things.bin")
	var d: Dictionary = things.head.props[k]
	if not d.has("mesh"): d.mesh = things.mesh(d)
	return Pack.node(d.mesh)

func setup(file: String, names: Array, tier: float) -> void:
	var p = Pack.open("rooms/" + file); h = p.head; g = h.grid; out = h.out > 0
	nx = int(g.nx); nz = int(g.nz); x0 = g.x0; z0 = g.z0
	bits = p.raw(g.bits, nx * nz); floors = p.raw(g.floor, nx * nz); roofs = p.raw(g.roof, nx * nz)
	path.region = Rect2i(0, 0, nx, nz); path.diagonal_mode = AStarGrid2D.DIAGONAL_MODE_ONLY_IF_NO_OBSTACLES; path.update()
	for i in nx * nz:
		if bits[i] & 1: path.set_point_solid(Vector2i(i % nx, i / nx))
		else: free_cells.append(i)
	for b in h.batches:
		var mm := MultiMesh.new(); mm.transform_format = MultiMesh.TRANSFORM_3D; mm.use_colors = true; mm.use_custom_data = true
		mm.mesh = Pack.shape(int(b.s)); mm.instance_count = int(b.c); mm.buffer = p.floats(b.f, int(b.c) * 20)
		var o := MultiMeshInstance3D.new(); o.multimesh = mm; o.material_override = Pack.material(b.tx, true)
		o.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON if b.cast > 0 else GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
		add_child(o)
	for r in h.raw:
		var o := Pack.node(p.mesh(r), r.cast > 0); o.material_override = Pack.material(r.tx, false); add_child(o)
	for s in h.signs: sign_board(s)
	for i in names.size():
		var q: Dictionary = h.doors[i]
		if h.start: var s := plate(names[i], 1.5, .4, true); add_child(s); s.position = Vector3(q.px, 2.66, q.pz + .12); continue # the front door stands open
		var m := door(names[i], true, q.dx != 0 and names.size() > 1); add_child(m); m.position = Vector3(q.px, 0, q.pz); m.rotation.y = q.ry
		if names[i] == "WAY OUT": opened = m; shut = door("LOCKED", false); add_child(shut); shut.transform = m.transform
	for q in h.hides:
		if names.size(): put(thing("bush" if out else "wardrobe"), q, .05)
	if h.lock != null: put(thing("lock"), h.lock, .12)
	for q in h.clues:
		var m := thing("clue"); add_child(m); m.position = Vector3(q.x, y(q.x, q.z) + .85, q.z); q.m = m; clues.append(q)
	var amb: float = h.amb * (1. - .15 * tier)
	var env := WorldEnvironment.new(); env.environment = Environment.new(); env.environment.background_mode = Environment.BG_COLOR; env.environment.background_color = Color.BLACK
	env.environment.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR; env.environment.ambient_light_color = Color.WHITE; env.environment.ambient_light_energy = amb / PI * (.85 if out else .62); add_child(env)
	if out:
		var L := DirectionalLight3D.new(); L.light_energy = 1.05 * h.sun / PI; L.shadow_enabled = true; L.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL; L.directional_shadow_max_distance = 34.; L.shadow_normal_bias = 2.
		add_child(L); L.look_at_from_position(Vector3(-14, 26, -24), Vector3(0, 0, -7))
	for i in mini(4, h.lights.size()):
		var q: Array = h.lights[i]; var L := OmniLight3D.new(); L.position = Vector3(q[0], q[1], q[2]); L.omni_attenuation = 1.25; L.omni_range = 16.; L.light_energy = q[3] * (9. if out else 2.9) * (1. - .15 * tier) / PI; L.set_meta("e", L.light_energy)
		L.shadow_enabled = i == 0 and not out; L.shadow_normal_bias = 1.5; add_child(L); lamps.append(L)

func put(m: Node3D, q: Dictionary, push: float) -> void:
	add_child(m); m.position = Vector3(q.x + q.dx * push, y(q.x, q.z), q.z + q.dz * push); m.rotation.y = q.ry

func label(t: String, w: float, hh: float, col: Color) -> Label3D:
	var l := Label3D.new(); l.text = t.replace("/", "\n"); l.font = FELL; l.font_size = 72; l.outline_size = 0; l.modulate = col; l.alpha_cut = Label3D.ALPHA_CUT_DISCARD; l.double_sided = true; l.shaded = false; l.line_spacing = -12.
	var lines := l.text.split("\n"); var wide := 1.
	for s in lines: wide = maxf(wide, FELL.get_string_size(s, HORIZONTAL_ALIGNMENT_LEFT, -1, 72).x)
	l.pixel_size = minf(hh / lines.size() * .95 / 72., w * .9 / wide); return l

func sign_board(s: Dictionary) -> void:
	var n := Node3D.new(); var m: Array = s.m; add_child(n)
	n.transform = Transform3D(Vector3(m[0], m[1], m[2]), Vector3(m[4], m[5], m[6]), Vector3(m[8], m[9], m[10]), Vector3(m[12], m[13], m[14]))
	var fg := Color.from_string(s.fg, Color.WHITE)
	if s.bg != "transparent":
		var k := MeshInstance3D.new(); var qm := QuadMesh.new(); qm.size = Vector2(s.w, s.h); k.mesh = qm; var sm := StandardMaterial3D.new(); sm.albedo_color = Color.from_string(s.bg, Color.BLACK) * .7; sm.cull_mode = BaseMaterial3D.CULL_DISABLED; k.material_override = sm; n.add_child(k)
	var l := label(s.t, s.w, s.h, fg if s.gl > 0 else fg * Color(.72, .72, .72)); l.position.z = .015; n.add_child(l)

func plate(t: String, w: float, hh: float, ok: bool) -> Node3D: # a dark board with bright letters, long names on two lines
	var n := Node3D.new(); var k := MeshInstance3D.new(); var bm := BoxMesh.new(); bm.size = Vector3(w, hh, .04); k.mesh = bm; var sm := StandardMaterial3D.new(); sm.albedo_color = Color(.01, .01, .012); k.material_override = sm; n.add_child(k)
	if t.length() > 13 and t.contains(" "):
		var best := -1
		for i in t.length(): if t[i] == " " and (best < 0 or absi(i * 2 - t.length()) < absi(best * 2 - t.length())): best = i
		t = t.left(best) + "/" + t.substr(best + 1)
	for f in 2: var l := label(t, w, hh, Color.WHITE if ok else Color(1, .12, .08)); l.double_sided = false; l.position.z = .03 if f == 0 else -.03; l.rotation.y = PI * f; n.add_child(l)
	return n
func door(t: String, ok: bool, hang := false) -> Node3D: # hang: the sign sticks out into the hallway, so it can be read from far away
	var n := thing("door" if ok else "shut"); var l := plate(t, 1.15 if hang else 1.5, .4, ok); l.position = Vector3(0, 2.46, .72) if hang else Vector3(0, 2.46, .1); l.rotation.y = PI / 2. if hang else 0.; n.add_child(l); return n

func cell(x: float, z: float) -> int:
	var i := floori((x - x0) / C); var j := floori((z - z0) / C)
	return -1 if i < 0 or j < 0 or i >= nx or j >= nz else j * nx + i
func at(c: int) -> Vector2: return Vector2(x0 + (c % nx + .5) * C, z0 + (c / nx + .5) * C)
func open(x: float, z: float) -> bool: var c := cell(x, z); return c >= 0 and not bits[c] & 1
func tall(x: float, z: float) -> bool: var c := cell(x, z); return c < 0 or bits[c] & 2
func block(x: float, z: float) -> bool:
	var c := cell(x, z)
	if c < 0: return not out or x < x0 - 3 or x > g.x1 + 3 or z < z0 - 3 or z > g.z1 + 3
	return bits[c] & 4 > 0
func y(x: float, z: float) -> float: var c := cell(x, z); return 0. if c < 0 else floors[c] / 200.
func roof(x: float, z: float) -> float: var c := cell(x, z); return 9. if out else (0. if c < 0 else roofs[c] / 20.)
func sees(a: Vector2, b: Vector2) -> bool:
	var n := ceili(a.distance_to(b) / .2)
	for i in range(1, n):
		var p := a.lerp(b, float(i) / n)
		if tall(p.x, p.y): return false
	return true
func near(x: float, z: float) -> int:
	var c := cell(x, z)
	if c >= 0 and not bits[c] & 1: return c
	var r := -1; var m := 1e9; var v := Vector2(x, z)
	for q in free_cells:
		var d := v.distance_squared_to(at(q))
		if d < m: m = d; r = q
	return r
func next_step(a: Vector2, b: Vector2) -> PackedVector2Array: # the way from a to b, in metres
	var p := near(a.x, a.y); var q := near(b.x, b.y); var r := PackedVector2Array()
	if p < 0 or q < 0: return r
	for i in path.get_id_path(Vector2i(p % nx, p / nx), Vector2i(q % nx, q / nx)): r.append(at(i.y * nx + i.x))
	return r
func any_free() -> Vector2: return at(free_cells[randi() % free_cells.size()])
