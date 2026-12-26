#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:surface.glsl>

uniform sampler2D SceneSampler;
uniform sampler2D SolidSampler;
uniform sampler2D SolidDepthSampler;
uniform sampler2D CornerSampler;
uniform sampler2D NoiseSampler;
uniform sampler2D LampSampler;
uniform sampler2D SkySampler;
uniform sampler2D BeyondSampler;
uniform mat4 LampsA;
uniform mat4 LampsB;
uniform vec4 Lookouts;
uniform vec3 Light;
uniform vec3 LightColor;
uniform vec3 Part;
uniform float Penumbra;
uniform float Under;
uniform float Clock;
uniform float Low;
uniform float Wet;
uniform float Beyond;
uniform float Lamps;
uniform float Beat;
uniform float Wither;
uniform float Hides;
uniform vec3 Dye;
uniform vec3 Shut;

in vec2 texCoord;
out vec4 fragColor;

const vec2 DISK[16] = vec2[](
  vec2(-0.942, -0.399), vec2(0.945, -0.768), vec2(-0.094, -0.929), vec2(0.344, 0.293),
  vec2(-0.915, 0.457), vec2(-0.815, -0.879), vec2(-0.382, 0.276), vec2(0.974, 0.756),
  vec2(0.443, -0.975), vec2(0.537, -0.473), vec2(-0.264, -0.418), vec2(0.791, 0.190),
  vec2(-0.241, 0.997), vec2(-0.814, 0.914), vec2(0.199, 0.786), vec2(0.143, -0.141)
);

// Soft shadows that stay on the texture's own pixels, so they look like they belong here
float shadowAt(vec3 p, vec3 n, bool flatFace) {
  vec3 w = p + n * 0.035;
  float seed;
  if (flatFace && length(p) < 40.0) {
    vec3 g = floor((w + Part) * 16.0) + 0.5;
    w = mix(g / 16.0 - Part, w, abs(n));
    seed = hash1(g + mod(floor(Cam - Part + 0.5), 64.0) * 16.0);
  } else {
    seed = ign(gl_FragCoord.xy);
  }
  w += n * 0.03 + Light * 0.04;
  vec3 s = (NearMat * vec4(w, 1.0)).xyz;
  bool near = max(abs(s.x), abs(s.y)) < mix(0.82, 0.97, seed);
  float gone = 0.0;
  if (!near) {
    s = (FarMat * vec4(w + n * 0.12 + Light * 0.1, 1.0)).xyz;
    gone = smoothstep(0.85, 0.98, max(abs(s.x), abs(s.y)));
    if (gone >= 1.0) return 1.0;
  }
  // From high up some of the land is too far away for the map
  if (s.z > 0.999) return 1.0;
  s = s * 0.5 + 0.5;
  float a = seed * 6.2832;
  mat2 spin = mat2(cos(a), sin(a), -sin(a), cos(a));
  // One block, measured on the map
  float block = 0.5 / (near ? Reach.x : Reach.y);
  float sum = 0.0, hits = 0.0;
  int taps = Low > 0.5 ? 7 : 16;
  // Looks right in the middle first, or thin things would have holes in their shadow
  for (int i = 0; i <= taps / 2; i++) {
    float d = mapAt(near, i == 0 ? s.xy : s.xy + spin * DISK[i] * block * 0.7);
    if (d < s.z) { sum += d; hits += 1.0; }
  }
  if (hits == 0.0) return 1.0;
  // The further away something is, the softer its shadow
  float gap = (s.z - sum / hits) * 500.0;
  float soft = clamp(gap * Penumbra, near ? 0.035 : 0.16, 0.9) * block, lit = 0.0;
  for (int i = 0; i < taps; i++) lit += step(s.z, mapAt(near, s.xy + spin * DISK[i] * soft));
  return mix(lit / float(taps), 1.0, gone);
}

