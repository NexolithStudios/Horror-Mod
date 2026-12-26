uniform sampler2D DepthSampler;
uniform sampler2D NearSampler;
uniform sampler2D FarSampler;
uniform sampler2D TableSampler;
uniform sampler3D LevelSampler;
uniform mat4 InvView;
uniform mat4 NearMat;
uniform mat4 FarMat;
uniform vec2 Reach;
uniform vec3 Cam;
uniform vec3 Shut;

float most(vec3 v) { return max(v.x, max(v.y, v.z)); }

// What blindness and the darkness of a Warden leave over that far away
float left(float dist) { return 1.0 - Shut.z * smoothstep(Shut.x, Shut.y, dist); }

vec3 placeOf(vec2 uv, float depth) {
  vec4 p = InvView * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
  return p.xyz / p.w;
}

vec3 placeAt(sampler2D depths, ivec2 px, vec2 size) {
  px = clamp(px, ivec2(0), ivec2(size) - 1);
  return placeOf((vec2(px) + 0.5) / size, texelFetch(depths, px, 0).r);
}

// Depth grows evenly along a flat surface. This is how much it's off halfway to the side
float bend(sampler2D depths, ivec2 px, ivec2 way, int far, vec2 size) {
  // The next pixel has nothing in between, so there it goes one further
  int all = max(far, 2), part = all / 2;
  ivec2 end = px + way * all;
  if (end != clamp(end, ivec2(0), ivec2(size) - 1)) return 9.0;
  float a = texelFetch(depths, px, 0).r, b = texelFetch(depths, px + way * part, 0).r, c = texelFetch(depths, end, 0).r;
  return 2.0 * abs(a - b + (c - a) * float(part) / float(all));
}

// One step to the side that belongs to the same surface, so edges stay clean
vec3 along(sampler2D depths, ivec2 px, ivec2 way, int far, vec2 size, vec3 p) {
  vec3 next = placeAt(depths, px + way * far, size) - p, last = p - placeAt(depths, px - way * far, size);
  float one = bend(depths, px, way, far, size), two = bend(depths, px, -way, far, size);
  // Fences and grass far away are flat on neither side, and then the closer one is the better guess
  if (min(one, two) > 3e-7) {
    one = dot(next, next);
    two = dot(last, last);
    // At the edge of the screen there's nothing on one side
    if (one * two == 0.0) return next + last;
  }
  return one > two ? last : next;
}

vec3 normalAt(sampler2D depths, ivec2 px, vec2 size, vec3 p) {
  // Far away or through a spyglass the next pixel is too close to tell, so look further to the side
  float wide = length(placeOf((vec2(px) + vec2(1.5, 0.5)) / size, texelFetch(depths, px, 0).r) - p);
  int far = clamp(int(ceil(dot(p, p) * 2e-5 / max(wide, 1e-6))), 1, 16);
  vec3 n = cross(along(depths, px, ivec2(1, 0), far, size, p), along(depths, px, ivec2(0, 1), far, size, p));
  return n / max(length(n), 1e-20);
}

// Blocks are never tilted just a bit, so that's only because we can't measure any better
vec3 straight(vec3 n) {
  float top = most(abs(n));
  return top > 0.985 ? sign(n) * step(vec3(top), abs(n)) : n;
}

// Blocks left a 0 in the last number, everything that moves a 1, and glowing eyes got added on top of that.
// Experience is half see-through, so it only left half of its number.
// Blocks that fall or get pushed move as well, but they look like blocks. They left a 0.9
bool body(float mark) { return mark > 0.45 && abs(mark - 0.902) > 0.005; }
// Whoever burns left a 0.95, and whoever shines without burning a 0.97
bool burning(float mark) { return abs(mark - 0.95) < 0.005; }
bool shining(float mark) { return abs(mark - 0.97) < 0.005; }
// Burning mobs and torches in someone's hand left a 0.8 where their flame is. If the holder burns too, that's 0.8 * 0.95
bool flame(float mark) { return abs(mark - 0.8) < 0.01 || abs(mark - 0.76) < 0.005; }

// 0 where the map of light levels still helps, 1 where it ends
float unknown(vec3 p) { return smoothstep(40.0, 47.0, most(abs(p))); }

