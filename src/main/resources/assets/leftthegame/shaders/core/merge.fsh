#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:air.glsl>
#moj_import <leftthegame:dome.glsl>
#moj_import <leftthegame:surface.glsl>

uniform sampler2D LitSampler;
uniform sampler2D HazeSampler;
uniform sampler2D SolidDepthSampler;
uniform sampler2D SkySampler;
uniform sampler2D NoiseSampler;
uniform sampler2D DyeSampler;
uniform mat4 View;
uniform vec3 Light;
uniform vec3 LightColor;
uniform vec3 SunOrb;
uniform vec3 MoonOrb;
uniform vec3 Shut;
uniform vec3 Dye;
uniform float SunSize;
uniform float MoonSize;
uniform float Edge;
uniform float Calm;
uniform float Rain;
uniform float Under;
uniform float Clock;
uniform float Low;
uniform float Beat;

in vec2 texCoord;
out vec4 fragColor;

// What blindness and the darkness of a Warden leave over that far away
float left(float dist) { return 1.0 - Shut.z * smoothstep(Shut.x, Shut.y, dist); }

vec4 hazeAt(float depth) {
  vec2 size = vec2(textureSize(HazeSampler, 0)), grown = vec2(textureSize(DepthSampler, 0)) / size;
  float z = 1.0 / (1.0 - depth + 1e-5), all = 0.0;
  ivec2 base = ivec2(floor(texCoord * size - 0.5)) - 1;
  vec4 haze = vec4(0.0);
  for (int y = 0; y < 4; y++)
    for (int x = 0; x < 4; x++) {
      ivec2 q = clamp(base + ivec2(x, y), ivec2(0), ivec2(size) - 1);
      float d = 1.0 / (1.0 - texelFetch(DepthSampler, ivec2((vec2(q) + 0.5) * grown + 0.1), 0).r + 1e-5);
      float w = 1.0 / (0.03 + abs(d - z) / z);
      haze += texelFetch(HazeSampler, q, 0) * w;
      all += w;
    }
  return haze / all;
}

// Which way the waves lean, big ones and small ones. The noise starts over every 256, so these numbers have to
// fit or there'd be a cut somewhere
vec2 waves(vec2 p, float small) {
  vec2 lean = 0.4375 * steep3(NoiseSampler, vec3(p * 0.4375 + Clock * vec2(0.08, 0.04), Clock * 0.09));
  lean += 0.425 * steep3(NoiseSampler, vec3(p.yx * 1.0625 - Clock * vec2(0.06, 0.1), Clock * 0.15 + 5.0)).yx;
  return lean + small * steep3(NoiseSampler, vec3(p * 2.625 + Clock * vec2(0.13, -0.08), Clock * 0.25 + 9.0));
}

// Every lake has the color of its own place. 128 is the normal one
vec3 dyeAt(vec3 p) { return textureLod(DyeSampler, (p.xz + Cam.xz) / 1024.0, 0.0).rgb * 255.0 / 128.0; }

// Rings from rain drops, a few at a time in every block
vec2 drops(vec2 p) {
  vec2 push = vec2(0.0);
  for (int i = 0; i < 3; i++) {
    vec2 q = p * 1.6 + float(i) * 0.37, cell = floor(q);
    float time = Clock * 1.4 + hash1(vec3(cell, float(i))) * 9.0;
    vec2 to = q - cell - 0.25 - 0.5 * hash3(vec3(cell, float(i) + 3.0 * floor(time))).xy;
    float age = fract(time), r = length(to), off = r - age * 0.5;
    push += to / max(r, 1e-3) * sin(off * 45.0) * exp(-off * off * 260.0) * (1.0 - age);
  }
  return push;
}

vec3 skyIn(vec3 ray) {
  vec3 dir = normalize(vec3(ray.x, max(ray.y, 0.01), ray.z));
  vec4 cloud = clouds(dir);
  return (backdrop(dir) * cloud.a + cloud.rgb + flash(dir, cloud.a)) * (1.0 - Shut.z);
}