vec4 cornersAt(float depth) {
  if (Low > 0.5) return vec4(1.0, 0.0, 0.0, 0.0);
  vec2 size = vec2(textureSize(CornerSampler, 0)), grown = vec2(textureSize(DepthSampler, 0)) / size;
  vec2 at = texCoord * size - 0.5;
  ivec2 base = ivec2(floor(at)) - 1;
  float z = 1.0 / (1.0 - depth + 1e-6), all = 0.0;
  vec4 sum = vec4(0.0);
  for (int y = 0; y < 4; y++)
    for (int x = 0; x < 4; x++) {
      ivec2 q = clamp(base + ivec2(x, y), ivec2(0), ivec2(size) - 1);
      float d = texelFetch(DepthSampler, ivec2((vec2(q) + 0.5) * grown + 0.1), 0).r;
      float w = 1.0 / (0.02 + abs(1.0 / (1.0 - d + 1e-6) - z) / z);
      sum += texelFetch(CornerSampler, q, 0) * w;
      all += w;
    }
  return sum / all;
}

// Two lamps near you look around in all six directions, so whatever stands in their light throws a shadow
float lampShadow(int row, float close, vec3 v, vec3 n) {
  v += n * 0.05;
  vec3 a = abs(v), d, u = vec3(0.0, 1.0, 0.0);
  int face;
  if (a.y >= a.x && a.y >= a.z) { d = vec3(0.0, sign(v.y), 0.0); u = vec3(1.0, 0.0, 0.0); face = v.y > 0.0 ? 4 : 5; }
  else if (a.x >= a.z) { d = vec3(sign(v.x), 0.0, 0.0); face = v.x > 0.0 ? 0 : 1; }
  else { d = vec3(0.0, 0.0, sign(v.z)); face = v.z > 0.0 ? 2 : 3; }
  float z = dot(v, d), far = 24.0;
  if (z < close) return 1.0;
  vec2 uv = vec2(dot(v, cross(d, u)), dot(v, u)) / z * 0.5 + 0.5;
  float want = 0.5 + 0.5 * (far + close) / (far - close) - far * close / (far - close) / (z * 0.99 - 0.02);
  float t = ign(gl_FragCoord.xy) * 6.2832, lit = 0.0;
  mat2 spin = mat2(cos(t), sin(t), -sin(t), cos(t));
  int taps = Low > 0.5 ? 5 : 12;
  for (int i = 0; i < taps; i++) {
    vec2 q = clamp(uv + spin * DISK[i] * 0.011, 0.001, 0.999);
    q = (q + vec2(float(face % 3), float(face / 3 + row * 2))) / vec2(3.0, 4.0);
    lit += step(want, textureLod(LampSampler, q, 0.0).r);
  }
  return lit / float(taps);
}

vec3 lampLight(int i, vec3 p, vec3 n, float torch) {
  vec4 lamp = i < 4 ? LampsA[i] : LampsB[i - 4];
  float strength = fract(lamp.w);
  vec3 to = lamp.xyz - p;
  float gap = max(dot(to, to), 0.02);
  // The one in your hand is so close to everything that it has to be gentle there, but it reaches further
  strength *= lamp.w < 3.0 ? 2.5 / (0.8 + gap) : 12.0 / (4.0 + gap);
  strength *= (0.12 + 0.88 * max(dot(n, to / sqrt(gap)), 0.0)) * (1.0 - smoothstep(60.0, 200.0, gap));
  if (strength < 5e-4) return vec3(0.0);
  float seen = reaches(lamp, p + n * 0.5, torch);
  if (i == int(Lookouts.x)) seen = mix(seen, lampShadow(0, Lookouts.z, -to, n), fract(Lookouts.x) / 0.9);
  else if (i == int(Lookouts.y)) seen = mix(seen, lampShadow(1, Lookouts.w, -to, n), fract(Lookouts.y) / 0.9);
  return FLAMES[int(lamp.w)] * strength * seen;
}

