extends Control
## A round touch button that also works while the other thumb is walking. It shows how much is used up.
signal down
signal up
var text := "": set = set_text
var used := 0.: set = set_used
var on := false: set = set_on
var bar := false              # wide button with a text, instead of a circle
var finger := -1
func set_text(v): if v != text: text = v; queue_redraw()
func set_used(v): if absf(v - used) > .01 or (v == 0. and used != 0.): used = v; queue_redraw()
func set_on(v): if v != on: on = v; queue_redraw()
func _ready() -> void: mouse_filter = MOUSE_FILTER_IGNORE; hidden.connect(let_go)
func let_go() -> void: if finger >= 0: finger = -1; up.emit(); queue_redraw()
func hit(p: Vector2) -> bool: return is_visible_in_tree() and (get_global_rect().has_point(p) if bar else p.distance_to(get_global_rect().get_center()) < size.x / 2. + 5.)
func press(i: int) -> void: finger = i; down.emit(); queue_redraw()
func _draw() -> void:
	var f := preload("res://fonts/aleb.ttf"); var fs := 18 if bar else 16; var pale := Color("f1ede0"); var ink := Color("0d0f13"); var fg := ink if on or bar else pale
	if bar:
		draw_rect(Rect2(Vector2.ZERO, size), pale if finger < 0 else Color.WHITE); if used > 0.: draw_rect(Rect2(0, 0, size.x * used, size.y), Color("e58a7e"))
	else:
		var c := size / 2.; var r := size.x / 2.; draw_circle(c, r, pale if on else Color(ink, .72), true, -1., true)
		if used > .01: draw_arc(c, r - 4., -PI / 2., -PI / 2. + TAU * minf(used, 1.), 40, Color("c3261a"), 6., true)
		draw_arc(c, r - 1., 0, TAU, 48, Color(pale, 1. if finger >= 0 else .55), 1.5, true)
	var z := f.get_string_size(text, HORIZONTAL_ALIGNMENT_LEFT, -1, fs); draw_string(f, Vector2((size.x - z.x) / 2., size.y / 2. + fs * .33), text, HORIZONTAL_ALIGNMENT_LEFT, -1, fs, fg)