// The waves blur sun and moon, so from below they're only bright spots
float spot(vec3 dir, vec3 at, float size) {
  return smoothstep(0.0, 0.25, 1.0 - length(cross(dir, at)) / size) * step(0.0, dot(dir, at));
}

// Where a point is on the screen, with its depth
vec3 shown(vec3 p) {
  vec4 s = View * vec4(p, 1.0);
  return s.w > 0.0 ? s.xyz / s.w * 0.5 + 0.5 : vec3(-1.0);
}

// Fades out at the edges of the screen, because behind them we know nothing
float onScreen(vec2 at) {
  vec2 rim = smoothstep(0.0, 0.08, at) * smoothstep(0.0, 0.08, 1.0 - at);
  return rim.x * rim.y;
}

vec3 seen(vec2 at, vec3 back) { return mix(back, textureLod(LitSampler, at, 0.0).rgb, onScreen(at)); }

// Follows the reflection until it hits something you can see
vec3 mirror(vec3 p, vec3 ray, float open) {
  vec3 back = skyIn(ray) * open;
  // `cover` is how far away the thing is that the reflection is behind right now
  float len = 0.2, t = 0.04 + 0.2 * ign(gl_FragCoord.xy), own = length(p), cover = 0.0;
  bool hidden = false;
  int steps = Low > 0.5 ? 26 : 60;
  float grow = Low > 0.5 ? 1.2 : 1.085;
  for (int i = 0; i < steps; i++) {
    vec3 v = shown(p + ray * t);
    if (v.x < 0.0 || v.y < 0.0 || v.x > 1.0 || v.y > 1.0 || v.z >= 1.0) break;
    float d = textureLod(SolidDepthSampler, v.xy, 0.0).r;
    if (d < v.z) {
      float away = length(placeOf(v.xy, d)), hi = t;
      // It came out from behind something, and it's behind the next thing already. So it hit that one on the way
      bool passed = cover > 0.0 && away > cover + 1.0;
      if (passed || cover == 0.0) {
        float lo = t - len;
        for (int j = 0; j < 6; j++) {
          float mid = (lo + hi) * 0.5;
          vec3 m = shown(p + ray * mid);
          float e = textureLod(SolidDepthSampler, m.xy, 0.0).r, off = length(placeOf(m.xy, e));
          if (e < m.z && (!passed || off > cover + 1.0)) {
            hi = mid;
            v = m;
            away = off;
          } else lo = mid;
        }
      }
      if (passed || length(p + ray * hi) - away < 1.2 + len) return seen(v.xy, back) * left(away);
      cover = max(cover, away);
      hidden = hidden || away > own;
    } else cover = 0.0;
    len *= grow;
    t += len;
  }
  // Something was in the way but its lit side is off screen, so better dark than a leak of bright sky
  return hidden ? back * 0.25 : back;
}

