#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:air.glsl>
#moj_import <leftthegame:dome.glsl>

uniform sampler2D NoiseSampler;
uniform sampler2D GiantSampler;
uniform mat4 InvView;
uniform mat4 Turn;
uniform vec3 SunOrb;
uniform vec3 MoonOrb;
uniform vec3 CloudDir;
uniform vec3 CloudLight;
uniform vec3 Hand;
uniform vec3 Wind;
uniform float SunSize;
uniform float SunHazy;
uniform float SunRing;
uniform float MoonSize;
uniform float MoonHazy;
uniform float MoonRing;
uniform float Phase;
uniform float Eye;
uniform float Stars;
uniform float Milky;
uniform float Wisps;
uniform float Five;
uniform float Clock;
uniform float Low;
uniform vec4 Giant;
uniform vec2 Hidden;
uniform float Bolt;

in vec2 texCoord;
out vec4 fragColor;

vec3 starfield(vec3 d, float scale, float amount, float size) {
  vec3 p = d * scale, cell = floor(p);
  vec3 h = hash3(cell);
  if (h.x > amount) return vec3(0.0);
  vec3 s = normalize(cell + 0.25 + 0.5 * hash3(cell + 17.0));
  float off = length(d - s) / size;
  float mag = 0.07 + 2.4 * pow(h.y, 16.0) + 0.4 * pow(h.y, 4.0);
  vec3 tint = mix(vec3(1.0, 0.72, 0.5), vec3(0.62, 0.78, 1.0), smoothstep(0.1, 0.75, h.z));
  float blink = 0.72 + 0.28 * sin(Clock * (1.5 + 4.0 * h.z) + h.x * 9000.0);
  return tint * mag * blink * exp(-off * off * 1.6);
}

// All the normal stars, and the Milky Way with dust lanes cut out of it
vec3 heavens(vec3 d, float pixel) {
  vec3 s = starfield(d, 80.0, 0.035, pixel * 1.1) * 1.5;
  s += starfield(d.zxy, 170.0, 0.06, pixel * 0.9) * 0.6;
  s += starfield(d.yzx, 340.0, 0.11, pixel * 0.75) * 0.25;
  if (Milky <= 0.0) return s * Stars;
  float lat = dot(d, normalize(vec3(0.42, 0.61, 0.67)));
  float dust = fbm3(NoiseSampler, d * 5.0 + 3.0, Low > 0.5 ? 3 : 6);
  float lane = fbm3(NoiseSampler, d * 9.0 + vec3(20.0, 3.0, 8.0), Low > 0.5 ? 2 : 5);
  float band = exp(-lat * lat * 16.0) * smoothstep(0.32, 0.72, dust);
  band *= 1.0 - 0.85 * smoothstep(0.42, 0.62, lane) * exp(-lat * lat * 70.0);
  vec3 river = mix(vec3(0.55, 0.62, 0.85), vec3(0.95, 0.78, 0.68), exp(-lat * lat * 60.0)) * band;
  return s * Stars * (1.0 + 2.5 * band * Milky) + river * Milky * 0.055;
}

const vec2 TIPS[5] = vec2[](
  vec2(-0.235, -0.045), vec2(-0.105, 0.135), vec2(0.005, 0.175), vec2(0.105, 0.125), vec2(0.195, 0.01)
);

// Five stars that never blink or move, one for each friend. They stand like the fingertips of a hand
vec3 friends(vec3 dir, float pixel) {
  if (dot(Hand, dir) < 0.8) return vec3(0.0);
  vec3 right = normalize(cross(Hand, vec3(0.0, 1.0, 0.0))), top = cross(right, Hand);
  vec2 at = vec2(dot(dir, right), dot(dir, top));
  float sum = 0.0;
  for (int i = 0; i < 5; i++) {
    vec2 to = at - TIPS[i];
    float off = length(to), on = clamp(Five - float(i), 0.0, 1.0);
    float spike = exp(-abs(to.x) / pixel * 0.9 - abs(to.y) * 55.0) + exp(-abs(to.y) / pixel * 0.9 - abs(to.x) * 55.0);
    sum += on * (5.0 * exp(-square(off / pixel / 1.8)) + 0.07 * spike + 0.11 * exp(-off * 95.0));
  }
  return sum * vec3(1.0, 0.80, 0.62);
}

