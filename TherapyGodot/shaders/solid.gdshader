shader_type spatial;
render_mode cull_disabled, diffuse_lambert, specular_disabled;
// COLOR.a = 1: lit by lamps. COLOR.a = 0: shines by itself.
uniform sampler2D tex : repeat_enable, filter_linear_mipmap, hint_default_white;
uniform bool many = false;
varying vec4 col;
void vertex() {
	col = COLOR;
	if (many) {
		if (INSTANCE_CUSTOM.w < .5) { vec3 p = VERTEX * INSTANCE_CUSTOM.xyz, n = abs(NORMAL); UV = (n.x > .5 ? p.zy : (n.y > .5 ? p.xz : p.xy)) * .5; }
		else UV *= INSTANCE_CUSTOM.xy;
	}
}
void fragment() { vec3 c = col.rgb * texture(tex, UV).rgb; ALBEDO = c * col.a; EMISSION = c * (1. - col.a); ROUGHNESS = 1.; }
