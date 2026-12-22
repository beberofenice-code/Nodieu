extends CanvasLayer
## All screens, made in code: menu, levels, level title, buttons while playing, puzzle sheet, pause and end.
const FELL := preload("res://fonts/fell.ttf")
const ALE := preload("res://fonts/ale.ttf")
const BOLD := preload("res://fonts/aleb.ttf")
const INK := Color("0d0f13")
const PALE := Color("f1ede0")
const PAPER := Color("c9cdc3")
const RED := Color("c3261a")
var root := Control.new()
var screens := {}
var w := {}                      # named widgets

static func box(bg: Color, line := Color.TRANSPARENT, bw := 1.5, r := 3, px := 14, py := 7) -> StyleBoxFlat:
	var s := StyleBoxFlat.new(); s.bg_color = bg; s.border_color = line; s.set_border_width_all(int(ceilf(bw)) if line.a > 0. else 0); s.set_corner_radius_all(r)
	s.content_margin_left = px; s.content_margin_right = px; s.content_margin_top = py; s.content_margin_bottom = py; return s
static func looks() -> Theme:
	var t := Theme.new(); t.default_font = ALE; t.default_font_size = 17; t.set_color("font_color", "Label", PALE)
	var kind := func(n: String, bg: Color, fg: Color, line: Color, size := 17, font: Font = ALE):
		if n != "Button": t.set_type_variation(n, "Button")
		for st in ["normal", "hover", "pressed", "disabled"]: t.set_stylebox(st, n, box(bg.lightened(.12) if st == "pressed" else bg, line if st != "disabled" else line * Color(1, 1, 1, .4)))
		t.set_stylebox("focus", n, StyleBoxEmpty.new())
		for st in ["font_color", "font_hover_color", "font_pressed_color", "font_focus_color"]: t.set_color(st, n, fg)
		t.set_color("font_disabled_color", n, fg * Color(1, 1, 1, .4)); t.set_font_size("font_size", n, size); t.set_font("font", n, font)
	kind.call("Button", Color(INK, .72), PALE, Color(PALE, .55)); kind.call("OnButton", PALE, INK, PALE); kind.call("MainButton", RED, PALE, RED, 21, BOLD); kind.call("ActButton", PALE, INK, PALE, 18, BOLD)
	kind.call("PaperButton", Color(INK, 0.), Color("101216"), Color("101216")); kind.call("InkButton", Color("101216"), PALE, Color("101216"))
	var text := func(n: String, c: Color, size: int, font: Font): t.set_type_variation(n, "Label"); t.set_color("font_color", n, c); t.set_font_size("font_size", n, size); t.set_font("font", n, font)
	text.call("Big", PALE, 54, FELL); text.call("Head", PALE, 34, FELL); text.call("Small", Color(PALE, .86), 15, ALE); text.call("Hud", PALE, 17, ALE); text.call("HudHead", PALE, 23, FELL)
	text.call("PaperHead", Color("101216"), 32, FELL); text.call("PaperText", Color("101216"), 17, ALE); text.call("PaperBold", Color("101216"), 18, BOLD); text.call("PaperBig", Color("101216"), 32, BOLD); text.call("PaperNo", Color("5b2a22"), 16, ALE); text.call("PaperMsg", Color("9b1a10"), 17, BOLD)
	for n in ["Hud", "HudHead"]: t.set_color("font_shadow_color", n, Color.BLACK); t.set_constant("shadow_outline_size", n, 6); t.set_constant("shadow_offset_x", n, 0); t.set_constant("shadow_offset_y", n, 1)
	t.set_stylebox("normal", "LineEdit", box(PALE)); t.set_color("font_color", "LineEdit", INK); t.set_color("font_placeholder_color", "LineEdit", Color(INK, .6)); t.set_color("caret_color", "LineEdit", INK); t.set_stylebox("focus", "LineEdit", StyleBoxEmpty.new())
	t.set_constant("separation", "HBoxContainer", 6); t.set_constant("separation", "VBoxContainer", 6); return t

func label(t: String, kind: String, p: Node, name_ := "", wrap := true) -> Label:
	var l := Label.new(); l.text = t; l.theme_type_variation = kind; if wrap: l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	p.add_child(l); if name_: w[name_] = l
	return l
func button(t: String, p: Node, f: Callable, name_ := "", kind := "Button") -> Button:
	var b := Button.new(); b.text = t; b.theme_type_variation = kind; b.focus_mode = Control.FOCUS_NONE; b.custom_minimum_size.y = 42; b.pressed.connect(f); p.add_child(b); if name_: w[name_] = b
	return b
func screen(n: String, bg: Color, layer: Node = root) -> Panel:
	var s := Panel.new(); s.add_theme_stylebox_override("panel", box(bg)); s.set_anchors_preset(Control.PRESET_FULL_RECT); layer.add_child(s); screens[n] = s; s.hide(); return s
func column(p: Node, left := 18., right := -18.) -> VBoxContainer:
	var v := VBoxContainer.new(); v.set_anchors_preset(Control.PRESET_FULL_RECT); v.offset_left = left; v.offset_right = right; v.offset_top = 8; v.offset_bottom = -8; v.alignment = BoxContainer.ALIGNMENT_CENTER; p.add_child(v); return v
func line(p: Node) -> HBoxContainer: var h := HBoxContainer.new(); p.add_child(h); return h
func show_only(n: String) -> void:
	for k in screens: screens[k].visible = k == n

func _ready() -> void:
	root.theme = looks(); root.set_anchors_preset(Control.PRESET_FULL_RECT); root.mouse_filter = Control.MOUSE_FILTER_IGNORE; add_child(root); fit(); get_viewport().size_changed.connect(fit)
func fit() -> void: # keep clear of the camera hole and round corners
	var win := Vector2(DisplayServer.window_get_size()); var safe := DisplayServer.get_display_safe_area(); var k := get_viewport().get_visible_rect().size.x / maxf(win.x, 1.)
	if OS.has_feature("mobile") and safe.size.x > 0: root.offset_left = safe.position.x * k; root.offset_right = -maxf(0., win.x - safe.end.x) * k
