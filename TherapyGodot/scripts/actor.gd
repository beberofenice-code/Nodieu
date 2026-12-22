extends Node3D
## Jason (0), Merber (1), Ella (2) or the Hollow Creeper (3): joints that swing.
const Pack := preload("res://scripts/pack.gd")
const Zone := preload("res://scripts/zone.gd")
const CAST := [
	{"name": "Jason", "line": "Red backpack. Runs longer.", "stamina": 7., "strike": 8., "fix": 3.},
	{"name": "Merber", "line": "Long coat. Strikes again sooner.", "stamina": 5., "strike": 5., "fix": 3.},
	{"name": "Ella", "line": "Red scarf. Helps others up faster.", "stamina": 5., "strike": 8., "fix": 1.5}]
var body := Node3D.new()
var j := {}
var kind := 0
var ph := 0.
var lie := 0.
var hold := 0.
var acc := 0.

func setup(k: int) -> void:
	kind = k; add_child(body)
	if Zone.things == null: Zone.things = Pack.open("things.bin")
	var T = Zone.things; var d: Dictionary = T.head.actors[k]
	for n in d.joints:
		var q: Dictionary = d.joints[n]
		if not q.has("mesh"): q.mesh = T.mesh(q.m)
		var o := Node3D.new(); o.position = Vector3(q.at[0], q.at[1], q.at[2]); o.add_child(Pack.node(q.mesh)); j[n] = o
	for n in j: (body if n in ["torso", "leg0", "leg1"] else j.torso).add_child(j[n])
	body.scale = Vector3.ONE * d.scale

func pose(dt: float, speed: float, s := {}) -> void:
	ph += dt * (3. + speed * 2.6)
	var a := minf(1., speed / 2.) * (.45 + speed * .07); var sw := sin(ph) * a; var strike: float = s.get("strike", 0.); var down: bool = s.get("down", false)
	j.leg0.rotation.x = sw; j.leg1.rotation.x = -sw; j.arm0.rotation.x = -sw * .9; j.arm1.rotation.x = -1.15 + sw * .15 if s.get("light", false) else sw * .9
	j.arm0.rotation.z = -.09; j.arm1.rotation.z = .09; body.position.y = absf(cos(ph)) * a * .06; j.torso.rotation.x = .2 if speed > 3. else .04; j.torso.rotation.y = sw * .2; j.head.rotation.y = -sw * .15 + sin(ph * .13) * .1
	if strike > 0.: j.arm1.rotation.x = -2.7 + (1. - strike) * 3.; j.torso.rotation.y = .7 - (1. - strike) * 1.3
	if s.get("busy", false): j.arm0.rotation.x = -1.; j.arm1.rotation.x = -1.; j.torso.rotation.x = .25
	lie = lerpf(lie, 1. if down else 0., minf(1., dt * 7.)); body.rotation.x = -1.5 * lie; body.position.y += .16 * lie
	if down: j.arm0.rotation.z = -.8; j.arm1.rotation.z = .5

func creep(dt: float, speed: float, md: int) -> void: # moves in steps, like a broken film
	acc += dt
	if acc < .085: return
	var d := acc; acc = 0.; ph += d * (2.2 + speed * 2.1)
	var sw := sin(ph) * minf(1., speed) * .62; var r := func(k := 1.) -> float: return randf_range(-.045, .045) * k
	hold += ((1. if md == 2 or md == 5 else 0.) - hold) * .4
	j.leg0.rotation.x = sw + r.call(); j.leg1.rotation.x = -sw + r.call()
	for i in 2:
		var o: Node3D = j["arm%d" % i]; o.rotation.x = -hold * 1.35 + (sw if i else -sw) * .6 * (1. - hold * .6) + r.call(); o.rotation.z = (1. if i else -1.) * (.1 + hold * .12) + r.call()
	j.torso.rotation = Vector3(.16 + hold * .22 + r.call(.5), 0, r.call(.6)); j.head.rotation = Vector3(-hold * .28 + (.9 if md == 4 else 0.), sin(ph * .5) * .8 if md == 1 or md == 3 else r.call(), sin(ph * .37) * .3 + r.call())
	body.position.y = -.55 if md == 4 else 0.; body.rotation.x = .35 if md == 4 else 0.
	if md == 4: j.leg0.rotation.x = -1.; j.leg1.rotation.x = .5