vec3 water(vec3 p, vec3 dir, float dist, float depth, vec3 below) {
  vec2 at = mod(p.xz + Cam.xz, 4096.0);
  float sky = levelsOn(p + vec3(0.0, 0.5, 0.0)).x, open = pow(sky, 3.0), rain = Rain * smoothstep(0.94, 0.99, sky);
  // From below the water bends everything so much that small waves would tear the sky apart
  vec2 tilt = -waves(at, Under > 0.0 ? 0.18 : 0.26) * (Calm + 0.1 * rain) / (1.0 + dist * 0.02);
  if (rain > 0.0 && dist < 24.0) tilt += drops(at) * 0.22 * rain * (1.0 - dist / 24.0);
  vec3 up = normalize(vec3(tilt.x, 1.0, tilt.y));
  vec2 bent = clamp(texCoord + tilt * 0.05 / (1.0 + dist * 0.12), 0.001, 0.999);
  vec4 ground = textureLod(LitSampler, bent, 0.0);
  float under = textureLod(SolidDepthSampler, bent, 0.0).r;
  if (ground.a < 0.99 || under < depth) {
    ground.rgb = below;
    bent = texCoord;
    under = textureLod(SolidDepthSampler, bent, 0.0).r;
  }
  float far = length(placeOf(bent, under));
  ground.rgb *= left(far);
  if (Under > 0.0) {
    // From below you see the world above through a round window, and around it only the deep
    float c = max(dot(dir, up), 0.0), out_ = smoothstep(0.62, 0.74, c);
    vec3 deepBlue = Dye * cooler(Horizon * 0.2 + LightColor * 0.008) * vec3(0.3, 0.85, 0.9) * open * Beat;
    if (under >= 1.0) {
      // Water bends the light, so the whole sky fits in there, down to the horizon
      vec3 side = (dir - up * c) * 1.333;
      side /= max(length(side) / 0.995, 1.0);
      vec3 ray = side + up * sqrt(1.0 - dot(side, side));
      vec3 orb = SunOrb * spot(ray, Sun, SunSize) + MoonOrb * 0.6 * spot(ray, Moon, MoonSize);
      ground.rgb = skyIn(ray) + orb * peeks(clouds(ray).a) * (1.0 - Shut.z);
    }
    return mix(deepBlue, ground.rgb * vec3(0.75, 0.95, 1.0), out_);
  }
  float deep = max(far - dist, 0.0);
  vec3 dye = dyeAt(p), soak = exp(-vec3(0.55, 0.26, 0.2) / dye * deep);
  vec3 murk = dye * cooler(Horizon * 0.10 + LightColor * 0.012) * vec3(0.45, 0.8, 0.9) * open * Beat;
  vec3 inside = ground.rgb * soak + murk * (1.0 - soak);
  vec3 ray = reflect(dir, up);
  ray.y = abs(ray.y);
  float bare = mirrors(dot(-dir, up));
  float ndh = max(dot(up, normalize(Light - dir)), 0.0), rough = 0.0016 + 0.02 * Calm;
  float spike = rough / (PI * square(ndh * ndh * (rough - 1.0) + 1.0));
  float lit = shadowRaw(p + vec3(0.0, 0.1, 0.0));
  return mix(inside, mirror(p, ray, open), bare) + LightColor * min(spike, 60.0) * bare * lit * 0.35 * Beat;
}

// The sea of Distant Horizons is so far away that it only mirrors the sky
vec3 sea(vec3 color, float much) {
  vec3 dir = normalize(placeOf(texCoord, 1.0)), ray = vec3(dir.x, abs(dir.y), dir.z);
  vec2 at = shown(ray * 1000.0).xy;
  vec3 above = mix(skyIn(ray), lin(textureLod(SkySampler, at, 0.0).rgb), onScreen(at));
  return mix(color, mix(color * vec3(0.3, 0.6, 0.4), above, mirrors(ray.y)), much * step(dir.y, 0.0));
}

