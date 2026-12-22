extends RefCounted
## Reads the packed files in res://data and builds meshes from them.
const SOLID := preload("res://shaders/solid.gdshader")
static var shapes := {}
static var mats := {}
var head
var data: PackedByteArray
var base := 0

static func open(path: String):
	var f := FileAccess.open("res://data/" + path, FileAccess.READ)
	var size := f.get_32()
	var p = new()
	p.data = f.get_buffer(f.get_length() - 4).decompress(size, FileAccess.COMPRESSION_GZIP)
	var n: int = p.data.decode_u32(0)
	p.head = JSON.parse_string(p.data.slice(4, 4 + n).get_string_from_utf8())
	p.base = 4 + n
	return p

func floats(at: float, n: int) -> PackedFloat32Array:
	return data.slice(base + int(at), base + int(at) + n * 4).to_float32_array()
func raw(at: float, n: int) -> PackedByteArray:
	return data.slice(base + int(at), base + int(at) + n)

func mesh(d: Dictionary) -> ArrayMesh:
	var a := []; a.resize(Mesh.ARRAY_MAX)
	var n := int(d.nv)
	a[Mesh.ARRAY_VERTEX] = raw(d.p, n * 12).to_vector3_array()
	a[Mesh.ARRAY_NORMAL] = raw(d.n, n * 12).to_vector3_array()
	if d.has("uv"): a[Mesh.ARRAY_TEX_UV] = raw(d.uv, n * 8).to_vector2_array()
	if d.has("c"): a[Mesh.ARRAY_COLOR] = raw(d.c, n * 16).to_color_array()
	a[Mesh.ARRAY_INDEX] = raw(d.ix, int(d.ni) * 4).to_int32_array()
	var m := ArrayMesh.new(); m.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, a)
	return m

static func shape(i: int) -> ArrayMesh:
	if not shapes.has(i):
		var p = open("shapes/%d.bin" % i)
		shapes[i] = p.mesh(p.head)
	return shapes[i]

static func material(tx: String, many: bool) -> ShaderMaterial:
	var k := tx + str(many)
	if not mats.has(k):
		var m := ShaderMaterial.new(); m.shader = SOLID; m.set_shader_parameter("many", many)
		if tx != "":
			var im := Image.new(); im.load_png_from_buffer(FileAccess.get_file_as_bytes("res://data/textures/%s.bin" % tx)); im.generate_mipmaps()
			m.set_shader_parameter("tex", ImageTexture.create_from_image(im))
		mats[k] = m
	return mats[k]

static func node(m: Mesh, shadow := false) -> MeshInstance3D:
	var o := MeshInstance3D.new(); o.mesh = m; o.material_override = material("", false)
	o.cast_shadow = GeometryInstance3D.SHADOW_CASTING_SETTING_ON if shadow else GeometryInstance3D.SHADOW_CASTING_SETTING_OFF
	return o