// There are always more torches than we have room for. For those the light level has to do:
// it drops by one with every block, so it also tells how far away the flame is
float others(int count, vec3 p, vec3 n, float torch, float shine) {
  if (!warm(p)) return 0.0;
  float known = 0.0;
  for (int i = 0; i < count; i++) {
    vec4 lamp = i < 4 ? LampsA[i] : LampsB[i - 4];
    float off = abs(levelOf(lamp, p) - torch);
    known = max(known, min(fract(lamp.w) / (0.85 * shine), 1.0) * (1.0 - smoothstep(1.5, 3.0, off)));
  }
  float gap = max(14.0 - torch, 0.0);
  return (1.0 - known) * shine * (0.3 + 0.3 * max(n.y, 0.0)) * 2.3 / (0.8 + gap * gap);
}

// Where the waves above bundle the light: a swaying net around patches of calm water
float caustics(vec3 p, float waves) {
  vec2 at = p.xz + Cam.xz + Light.xz / max(Light.y, 0.2) * (waves - p.y - Cam.y);
  vec3 slow = vec3(at * 0.7, Clock * 0.3), fast = vec3(at * 2.2, Clock * 0.5);
  vec2 sway = vec2(noise3(NoiseSampler, slow), noise3(NoiseSampler, slow.yxz + 7.0));
  sway += 0.45 * vec2(noise3(NoiseSampler, fast), noise3(NoiseSampler, fast.yxz + 3.0));
  at = at * 0.85 + 0.8 * sway;
  vec2 cell = floor(at);
  float one = 9.0, two = 9.0;
  for (int i = 0; i < 9; i++) {
    vec2 near = cell + vec2(i % 3, i / 3) - 1.0;
    vec3 h = hash3(vec3(near, 3.0));
    float far = length(near + 0.5 + 0.42 * sin(Clock * (0.4 + 0.6 * h.z) + h.xy * 2.0 * PI) - at);
    two = min(two, max(one, far));
    one = min(one, far);
  }
  // The knots are the brightest, and some threads are thicker than others
  return 0.6 + 4.0 * one * one * exp(-(two - one) * mix(7.0, 18.0, sway.x - 0.25));
}

// Water hides exactly this much, once or twice. Glass and ice hide more or less
bool likeWater(float covered) { return min(abs(covered - Hides), abs(covered - Hides * (2.0 - Hides))) < 0.005; }

// Up close we know where water is. Further away only slime hides as much, but that's green
bool isWater(vec3 p, vec3 n, vec4 seen) {
  if (most(abs(p)) < 46.0) {
    // From below there can be ice or glass right on top of it
    if (Under > 0.5 && !likeWater(seen.a)) return false;
    if (abs(n.y) < 0.5) return Under < 0.5 && wet(p - n * 0.1) && !wet(p + n * 0.1);
    return wet(p - n * 0.1) || wet(p + n * 0.1);
  }
  if (likeWater(seen.a)) {
    vec3 color = lin(seen.rgb) / max(tableAt(vec2(1.0, 0.0)), 1e-3);
    if (color.g < 2.5 * color.b) return true;
  }
  // Some water is just as green, but the top of a lake is never at the edge of a block
  return n.y > 0.97 && abs(fract(p.y + Cam.y) - 0.8889) < min(0.02 + length(p) * 0.0005, 0.08);
}

float blue(vec3 c) { return c.b / max(max(c.r, c.g), 1e-4); }