// Rims bright on one side, floors dark, a few sizes on top of each other
vec2 craters(vec2 m, float scale, float seed) {
  vec2 p = m * scale, cell = floor(p), push = vec2(0.0);
  for (int y = -1; y <= 1; y++)
    for (int x = -1; x <= 1; x++) {
      vec2 c = cell + vec2(x, y);
      vec3 h = hash3(vec3(c, seed));
      vec2 to = p - c - 0.2 - 0.6 * h.xy;
      float r = 0.12 + 0.3 * h.z * h.z, d = length(to) / r;
      float slope = smoothstep(0.35, 0.95, d) * (1.0 - smoothstep(0.95, 1.5, d) * 1.7);
      push += to / max(length(to), 1e-3) * slope * step(d, 1.5) * step(0.35, h.z);
    }
  return push;
}

vec3 moonFace(vec2 m, float r) {
  vec3 n = vec3(m, sqrt(max(1.0 - r * r, 0.0)));
  vec2 b = n.xy / (0.55 + 0.45 * n.z);
  vec2 push = craters(b, 3.0, 1.0) * 0.34 + craters(b, 6.5, 2.0) * 0.26 + craters(b, 14.0, 3.0) * 0.16;
  float sea = smoothstep(0.47, 0.57, fbm3(NoiseSampler, vec3(b * 1.35 + 5.0, 2.5), 5));
  float grit = fbm3(NoiseSampler, vec3(b * 9.0, 7.5), 5);
  float turn = Phase * PI / 4.0;
  vec3 sun = normalize(vec3(sin(turn) + 0.32, 0.22, cos(turn)));
  vec3 bump = normalize(n + vec3(push * (1.0 - 0.6 * sea), 0.0) * 0.55);
  float lit = smoothstep(-0.08, 0.75, dot(bump, sun));
  float face = mix(1.0, 0.42, sea) * (0.6 + 0.75 * grit) * mix(0.35, 1.15, lit) * mix(0.55, 1.0, pow(n.z, 0.5));
  vec3 orb = MoonOrb * (face * smoothstep(-0.12, 0.1, dot(n, sun)) * 0.985 + 0.015);
  if (Eye <= 0.0) return orb;
  float iris = 1.0 - smoothstep(0.5, 0.58, r);
  float pupil = 1.0 - smoothstep(0.2, 0.27, length(m * vec2(1.35, 0.72)));
  float fibre = 0.45 + 1.1 * noise3(NoiseSampler, vec3(atan(m.y, m.x) * 9.0, r * 2.5, 1.0));
  float rim = smoothstep(0.36, 0.58, r) * iris;
  vec3 e = mix(orb, MoonOrb * vec3(0.32, 0.29, 0.3) * fibre * (1.0 - 0.75 * rim), iris);
  return mix(orb, mix(e, vec3(0.0004), pupil), Eye);
}

// Where on a disc this direction is, 1 long at the rim
vec2 onDisc(vec3 dir, vec3 at, float size) {
  vec3 over = normalize(cross(vec3(0.35, 0.1, 0.93), at));
  return vec2(dot(dir, cross(at, over)), dot(dir, over)) / size;
}

// The glow close around the sun or moon, and the ring that ice draws high up in the air
vec3 aura(vec3 dir, vec3 orb, float c, float size, float hazy, float ring) {
  vec3 tint = orb / max(max(orb.r, orb.g), max(orb.b, 1e-4));
  float ang = acos(clamp(c, -1.0, 1.0)), near = max(ang - size * 0.8, 0.0);
  vec3 sum = vec3(hazy * (0.34 * exp(-near * 26.0) + 0.075 * exp(-near * 7.0)) * smoothstep(-0.1, 0.05, dir.y));
  if (ring > 0.0) {
    float at = (ang - 0.384) / 0.014;
    vec3 bow = vec3(exp(-at * at * 1.5), exp(-square(at - 0.35) * 1.3), exp(-square(at - 0.8)));
    bow += 0.35 * exp(-max(ang - 0.39, 0.0) * 9.0) * smoothstep(0.372, 0.39, ang);
    sum += bow * ring * 0.05 * (0.7 + 0.6 * noise3(NoiseSampler, dir * 7.0)) * smoothstep(0.0, 0.35, dir.y);
  }
  return tint * sum;
}

