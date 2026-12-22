shader_type spatial;
render_mode unshaded, depth_test_disabled, depth_draw_never, cull_disabled, fog_disabled, shadows_disabled;
// Draws the finished 3D picture as an ink sketch.
uniform sampler2D scr : hint_screen_texture, filter_linear, repeat_disable;
uniform sampler2D dep : hint_depth_texture, filter_nearest, repeat_disable;
uniform sampler2D tz : repeat_enable, filter_linear;
uniform vec2 look; uniform vec3 paper = vec3(.7); uniform vec4 moon; // x, y, size, on
uniform float fog; uniform float is_out; uniform float rain; uniform float fear; uniform float blood; uniform float dark; uniform float clock; uniform float sd;
varying flat vec4 lin;
void vertex() { POSITION = vec4(VERTEX.xy, 1., 1.); lin = vec4(INV_PROJECTION_MATRIX[2][2], INV_PROJECTION_MATRIX[3][2], INV_PROJECTION_MATRIX[2][3], INV_PROJECTION_MATRIX[3][3]); }
float ns(vec2 p) { return textureLod(tz, p / 256., 0.).r; }
float fb(vec2 p) { return ns(p) * .5 + ns(p * 2.1 + 7.) * .3 + ns(p * 4.3 + 3.) * .2; }
float h1(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float dl(vec2 u, vec4 l) { float z = textureLod(dep, u, 0.).r; z = z * 2. - 1.; return min(-(l.x * z + l.y) / (l.z * z + l.w), 200.); }
vec3 pic(vec2 u) { return textureLod(scr, u, 0.).rgb; }
float hat(vec2 p, float ang, float sp, float k) { float c = cos(ang), s = sin(ang); vec2 q = vec2(c * p.x + s * p.y, -s * p.x + c * p.y); q.y += (ns(q / vec2(160., 40.) + k) - .5) * 9.; float l = abs(fract(q.y / sp) - .5) * 2.; float br = smoothstep(.12, .35, ns(vec2(q.x / 90. + floor(q.y / sp) * 7.3, k))); return smoothstep(.45, .85, l) * br * (.65 + .35 * ns(q / 5.)); }
void fragment() {
	vec2 res = VIEWPORT_SIZE, flip = vec2(1., -1.); float un = min(res.x, res.y) / 560.; vec2 v = vec2(SCREEN_UV.x, 1. - SCREEN_UV.y), s = v * res / un, q = s + look;
	vec2 wb = (vec2(ns(s / 70. + sd), ns(s / 70. + 31. + sd)) - .5) * (2. + fear * 5.); vec2 uv = SCREEN_UV + wb * flip * un / res, px = max(1., .75 * un) / res;
	float d = dl(uv, lin), sky = step(150., d); vec3 c = pic(uv);
	float a = dl(uv + vec2(px.x, 0.), lin), b = dl(uv - vec2(px.x, 0.), lin), e2 = dl(uv + vec2(0., px.y), lin), f2 = dl(uv - vec2(0., px.y), lin);
	float bend = max(abs(a + b - 2. * d), abs(e2 + f2 - 2. * d)) / d; float e = max(smoothstep(.012, .05, bend), smoothstep(.0035, .012, bend) * .6 * smoothstep(14., 4., d)) * exp(-d * (fog * .7 + .012));
	e = clamp(e * (.65 + .45 * ns(q / 38.)), 0., 1.);
	// the flat direction of the surface, from its neighbours, decides how the hatching runs
	vec2 asp = vec2(PROJECTION_MATRIX[0][0], PROJECTION_MATRIX[1][1]); float gx = abs(a - d) < abs(d - b) ? a - d : d - b, gy = abs(e2 - d) < abs(d - f2) ? e2 - d : d - f2;
	vec2 nd = (uv * 2. - 1.) * flip; vec3 P = vec3(nd / asp * d, -d), Px = vec3((nd + vec2(px.x * 2., 0.)) / asp * (d + gx), -(d + gx)), Py = vec3((nd - vec2(0., px.y * 2.)) / asp * (d + gy), -(d + gy));
	vec3 an = abs(mat3(INV_VIEW_MATRIX) * normalize(cross(Px - P, Py - P)));
	float red = clamp((c.r - max(c.g, c.b)) * 2.2 / (.25 + c.r), 0., 1.), lum = dot(c, vec3(.35, .45, .2)); if (red > .3) lum = max(lum, c.r * .6);
	float lit = step(.985, lum); lum = pow(clamp(lum, 0., 1.), .62); float t = 1. - lum;
	t = mix(t, is_out > .5 ? .5 : .82, (1. - exp(-d * fog)) * (1. - sky) * (1. - lit)); float md = length(s - moon.xy);
	if (sky > .5) { if (is_out > .5) { vec2 k = q * vec2(.6, 1.); float cl = fb(k / vec2(260., 95.)), ba = fb(k / vec2(90., 40.) + 3.); t = .62 + smoothstep(.42, .72, cl) * .22 - ba * .14; t = min(t, mix(.2, 1., smoothstep(0., 330., md))); if (moon.w > .5 && md < moon.z) t = 0.; } else t = .97; }
	t = clamp(t + dark * .35 * (1. - lit) + smoothstep(.35, .8, length(v - .5)) * (.28 + fear * .25), 0., 1.);
	float a1 = an.y > .6 ? .06 : (an.x > an.z ? 1.05 : -.85); if (sky > .5) a1 = .32;
	float w = t * t * .7 + t * .08, hh = hat(q, a1, 5.4, 1.) * smoothstep(.22, .5, t) * .6; if (t > .45) hh = max(hh, hat(q, a1 + .55, 4.8, 5.) * smoothstep(.45, .68, t) * .64); if (t > .66) hh = max(hh, hat(q, a1 + 1.5, 4.4, 9.) * smoothstep(.66, .86, t) * .68);
	float ink = 1. - (1. - w) * (1. - hh) * (1. - e * .93), gl = 0., rg = 0.;
	for (int i = 1; i < 12; i++) { float fi = float(i), r = fi * fi * .5 + 3., an2 = fi * 2.4 + h1(floor(s)) * .9; vec3 k = pic(SCREEN_UV + vec2(cos(an2), sin(an2)) * r * un / res); gl += step(.9, k.g) * (1. - fi / 13.) * 1.4; rg += step(.8, k.r - k.g) * (1. - fi / 13.) * 1.3; }
	gl = clamp(gl / 5., 0., 1.); rg = clamp(rg / 4., 0., 1.); if (is_out > .5 && moon.w > .5) gl = max(gl, sky * exp(-max(0., md - moon.z) / 45.) * .55);
	float direct = lit * (1. - red); ink *= 1. - gl * .6;
	if (rain > .5) { vec2 r = vec2(s.x + s.y * .14, s.y + clock * (rain > 1.5 ? 60. : 900.)); if (rain < 1.5) { float cl = floor(r.x / 7.); float ln = step(.9, h1(vec2(cl, floor((r.y + h1(vec2(cl, 3.)) * 400.) / 95.)))) * smoothstep(.5, .95, 1. - abs(fract(r.x / 7.) - .5) * 2.); gl = max(gl, ln * .5); ink *= 1. - ln * .45; } else { vec2 g = floor(r / 16.); float f = (1. - smoothstep(1., 2.4, length(r - g * 16. - vec2(h1(g), h1(g + 9.)) * 12. - 2.))) * step(.6, h1(g + 4.)); gl = max(gl, f * .7); ink *= 1. - f * .6; } }
	float gr = (fb(s / 3.) - .5) * .14; vec3 pc = paper * (1. + gr * .8); ink = clamp(ink * (1. + gr * 1.6), 0., 1.);
	vec3 o = mix(pc, mix(vec3(.045, .05, .065), vec3(.62, .035, .03), red * (.55 + .45 * (1. - t))), max(ink, red * (.55 + .3 * hat(q, a1, 5., 3.))));
	float hi = max(direct * .97, gl * .72 * (.75 + .25 * hat(q, .9, 5., 20.))) * (1. - e * .85); if (sky > .5 && moon.w > .5 && md < moon.z && is_out > .5) hi = .95;
	o = mix(o, vec3(.985, .97, .90), clamp(hi, 0., 1.)); o = mix(o, vec3(.80, .06, .04), rg * .6 * (1. - e * .6));
	float bl = smoothstep(.86 - blood * .62, 1.05 - blood * .5, length(v - .5) + (fb(s / 46.) - .5) * .5); o = mix(o, vec3(.42, .02, .02) * (.6 + .6 * fb(s / 9.)), bl * step(.01, blood) * .93);
	o = mix(o, vec3(.02, .02, .03), smoothstep(.5, 1.1, dark) * .75); ALBEDO = max(o, vec3(0.));
}
