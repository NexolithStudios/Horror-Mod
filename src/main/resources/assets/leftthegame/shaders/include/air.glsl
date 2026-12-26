uniform vec3 Sun;
uniform vec3 Moon;
uniform vec3 SunGlow;
uniform vec3 MoonGlow;
uniform vec3 Zenith;
uniform vec3 Horizon;
uniform vec3 Away;
uniform float Night;

// 1 on the side of the sky where the light is, 0 on the other one
float toward(vec3 dir, vec3 light) {
  vec2 a = dir.xz / max(length(dir.xz), 1e-4), b = light.xz / max(length(light.xz), 1e-4);
  return mix(0.5, square(0.5 + 0.5 * dot(a, b)), min(length(light.xz) * 1.5, 1.0));
}

// Water swallows red first, so below an orange evening it stays blue-green. Only the red night gets through
vec3 cooler(vec3 light) {
  float orange = smoothstep(0.15, 0.4, light.g / max(light.r, 1e-5));
  return vec3(mix(light.r, min(light.r, light.g), orange), light.g, max(light.b, light.g * 1.1));
}

float halo(float c) { return hg(c, 0.82) * 0.16 + hg(c, 0.45) * 0.28; }

// The sky low down, where it meets the land
vec3 rim(vec3 dir) {
  return mix(Away, Horizon * 1.45, mix(toward(dir, Sun), toward(dir, Moon), Night));
}

// Sky without stars, sun, moon or clouds. Brightest low down, so whatever stands there is a silhouette
vec3 backdrop(vec3 dir) {
  vec3 col = mix(Zenith, rim(dir), exp(-max(dir.y, 0.0) * 5.5));
  col *= mix(0.45, 1.0, smoothstep(-0.25, 0.0, dir.y));
  return col + SunGlow * halo(dot(dir, Sun)) + MoonGlow * halo(dot(dir, Moon));
}

// The upper half of the world folded flat into a square. The rim is the horizon
vec2 toDome(vec3 d) {
  vec2 p = d.xz / (abs(d.x) + abs(d.y) + abs(d.z));
  return vec2(p.x + p.y, p.x - p.y) * 0.5 + 0.5;
}

vec3 fromDome(vec2 uv) {
  vec2 t = uv * 2.0 - 1.0;
  vec2 q = vec2(t.x + t.y, t.x - t.y) * 0.5;
  return normalize(vec3(q.x, 1.0 - abs(q.x) - abs(q.y), q.y));
}
