#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:air.glsl>
#moj_import <leftthegame:surface.glsl>

uniform sampler2D NoiseSampler;
uniform mat4 LampsA;
uniform mat4 LampsB;
uniform vec3 Light;
uniform vec3 LightColor;
uniform vec3 TorchLight;
uniform vec3 FogNear;
uniform vec3 FogFar;
uniform vec3 FogLight;
uniform vec3 Dye;
uniform float Density;
uniform float Fog;
uniform float Shafts;
uniform float Under;
uniform float Sea;
uniform float Clock;
uniform float Low;
uniform float Beyond;
uniform float Beat;
uniform float Wither;

in vec2 texCoord;
out vec4 fragColor;

// The glow in the air around a flame
vec3 bulb(vec4 lamp, vec3 dir, float dist) {
  float strength = fract(lamp.w) * (lamp.w < 3.0 ? 1.0 : 0.2);
  if (strength <= 0.0) return vec3(0.0);
  float along = dot(lamp.xyz, dir);
  float off = sqrt(max(dot(lamp.xyz, lamp.xyz) - along * along, 0.02));
  float glow = (atan((dist - along) / off) + atan(along / off)) / off * exp(-off * 0.3) * 0.1 * sqrt(Density);
  if (glow * strength < 1e-4) return vec3(0.0);
  vec3 close = dir * clamp(along, 0.0, max(dist - 0.1, 0.0));
  return FLAMES[int(lamp.w)] * strength * glow * reaches(lamp, close, levelsAt(close).z);
}

// Walks along the view and asks at every step whether the moon reaches it
void main() {
  vec2 size = vec2(textureSize(DepthSampler, 0));
  // Our pixels are bigger, so this is right between two of theirs. Without a nudge rounding decides
  ivec2 px = ivec2(texCoord * size + 0.1);
  float depth = texelFetch(DepthSampler, px, 0).r;
  vec3 p = placeOf(texCoord, depth), dir = normalize(p);
  bool sky = depth >= 1.0;
  float dist = sky ? 400.0 : length(p);
  // Most of what Distant Horizons draws is about as high as the sea
  if (sky && Beyond > 0.0 && dir.y < 0.0) dist = clamp(max(Cam.y - 63.0, 1.0) / -dir.y, min(Beyond, 400.0), 400.0);
  float reach = min(dist, Under > 0.0 ? 40.0 : 140.0);

  float c = dot(dir, Light), up = max(c, 0.0);
  float phase = (hg(c, 0.78) * 0.65 + hg(c, 0.2) * 0.35) * 4.0 * PI;
  float halo = 0.22 * pow(up, 3.0) + 0.5 * pow(up, 14.0) + 0.75 * pow(up, 90.0);
  // The land keeps its thin haze, but the sky above it stays clear enough to see
  float thin = sky ? mix(1.0, 0.3, smoothstep(0.0, 0.28, dir.y) * (1.0 - Fog)) : 1.0;
  float jump = ign(gl_FragCoord.xy), before = 0.0, through = 1.0;
  float open = 0.0, beams = 0.0, fire = 0.0;
  int steps = Low > 0.5 ? 18 : 36;
  for (int i = 0; i < steps; i++) {
    float next = reach * pow((float(i) + 1.0) / float(steps), 1.7);
    float t = mix(before, next, jump), len = next - before;
    before = next;
    vec3 q = dir * t, w = q + Cam;
    vec3 level = levelsAt(q);
    // Thin haze lies on the sea, thick fog on the ground in front of you
    float low = exp(-max(w.y - 63.0, 0.0) * 0.022);
    float deep = min(exp(-max(Cam.y - 64.0, 0.0) * 0.02 - q.y * 0.045), 1.5);
    float drift = 0.55 + 0.9 * noise3(NoiseSampler, w * vec3(0.055, 0.11, 0.055) + vec3(Clock * 0.05, 0.0, Clock * 0.03));
    float d = Density * mix(low, deep, Fog) * drift * thin * mix(0.5, 1.0, level.x);
    float lit = level.x > 0.03 ? shadowRaw(q) : 0.0;
    if (Under > 0.0) {
      d = 0.06;
      vec2 at = w.xz + Light.xz / max(Light.y, 0.2) * (62.9 - w.y);
      lit *= 0.3 + 2.4 * pow(noise3(NoiseSampler, vec3(at * 0.7 + Clock * 0.1, Clock * 0.3)), 3.0);
      // The rays get weaker on their way down instead of all ending at the same depth
      lit *= smoothstep(0.0, 0.5, level.x);
    }
    float left = exp(-d * len), part = through * (1.0 - left);
    // Deep down the game has no light left at all, but open water never gets completely black
    float murk = Under * Sea * 0.15 * exp(min(q.y, 0.0) * 0.05);
    open += part * max(level.x * level.x, murk);
    beams += part * lit;
    fire += part * pow(level.z, 3.0);
    through *= left;
  }
  if (dist > reach && Under <= 0.0) {
    float low = exp(-max(Cam.y + dir.y * reach - 63.0, 0.0) * 0.022);
    float rest = 1.0 - exp(-Density * thin * 0.35 * min(dist - reach, 400.0) * low);
    open += through * rest;
    beams += through * rest * 0.45;
    through *= 1.0 - rest;
  }

  vec3 low = mix(Away, Horizon * 1.3, mix(toward(dir, Sun), toward(dir, Moon), Night));
  vec3 air = mix(Zenith, low, 0.6) * 0.55;
  vec3 body = mix(air, mix(FogNear, FogFar, smoothstep(4.0, 70.0, dist)), Fog);
  vec3 beam = mix(LightColor * phase * Shafts, FogLight * halo * most(LightColor), Fog);
  if (Under > 0.0) {
    body = Dye * cooler(Horizon * 0.35 + LightColor * 0.012) * vec3(0.3, 0.85, 0.9);
    // The rays of a low sun don't get down here, but all of the water glows a bit instead
    body *= 1.0 + 2.5 * (1.0 - smoothstep(0.1, 0.45, Light.y));
    beam = Dye * cooler(LightColor) * phase * 0.09 * vec3(0.3, 0.8, 0.9);
  }
  vec3 sum = body * open + beam * beams + TorchLight * fire * 0.35;
  for (int i = 0; i < 4; i++) sum += (bulb(LampsA[i], dir, dist) + bulb(LampsB[i], dir, dist)) * Wither;
  fragColor = vec4(sum * Beat, through);
}