// Sky light and torch light in the air there, both from 0 to 1. Where the map ends it's all open sky,
// unless it's already dark on the way there, like in a long cave.
// The third one is torch light too, but it doesn't wait until the walls got dark as well
vec3 levelsAt(vec3 p) {
  vec3 close = p * min(1.0, 46.0 / max(most(abs(p)), 1.0));
  vec4 cell = textureLod(LevelSampler, (close + Cam) / 128.0, 0.0);
  vec3 level = mix(vec3(1.0, 0.0, 0.0), min(cell.rgb / max(cell.a, 0.01), 1.0), smoothstep(0.01, 0.1, cell.a));
  return mix(level, vec3(smoothstep(0.0, 0.25, level.x), 0.0, 0.0), unknown(p));
}

// What the game itself lit this with
vec3 tableAt(vec2 level) {
  return lin(textureLod(TableSampler, clamp(level.yx * 0.9375, 0.03125, 0.96875), 0.0).rgb);
}

// The map of light levels also has marks where there's water, and where it runs
bool marked(vec3 p, vec4 which) {
  if (most(abs(p)) > 47.0) return false;
  float level = dot(texelFetch(LevelSampler, ivec3(floor(mod(p + Cam, 128.0))), 0), which);
  return int(level * 255.0 + 0.5) % 17 == 4;
}
bool wet(vec3 p) { return marked(p, vec4(1.0, 0.0, 0.0, 0.0)); }
bool runs(vec3 p) { return marked(p, vec4(0.0, 0.0, 1.0, 0.0)); }
bool warm(vec3 p) { return marked(p, vec4(0.0, 1.0, 0.0, 0.0)); }

// And marks on everything that shines by itself: whole blocks, flames, and other things with dark sides
const int NOTHING = 0, WHOLE = 1, FLAME = 2, SHADED = 3;
int markAt(vec3 p) {
  return int(texelFetch(LevelSampler, ivec3(floor(mod(p + Cam, 128.0))), 0).a * 255.0 + 0.5);
}
int shines(vec3 p) {
  if (most(abs(p)) > 47.0) return NOTHING;
  int mark = markAt(p);
  return mark == 2 ? WHOLE : mark == 251 ? FLAME : mark == 253 ? SHADED : NOTHING;
}

// A fire is taller than its block, and you see the back of it too. A wall next to it is no part of it
bool tongue(vec3 p, vec3 n) {
  if (abs(n.y) > 0.5 || most(abs(p)) > 46.0 || markAt(p - n * 0.03) < 250) return false;
  vec3 low = p - vec3(0.0, 0.4, 0.0);
  return shines(p + n * 0.03) == FLAME || shines(low - n * 0.03) == FLAME || shines(low + n * 0.03) == FLAME;
}

float mapAt(bool near, vec2 uv) {
  return near ? textureLod(NearSampler, uv, 0.0).r : textureLod(FarSampler, uv, 0.0).r;
}

// 1 where the sun or the moon can see this spot
float shadowRaw(vec3 p) {
  vec3 s = (NearMat * vec4(p, 1.0)).xyz;
  bool near = max(abs(s.x), abs(s.y)) < 0.97;
  if (!near) s = (FarMat * vec4(p, 1.0)).xyz;
  // From high up some of the land is too far away for the map
  if (most(abs(s)) > 0.99) return 1.0;
  s = s * 0.5 + 0.5;
  return step(s.z, mapAt(near, s.xy));
}

// From inside a tunnel nobody can tell how bright it is out there, but the map of shadows can
vec3 levelsOn(vec3 p) {
  vec3 level = levelsAt(p);
  float far = unknown(p);
  if (level.x < 1.0 && far > 0.0 && length(p) < 140.0) level.x = max(level.x, far * shadowRaw(p));
  return level;
}

// Warm, redstone and soul fire, then warm and soul fire again for the ones in someone's hand
const vec3 FLAMES[5] = vec3[](
  vec3(1.0, 0.48, 0.19), vec3(1.0, 0.03, 0.02), vec3(0.2, 0.75, 0.85), vec3(1.0, 0.48, 0.19), vec3(0.2, 0.75, 0.85)
);
const float LEVELS[5] = float[](14.0, 7.0, 10.0, 14.0, 10.0);

// Light gets one level darker with every block it walks
float levelOf(vec4 lamp, vec3 p) {
  vec3 to = abs(lamp.xyz - p);
  return LEVELS[int(lamp.w)] - to.x - to.y - to.z;
}

// If it's darker than that, there's a wall in between
float reaches(vec4 lamp, vec3 p, float torch) {
  float want = levelOf(lamp, p);
  return smoothstep(want - 4.0, want - 2.0, torch * 15.0);
}