// Thin ice clouds far above all others, combed into threads by the wind
float threads(vec3 dir) {
  vec2 p = dir.xz / (max(dir.y, 0.0) + 0.14) * 1.5 + Wind.xy * 0.35;
  p = mat2(0.88, 0.47, -0.47, 0.88) * p;
  float bend = fbm3(NoiseSampler, vec3(p * 0.6, 1.5), 3);
  float comb = fbm3(NoiseSampler, vec3(p.x * 0.8 + bend * 2.2, p.y * 4.5 + bend * 5.0, 4.5), Low > 0.5 ? 3 : 6);
  float where = smoothstep(0.42, 0.72, fbm3(NoiseSampler, vec3(p * 0.4 + 9.0, 7.5), 3));
  return smoothstep(0.36, 0.85, comb) * where * smoothstep(0.02, 0.22, dir.y);
}

// How much of the sky he covers here. He stands so far away that his feet are below the horizon
float giant(vec3 dir) {
  float ahead = dot(dir.xz, Giant.xy);
  if (ahead <= 0.05) return 0.0;
  vec2 at = vec2(dot(dir.xz, vec2(-Giant.y, Giant.x)), dir.y) / ahead / Giant.z;
  at = vec2(at.x / 0.75 + 0.5, 0.92 - at.y);
  if (min(at.x, at.y) <= 0.0 || max(at.x, at.y) >= 1.0) return 0.0;
  return texture(GiantSampler, vec2((at.x + Giant.w) * 0.5, at.y)).r;
}

void main() {
  vec3 dir = rayOf(InvView, texCoord);
  float pixel = length(fwidth(dir)) * 0.7;
  float bySun = dot(dir, Sun), byMoon = dot(dir, Moon);
  float ground = smoothstep(-0.05, 0.02, dir.y);
  vec3 col = backdrop(dir);
  if (Night > 0.0) {
    float glare = 1.0 - 0.95 * exp(-acos(clamp(byMoon, -1.0, 1.0)) * 2.6);
    col += heavens(mat3(Turn) * dir, pixel) * Night * smoothstep(0.0, 0.35, dir.y) * glare;
    if (Five > 0.0) col += friends(dir, pixel) * Night;
  }
  col += aura(dir, SunOrb, bySun, SunSize, SunHazy, SunRing) + aura(dir, MoonOrb, byMoon, MoonSize, MoonHazy, MoonRing);

  vec3 orb = vec3(0.0);
  float disc = 0.0;
  if (byMoon > 0.8) {
    vec2 m = onDisc(dir, Moon, MoonSize);
    float r = length(m);
    disc = smoothstep(0.0, max(2.0 * pixel / MoonSize, 0.004), 1.0 - r) * ground;
    if (disc > 0.0) orb = moonFace(m, r);
  } else if (bySun > 0.8) {
    float r = length(onDisc(dir, Sun, SunSize));
    disc = smoothstep(0.0, max(2.0 * pixel / SunSize, 0.004), 1.0 - r) * ground;
    orb = SunOrb * (0.55 + 0.45 * sqrt(max(1.0 - r * r, 0.0)));
  }
  col = mix(col, orb, disc);
  float him = max(Hidden.x, Hidden.y) > 0.0 ? giant(dir) : 0.0;
  // The haze down there swallows his legs, but nothing shines through the rest of him
  col = mix(col, backdrop(dir) * 0.3, him * Hidden.x * mix(0.5, 1.0, smoothstep(0.0, 0.2, dir.y)));

  if (Wisps > 0.0) {
    float c = dot(dir, CloudDir), a = threads(dir) * Wisps;
    vec3 ice = CloudLight * (0.35 + 5.0 * hg(c, 0.6)) + Zenith * 0.5;
    col = mix(col, ice, a * 0.55);
  }
  // From a mountain you can look below the horizon, and there are no clouds down there
  vec4 cloud = mix(vec4(0.0, 0.0, 0.0, 1.0), clouds(dir), smoothstep(-0.012, 0.004, dir.y));
  col = mix(col * cloud.a, orb * peeks(cloud.a), disc) + cloud.rgb;
  col += dusty(dir) + flash(dir, cloud.a) * (1.0 - him * Hidden.y);
  col += vec3(0.62, 0.74, 1.0) * Bolt * (0.05 + 0.3 * (1.0 - cloud.a));
  // The fog needs to know where clouds are, so they can throw shadows into it
  fragColor = vec4(enc(col), cloud.a);
}