// Behind the normal world comes the land of Distant Horizons. It gets the same light everywhere.
// The last number says where it has water, up to 0.9, because 1 is the water of the game
vec4 beyond(vec3 scene) {
  ivec2 px = ivec2(gl_FragCoord.xy);
  vec3 sky = texelFetch(SkySampler, px, 0).rgb;
  float far = texelFetch(BeyondSampler, px, 0).r;
  if (far <= 0.0 || far >= 1.0) {
    // No land here. But it blurs the sky and cuts off everything brighter than white, so we put ours back
    float other = most(abs(enc(scene) - min(sky, 1.0)));
    return vec4(mix(lin(sky), scene, smoothstep(0.04, 0.1, other)), 0.0);
  }
  vec3 given = max(tableAt(vec2(1.0, 0.0)), 1e-3);
  float sea = smoothstep(1.25, 1.7, blue(scene / given));
  return vec4(scene * (1.0 + LightColor * max(Light.y, 0.0) * 0.8 / given), 0.9 * sea);
}

// The game shades everything that moves by two lights high above, always the same ones
float shaded(vec3 n) {
  float one = max(dot(n, vec3(0.1617, 0.8085, -0.5659)), 0.0), two = max(dot(n, vec3(-0.1617, 0.8085, 0.5659)), 0.0);
  return min(0.4 + 0.6 * (one + two), 1.0);
}