// Water that runs down is clear with streaks of foam in it, in steps as big as the pixels on blocks
vec3 falls(vec3 p, vec3 n, vec3 dir, float dist) {
  vec3 w = p + Cam;
  w.xz = mod(w.xz, 1024.0);
  float side = dot(w, abs(n.zyx)), foam = 0.0;
  if (unknown(p) >= 1.0 || runs(p - n * 0.1)) {
    vec2 g = floor(vec2(side, w.y + Clock * 4.0) * 16.0) / 16.0;
    foam = 0.4 * noise3(NoiseSampler, vec3(g.x * 5.0, g.y * 0.8, 2.0));
    foam += 0.25 * noise3(NoiseSampler, vec3(g.x * 9.0, g.y * 2.1, 8.0));
    foam += 0.35 * noise3(NoiseSampler, vec3(g.x * 16.0, g.y * 1.3, 4.0));
    foam = 0.1 + 0.7 * smoothstep(0.38, 0.72, foam);
    // It starts to foam on its way down, and a thin film on the ground hardly does
    vec3 inside = p - n * 0.1, up = vec3(0.0, 1.0, 0.0);
    float some = runs(inside + up) ? 1.0 : runs(inside - up) ? mix(1.0, 0.25, fract(w.y)) : 0.25;
    foam *= mix(some, 1.0, unknown(p));
    // Far away the streaks are smaller than a pixel
    foam = mix(foam, 0.45, smoothstep(40.0, 110.0, dist));
  }
  float bend = noise3(NoiseSampler, vec3(side * 3.0, w.y * 1.5 + Clock * 5.0, 5.0)) - 0.5;
  vec2 bent = clamp(texCoord + vec2(bend * 0.03 / (1.0 + dist * 0.2), 0.0), 0.001, 0.999);
  if (textureLod(LitSampler, bent, 0.0).a < 0.99) bent = texCoord;
  float far = length(placeOf(bent, textureLod(SolidDepthSampler, bent, 0.0).r)), deep = clamp(far - dist, 0.0, 1.0);
  vec3 dye = dyeAt(p), color = textureLod(LitSampler, bent, 0.0).rgb * left(far) * exp(-vec3(0.6, 0.3, 0.24) / dye * deep);
  vec3 level = levelsOn(p + n * 0.5);
  float open = pow(level.x, 3.0);
  color = mix(color, skyIn(reflect(dir, n)) * open, mirrors(dot(-dir, n)));
  float lit = shadowRaw(p + n * 0.1) * smoothstep(0.0, 0.12, level.x) * (0.3 + 0.7 * max(dot(n, Light), 0.0));
  // Foam is white. Only where the water isn't blue it has some of its color, and in blood red water all of it
  vec3 own = dye * vec3(0.28, 0.52, 1.0), white = mix(2.2 * own * own, vec3(1.0), smoothstep(0.1, 0.85, dye.b));
  return mix(color, 0.6 * white * (0.75 * tableAt(level.xy) + LightColor * lit * Beat), foam);
}

// Wet ground is a weak mirror, a puddle a good one
vec3 puddle(vec3 p, vec3 dir, float dist, float soaked, vec3 below) {
  vec2 at = mod(p.xz + Cam.xz, 4096.0);
  vec2 tilt = Rain > 0.0 && dist < 20.0 ? drops(at) * 0.1 * Rain * (1.0 - dist / 20.0) : vec2(0.0);
  vec3 up = normalize(vec3(tilt.x, 1.0, tilt.y)), ray = reflect(dir, up);
  ray.y = abs(ray.y);
  float much = (0.08 + 0.92 * pow(clamp(1.0 - dot(-dir, up), 0.0, 1.0), 4.0)) * soaked * soaked;
  return much < 0.008 ? below : mix(below, mirror(p, ray, 1.0), much);
}

void main() {
  ivec2 px = ivec2(gl_FragCoord.xy);
  float depth = texelFetch(DepthSampler, px, 0).r;
  vec4 lit = texelFetch(LitSampler, px, 0);
  vec3 color = lit.rgb;
  float dist = 400.0;
  if (depth < 1.0) {
    vec3 p = placeOf(texCoord, depth);
    dist = length(p);
    if (lit.a > 0.99) {
      vec3 n = straight(normalAt(DepthSampler, px, vec2(textureSize(DepthSampler, 0)), p));
      color = abs(n.y) < 0.5 ? falls(p, n, p / dist, dist) : water(p, p / dist, dist, depth, color);
    } else if (lit.a > 0.05) color = puddle(p, p / dist, dist, lit.a / 0.9, color);
    // From high up you see where the land ends, so there it fades away earlier
    float from = mix(0.78, 0.5, smoothstep(40.0, 140.0, Cam.y - 63.0));
    float edge = smoothstep(Edge * from, Edge * 0.97, length(p.xz));
    color = mix(color, lin(texelFetch(SkySampler, px, 0).rgb), edge);
  } else if (lit.a > 0.0) color = sea(color, lit.a / 0.9);
  if (Under > 0.0) color *= exp(-vec3(0.22, 0.07, 0.05) / Dye * dist);
  vec4 haze = hazeAt(depth);
  // Blindness and the darkness of a Warden come closer from all sides. Far fog goes dark with the sky
  haze.rgb *= 1.0 - Shut.z * min(dist / 24.0, 1.0);
  color = color * haze.a + haze.rgb;
  color *= left(dist);
  fragColor = vec4(enc(color), 1.0);
}
