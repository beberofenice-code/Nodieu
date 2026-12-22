extends RefCounted
## How the Hollow Creeper hunts. One phone decides for everybody: the lowest id in its room, or the host.
enum { LURK, ROAM, HUNT, SEARCH, STUN, EAT }
var l := 0.
var k := 1
var boss := false
# What everybody sees: room, place, turn, mood, door it comes in by (-1: none), who it caught, how often, change counter
var z := -1
var p := Vector2.ZERO
var r := 0.
var md := LURK
var d := -1
var prey := 0
var count := 0
var q := 0
# What only the deciding phone needs
var age := 0.
var t := 0.
var way := PackedVector2Array()
var wi := 0
var way_t := 0.
var goal = null
var tg := 0
var lost := 0.
var knows := false
var stay := 12.
var still := 0.
var hits := {}
var wrongs := {}
var sp := 0.
var leave := -1
var last = null

func _init(level := 1, rooms := 1, big := false) -> void:
	l = level / 100.; k = rooms; boss = big; stay = randf_range(10, 18)

## The building: 0 is the hallway, 1 to k are the rooms, and every room has one door to the hallway. OUTSIDE is the street, where it cannot go.
const OUTSIDE := 99
func gap(a: int, b: int) -> int: return 0 if a == b else (1 if a == 0 or b == 0 else 2)
func next(a: int, b: int) -> int: return a if a == b else (0 if a > 0 else b)
func door_to(to: int) -> int: return 0 if z > 0 else to - 1 # which door of this room leads there
func move(to: int) -> void:
	d = 0 if to > 0 else (z - 1 if z > 0 else k); z = to; q += 1; way.clear(); goal = null; leave = -1; stay = randf_range(9, 17) * (1. + l); lost = 0.
func other(than: int) -> int: # a room, but not this one
	var c := range(1, k + 1).filter(func(i): return i != than)
	return c[randi() % c.size()]

func to_net() -> Array: return [z, p.x, p.y, r, md, q, d, prey, count]