void main() {
  vec2 size = vec2(textureSize(DepthSampler, 0));
  ivec2 px = ivec2(gl_FragCoord.xy);
  float depth = texelFetch(DepthSampler, px, 0).r, solid = texelFetch(SolidDepthSampler, px, 0).r;
  vec4 seen = texelFetch(SceneSampler, px, 0);
  vec3 scene = lin(seen.rgb);
  if (depth >= 1.0) {
    fragColor = Beyond > 0.0 ? beyond(scene) : vec4(scene, 0.0);
    return;
  }
  vec3 p = placeAt(DepthSampler, px, size), n = normalAt(DepthSampler, px, size, p);
  bool water = solid - depth > 1e-7 && isWater(p, straight(n), seen);
  // From below we can't tell how high the water goes, but most of it is as high as the sea
  float corners = 1.0, waves = 62.9;
  vec3 fire = vec3(0.0);
  if (water) {
    waves = p.y + Cam.y;
    // Lights the ground below for now, the water itself comes later
    scene = lin(texelFetch(SolidSampler, px, 0).rgb);
    if (solid >= 1.0) { fragColor = vec4(scene, 1.0); return; }
    p = placeAt(SolidDepthSampler, px, size);
    n = normalAt(SolidDepthSampler, px, size, p);
  } else {
    vec4 around = cornersAt(depth);
    corners = mix(around.r, 1.0, smoothstep(60.0, 130.0, length(p)));
    fire = around.gba;
    // Blindness and the darkness of a Warden hide what's behind colored glass as well
    if (Shut.z > 0.0 && solid - depth > 1e-7) {
      float far = solid < 1.0 ? length(placeOf(texCoord, solid)) : 400.0, gone = Shut.z * smoothstep(Shut.x, Shut.y, far);
      scene = lin(max(seen.rgb - texelFetch(SolidSampler, px, 0).rgb * (1.0 - seen.a) * gone, 0.0));
    }
    // Right below ice the game's own water stays, and that one is far too blue. It's a bit higher at the edge
    if (Under > 0.5 && solid - depth > 1e-7) {
      bool own = wet(p - n * 0.1) || (abs(n.y) > 0.5 && abs(fract(p.y + Cam.y) - 0.94) < 0.055);
      vec3 teal = dot(scene, vec3(0.2, 0.6, 0.2)) * vec3(0.5, 1.0, 1.05);
      if (own) scene = mix(scene, teal, smoothstep(1.4, 2.4, blue(scene)));
    }
  }
  float mark = texelFetch(SolidSampler, px, 0).a;
  // Colored glass with a creature behind it is still a block
  bool moves = body(mark) && (water || solid - depth < 1e-7);
  // Whoever turns around does it slowly, so nothing in here may change all at once
  if (!moves) n = straight(n);
  vec3 dir = normalize(p);
  bool flatFace = most(abs(n)) > 0.999;
  vec3 air = p + n * (flatFace && !moves ? 0.5 : 0.1);
  vec2 level = levelsOn(air).xy;

  // Undo the game's own light to learn what color the block really is
  float block = dot(n * n, vec3(0.6, n.y > 0.0 ? 1.0 : 0.5, 0.8)), side = flatFace ? block : 0.9;
  side = pow(moves ? shaded(n) : side, 2.2);
  // Whoever burns is drawn as bright as a torch
  float torch = moves && burning(mark) ? 14.0 / 15.0 : 0.0;
  // Low quality doesn't look for flames around, but they still get a bit of light from their own
  if (Low > 0.5 && torch > 0.0) fire = FLAMES[0] * 0.25;
  // Whoever shines got white light, no matter how dark it is there
  bool glows = moves && shining(mark);
  vec3 table = glows ? vec3(1.0) : tableAt(vec2(level.x, max(level.y, torch))), given = table * side;
  vec3 albedo = scene / max(given, 3e-4);
  float peak = most(albedo);
  albedo *= min(1.0, 0.6 / max(peak, 1e-4));

  // Flames and lava burn brighter than white, and from whole blocks only the brightest spots.
  // Just below the surface, because a carpet on top of a lamp doesn't glow
  float burns = 0.0;
  int kind = moves ? NOTHING : shines(p - n * 0.03);
  // Sparks fly a bit above their torch
  if (kind == NOTHING && !moves && !flatFace) kind = shines(p - vec3(0.0, 0.4, 0.0));
  bool held = flame(mark);
  if (held || (kind == NOTHING && !moves && flatFace && tongue(p, n))) kind = FLAME;
  if (kind == FLAME) corners = 1.0;
  if (kind != NOTHING) {
    // The game lights soul fire a lot weaker than normal fire
    float fed = most(tableAt(held ? vec2(0.0, 1.0) : level + vec2(0.0, 1.0 / 15.0)));
    float own = kind == FLAME ? 1.0 : side, bright = most(scene) / own / max(fed, most(table));
    burns = kind == WHOLE ? smoothstep(0.6, 0.82, bright) : smoothstep(0.5, 0.85, bright);
    scene /= mix(1.0, own, burns);
  }
  // Some mods paint their glowing eyes another way. Those we know by a color so pure that no torch could make it
  float eyes = clamp(mark - 1.0, 0.0, 1.0);
  vec3 tint = scene / max(tableAt(vec2(min(level.x, 0.9), 1.0)), 1e-3);
  float top = most(tint), pure = 1.0 - min(tint.r, min(tint.g, tint.b)) / max(top, 1e-4);
  float glare = smoothstep(0.55, 0.75, top) * smoothstep(0.9, 0.98, pure);
  // Far away we don't know where torches are, but nothing next to one is as bright as the flame
  glare = max(glare, smoothstep(0.72, 0.82, top) * step(top, 1.15) * unknown(p));
  // The top of a block is never a flame, unless it's as red as lava and as low
  if (n.y > 0.5) glare *= step(tint.g, 0.4 * tint.r) * smoothstep(0.04, 0.09, abs(fract(p.y + Cam.y + 0.5) - 0.5));
  if (!glows) eyes = max(eyes, glare);
  burns = max(burns, eyes * smoothstep(2.5, 5.0, peak) * (1.0 - smoothstep(0.05, 0.2, most(given))));
  // Bodies glow a lot softer than eyes, and only where they're bright
  if (glows) burns = 0.2 * smoothstep(0.1, 0.7, peak);

  // Moonlight is blue already, so ice and blue wool would shine like neon signs
  float neon = Lamps * level.x * smoothstep(1.3, 2.2, blue(albedo)) * smoothstep(0.7, 1.0, albedo.g / max(albedo.r, 1e-4));
  if (kind == NOTHING && eyes < 0.5 && !glows && neon > 0.0) {
    vec3 calm = mix(albedo, dot(albedo, vec3(0.2, 0.7, 0.1)) * vec3(0.85, 1.0, 1.25), 0.85 * neon);
    scene *= calm / max(albedo, 1e-4);
    albedo = calm;
  }

  // Rain soaks into the ground, and where it's a bit deeper it stays as a puddle
  float soaked = 0.0;
  if (Wet > 0.0 && n.y > 0.5 && !water && !moves && Under < 0.5) {
    vec2 at = p.xz + Cam.xz;
    float pool = smoothstep(0.45, 0.54, fbm3(NoiseSampler, vec3(at * 0.23, 3.5), 4));
    soaked = Wet * smoothstep(0.94, 0.99, level.x) * mix(0.35, 1.0, pool);
    albedo *= 1.0 - 0.6 * soaked;
    scene *= 1.0 - 0.6 * soaked;
  }

  float ndl = dot(n, Light);
  // Plants are so thin that it gets everywhere, and beams of light have no dark side
  float even = moves ? smoothstep(1.0, 1.5, peak) : flatFace ? 0.0 : 1.0;
  float facing = mix(max(ndl, 0.0), clamp(ndl * 0.3 + 0.42, 0.0, 1.0), even);
  // Leaves let some light through from behind
  float leaf = smoothstep(0.12, 0.4, (albedo.g - max(albedo.r * 0.95, albedo.b)) / max(most(albedo), 1e-4));
  float behind = moves ? 0.0 : leaf * (0.10 + 0.55 * pow(max(dot(dir, Light), 0.0), 6.0));
  vec3 sun = LightColor * (facing + behind) * smoothstep(0.0, 0.12, level.x);
  // When the light only just touches a side, all of it has to be on the same side of that light
  if (most(sun) > 0.0) sun *= shadowAt(p, ndl > -0.001 * length(p) ? n : -n, flatFace);
  if (water || (Under > 0.0 && wet(p + n * 0.1))) {
    float deep = max((1.0 - level.x) * 15.0 - 0.5, 0.0);
    vec3 dye = mix(vec3(1.0), Dye, Under);
    // Moonlight is too weak for a strong net
    sun *= exp(-vec3(0.32, 0.12, 0.09) / dye * deep) * mix(1.0, caustics(p, waves), min(deep, 1.0) * (1.0 - 0.4 * Lamps));
  }
  vec3 lamps = vec3(0.0);
  int count = Low > 0.5 ? 4 : 8;
  for (int i = 0; i < count; i++) lamps += lampLight(i, p, n, level.y);
  // By day nobody sees a torch outside
  float shine = mix(1.0, Lamps, level.x * level.x);
  lamps += FLAMES[0] * others(count, air, n, level.y * 15.0, shine);
  if (kind != FLAME) lamps += fire * shine;

  // The game makes the sides of creatures a lot darker than those of blocks. Whatever is brighter than
  // that, like names and beams of light, wasn't shaded at all
  if (moves && kind != FLAME) scene *= mix(pow(block, 2.2) / side, 1.0, smoothstep(1.0, 1.5, peak));
  // Torches near you light things for real, so the game's own torch light steps back a bit
  vec3 warmth = glows ? vec3(0.0) : 1.0 - tableAt(vec2(level.x, 0.0)) / max(table, 1e-4);
  scene *= 1.0 - 0.35 * clamp(warmth, 0.0, 1.0) * (1.0 - burns) * (1.0 - smoothstep(14.0, 24.0, length(p)));
  vec3 color = scene * mix(corners * corners, 1.0, burns) * (1.0 + 7.0 * burns * shine);
  color += albedo * (sun * mix(corners, 1.0, 0.35) + lamps * corners * Wither) * Beat;
  // Below 1 it's not water, only how much the wet ground mirrors
  fragColor = vec4(color, water ? 1.0 : soaked * 0.9 * (1.0 - Low));
}
