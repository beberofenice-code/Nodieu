extends Node
## Playing together on the same Wi-Fi or phone hotspot. The code holds the last two numbers of the host's address.
signal changed
const PORT := 24517
const ABC := "ABCDEFGHJKLMNPQRSTUVWXYZ"
var code := ""
var others := {}          # id -> the last state each player sent
var wait := 0.

func on() -> bool: return code != ""
func me() -> int: return multiplayer.get_unique_id() if on() else 1
func host() -> bool: return not on() or multiplayer.is_server()

func _ready() -> void:
	multiplayer.peer_connected.connect(func(_i): changed.emit())
	multiplayer.peer_disconnected.connect(func(i): others.erase(i); changed.emit())
	multiplayer.connected_to_server.connect(func(): changed.emit())
	multiplayer.connection_failed.connect(leave)
	multiplayer.server_disconnected.connect(leave)

static var fixed := "" # only for tests
static func address() -> String: # this phone on the local network
	if fixed: return fixed
	var best := ""
	for a in IP.get_local_addresses():
		if a.begins_with("192.168."): return a
		if a.begins_with("10.") or (a.begins_with("172.") and int(a.get_slice(".", 1)) in range(16, 32)): best = a
	return best
static func to_code(ip: String) -> String:
	var n := int(ip.get_slice(".", 2)) * 256 + int(ip.get_slice(".", 3)); var s := ""
	for i in 4: s = ABC[n % 24] + s; n /= 24
	return s
static func to_ip(c: String, mine: String) -> String:
	var n := 0
	for ch in c.to_upper():
		var i := ABC.find(ch)
		if i < 0: return ""
		n = n * 24 + i
	return "" if n > 65535 or c.length() != 4 else "%s.%s.%d.%d" % [mine.get_slice(".", 0), mine.get_slice(".", 1), n >> 8, n & 255]

func make() -> String:
	var ip := address()
	if ip == "": return "Connect this phone to Wi-Fi or turn on its hotspot first."
	var p := ENetMultiplayerPeer.new()
	if p.create_server(PORT, 7) != OK: return "Could not make a room. Close the game and try again."
	multiplayer.multiplayer_peer = p; code = to_code(ip); changed.emit(); return ""
func join(c: String) -> String:
	var mine := address()
	if mine == "": return "Connect this phone to the same Wi-Fi first."
	var ip := to_ip(c, mine)
	if ip == "": return "That code is not right. A code has 4 letters."
	var p := ENetMultiplayerPeer.new()
	if p.create_client(ip, PORT) != OK: return "Could not join. Try again."
	multiplayer.multiplayer_peer = p; code = c.to_upper(); changed.emit(); return ""
func linked() -> bool: return on() and (multiplayer.is_server() or multiplayer.multiplayer_peer.get_connection_status() == MultiplayerPeer.CONNECTION_CONNECTED)
func leave() -> void:
	if not on(): return
	code = ""; others.clear(); multiplayer.multiplayer_peer.close(); multiplayer.multiplayer_peer = OfflineMultiplayerPeer.new(); changed.emit()

func send(dt: float, state: Array) -> void: # everything travels as complete state, so a lost message breaks nothing
	wait -= dt
	if wait > 0. or not linked() or multiplayer.get_peers().is_empty(): return
	wait = .07; hear.rpc(state)
@rpc("any_peer", "call_remote", "unreliable_ordered")
func hear(s: Array) -> void:
	if s.size() != 18: return
	for i in 17: if not (s[i] is int or s[i] is float) or not is_finite(s[i]): return
	if not s[17] is Array: return
	for v in s[17]: if not (v is int or v is float) or not is_finite(v): return
	var id := multiplayer.get_remote_sender_id(); var f := int(s[10]); var fresh := not others.has(id)
	others[id] = {"id": id, "ch": clampi(int(s[0]), 0, 2), "lv": int(s[1]), "rn": int(s[2]), "cl": int(s[3]), "sv": int(s[4]), "wr": int(s[5]), "ht": int(s[6]), "rv": [int(s[7]), int(s[8])], "zi": int(s[9]), "p": Vector2(s[11], s[12]), "ry": float(s[13]), "sp": float(s[14]), "cr": s[17],
		"hid": f & 1 > 0, "down": f & 2 > 0, "light": f & 4 > 0, "run": f & 8 > 0, "busy": f & 16 > 0, "out": f & 32 > 0, "play": f & 64 > 0, "strike": f & 128 > 0}
	if fresh: changed.emit()
