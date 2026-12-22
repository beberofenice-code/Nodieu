extends Node
## Plays the wave files in data/sounds: short sounds from a small pool, and two loops that follow the fear.
var clips := {}
var pool: Array[AudioStreamPlayer] = []
var turn := 0
var drone: AudioStreamPlayer
var wind: AudioStreamPlayer

func _ready() -> void:
	for i in 3:
		AudioServer.add_bus(); var b := AudioServer.bus_count - 1; AudioServer.set_bus_name(b, "side%d" % i)
		var e := AudioEffectPanner.new(); e.pan = [-.7, 0., .7][i]; AudioServer.add_bus_effect(b, e)
	for i in 12: var a := AudioStreamPlayer.new(); add_child(a); pool.append(a)
	drone = loop("drone"); wind = loop("wind")

func clip(n: String) -> AudioStreamWAV:
	if not clips.has(n): clips[n] = AudioStreamWAV.load_from_buffer(FileAccess.get_file_as_bytes("res://data/sounds/%s.bin" % n))
	return clips[n]
func loop(n: String) -> AudioStreamPlayer:
	var c := clip(n); c.loop_mode = AudioStreamWAV.LOOP_FORWARD; c.loop_end = c.data.size() / 2
	var a := AudioStreamPlayer.new(); a.stream = c; a.volume_db = -60.; add_child(a); a.play(); return a
func play(n: String, v := 1., pan := 0.) -> void:
	if v < .02: return
	var a := pool[turn]; turn = (turn + 1) % pool.size()
	a.stream = clip(n); a.volume_db = linear_to_db(v * .8); a.pitch_scale = randf_range(.94, 1.06); a.bus = "side0" if pan < -.3 else ("side2" if pan > .3 else "side1"); a.play()
func tone(hz: float) -> void:
	var b := PackedByteArray(); var n := 9000; b.resize(n * 2)
	for i in n: b.encode_s16(i * 2, int(sin(TAU * hz * i / 22050.) * 9000. * exp(-i / 3500.)))
	var s := AudioStreamWAV.new(); s.format = AudioStreamWAV.FORMAT_16_BITS; s.mix_rate = 22050; s.data = b
	var a := pool[turn]; turn = (turn + 1) % pool.size(); a.stream = s; a.volume_db = 0.; a.pitch_scale = 1.; a.bus = "side1"; a.play()
func mood(f: float, out: bool, on: bool) -> void:
	drone.volume_db = lerpf(drone.volume_db, linear_to_db(.05 + f * .5) if on else -60., .05); wind.volume_db = lerpf(wind.volume_db, linear_to_db((.22 if out else .05)), .05)