## ps: all players still in the level, as dictionaries. zone: the loaded room if this phone stands in the creeper's room.
func step(dt: float, ps: Array, zone, any_clue: bool, solved: bool) -> void:
	ps = ps.filter(func(a): return a.zi != OUTSIDE)
	var up := ps.filter(func(a): return not a.down and not a.out)
	if up.is_empty() and md != EAT: return
	age += dt
	for a in ps:
		if not wrongs.has(a.id): wrongs[a.id] = a.wr
		if a.wr != wrongs[a.id]:
			wrongs[a.id] = a.wr
			if not a.down:
				tg = a.id; lost = 0.; md = HUNT; q += 1
				if z != a.zi: move(a.zi)
	if z < 0:
		if age > (7. if boss else 26. - l * 14.) or (any_clue and age > 5.):
			md = ROAM
			move(other(up[0].zi)); t = randf_range(3, 7)
		return
	if md == EAT:
		still -= dt
		if still <= 0.:
			var home := 0
			for a in ps: if a.id == prey: home = a.zi
			md = ROAM; tg = 0; move(other(home)); t = randf_range(9, 14)
		return
	if zone == null: # nobody is with it: it walks from room to room toward the players
		t -= dt
		if t > 0.: return
		var a = up[0]
		for b in up: if gap(z, b.zi) < gap(z, a.zi): a = b
		if z != a.zi:
			move(next(z, a.zi))
			if md != HUNT: md = ROAM
		t = randf_range(6, 12) * (1.1 - l * .5) * (.6 if solved else 1.)
		return
	if d >= 0:
		var e: Dictionary = zone.h.doors[d]
		p = Vector2(e.x, e.z); r = atan2(-e.dx, -e.dz); d = -1; way.clear(); still = .9 if md == HUNT else 2.2 # time to hide: there is only one door
	for a in ps:
		if not hits.has(a.id): hits[a.id] = a.ht
		if a.ht != hits[a.id]:
			hits[a.id] = a.ht
			if a.zi == z and a.p.distance_to(p) < 2.9 and md != STUN: md = STUN; still = 4.6 - l * 1.4; tg = a.id; sp = 0.
	still -= dt
	if md == STUN:
		sp = 0.
		if still <= 0.: md = SEARCH; lost = 2.5; goal = null
		return
	if still > 0.: sp = 0.; return
	var here := up.filter(func(a): return a.zi == z)
	var prey_now = null
	for a in up: if a.id == tg: prey_now = a
	var seen = null
	for a in here: if sees(a, zone) and (seen == null or a.p.distance_to(p) < seen.p.distance_to(p)): seen = a
	if seen != null and (md != HUNT or prey_now == null or prey_now.zi != z or seen.p.distance_to(p) < prey_now.p.distance_to(p) - 2.):
		prey_now = seen; tg = seen.id
		if md != HUNT: md = HUNT; way.clear()
	var want := 1.25 + l * .6
	var to := p
	if md == HUNT and prey_now != null:
		var a = prey_now
		want = (2.75 + l * .95) * (1.08 if solved else 1.) * (1.05 if boss else 1.) * (.55 if a.busy else 1.)
		if a.zi != z:
			if gap(z, a.zi) > 1: md = ROAM
			else:
				var e: Dictionary = zone.h.doors[door_to(a.zi)]; to = Vector2(e.x, e.z)
				if to.distance_to(p) < .55: move(a.zi); t = randf_range(1, 2); return
		else:
			var far: float = a.p.distance_to(p)
			if sees(a, zone): lost = 0.; knows = true; last = a.p
			else:
				lost += dt
				if lost > 1.1 or far > 3.4: knows = false
			if last == null: last = a.p
			if a.hid and not knows:
				to = last
				if lost > .4 and p.distance_to(last) < 1.1: md = SEARCH; lost = 0.; goal = null
			else:
				to = a.p
				if lost > 5.: md = SEARCH; goal = null; lost = 0.
			if far < .85 and (not a.hid or knows):
				md = EAT; prey = a.id; count += 1; q += 1; r = atan2(a.p.x - p.x, a.p.y - p.y); still = 2.8; sp = 0.; return
	elif md == HUNT: md = ROAM
	if md == SEARCH or md == ROAM:
		stay -= dt
		if md == SEARCH:
			want *= 1.25; lost += dt
			if lost > 7.: md = ROAM; stay = 0.; lost = 0.
		if goal == null or p.distance_to(goal) < .6:
			if leave >= 0:
				move(leave); t = randf_range(5, 10); return
			if stay <= 0. and md == ROAM:
				var o := up.filter(func(a): return a.zi != z)
				leave = 0 if z > 0 else (o[0].zi if o.size() and randf() < .5 + l * .5 else other(0))
				var e: Dictionary = zone.h.doors[door_to(leave)]; goal = Vector2(e.x, e.z)
			else: # later levels: it walks closer to where somebody is
				var near = null
				for a in here: if not a.hid and near == null: near = a
				var best := 1e9
				for i in (1 + roundi(l * 6.) if near != null else 1):
					var c: Vector2 = zone.any_free(); var m: float = c.distance_to(near.p) if near != null else 0.
					if m < best: best = m; goal = c
				if randf() < .35: still = randf_range(.6, 1.8)
			way.clear()
		to = goal
	else: leave = -1
	way_t -= dt
	if way.is_empty() or way_t <= 0.: way = zone.next_step(p, to); wi = 0; way_t = .3
	while wi < way.size() and way[wi].distance_to(p) < .18: wi += 1
	var aim: Vector2 = way[wi] if wi < way.size() - 1 else to
	if not zone.open(aim.x, aim.y) and way.size(): aim = way[way.size() - 1]
	sp = lerpf(sp, want, minf(1., dt * 5.))
	var v := aim - p
	if v.length() > .02:
		p += v.limit_length(sp * dt); r = lerp_angle(r, atan2(v.x, v.y), minf(1., dt * 7.))

func sees(a: Dictionary, zone) -> bool:
	if a.hid: return false
	var v: Vector2 = a.p - p; var m := v.length()
	if m > (6.5 + l * 5.) * (1.35 if zone.out else 1.) + (2. if a.light else 0.) + (2. if a.run else 0.): return false
	return (absf(angle_difference(r, atan2(v.x, v.y))) < 1.05 or m < 2.4 or (a.run and m < 7.)) and zone.sees(p, a.p)
