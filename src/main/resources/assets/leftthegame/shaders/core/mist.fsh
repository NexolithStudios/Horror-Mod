#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:air.glsl>
#moj_import <leftthegame:surface.glsl>
#moj_import <leftthegame:film.glsl>

uniform sampler2D SceneSampler;
uniform sampler2D SkySampler;
uniform sampler2D GlowSampler;
uniform sampler2D BeyondSampler;
uniform mat4 View;
uniform mat4 LampsA;
uniform mat4 LampsB;
uniform mat4 FogLampsA;
uniform mat4 FogLampsB;
uniform vec3 Light;
uniform vec3 RayColor;
uniform vec3 NearColor;
uniform vec3 FarColor;
uniform float Open;
uniform float Dark;
uniform float Density;
uniform float Strength;
uniform float Fog;
uniform float Edge;
uniform float Beyond;
uniform float Dust;
uniform float Wither;
uniform float Beat;
// 1 while it only collects whatever glows in thick fog
uniform float Glowing;
// The game fills this in by itself
uniform float GameTime;

in vec2 texCoord;
out vec4 fragColor;

// The colors of the fog were picked for the first film look, and this is how that one worked
vec3 curve(vec3 c) { return mix(c, c * c * (3.0 - 2.0 * c), 0.35); }

vec3 uncurve(vec3 shown) {
  vec3 c = shown;
  for (int i = 0; i < 3; i++) c -= (curve(c) - shown) / (0.65 + 2.1 * c * (1.0 - c));
  return c;
}

// The light that has to go into finish.fsh now, so the same still comes out
vec3 asBefore(vec3 c, float ready) { return undevelop(curve(1.0 - exp(-1.25 * c)), ready) / Exposure; }

// The other way round: what would have looked like this back then
vec3 before(vec3 c) { return -log(max(1.0 - uncurve(develop(lin(c) * Exposure, 0.0)), 0.002)) / 1.25; }

// Light shafts: how much open sky is there between here and the sun or moon?
float shafts() {
  vec4 l = View * vec4(Light, 0.0);
  vec2 light = l.xy / l.w;
  float seen = l.w > 0.0 ? clamp(3.0 - 2.0 * max(abs(light.x), abs(light.y)), 0.0, 1.0) : 0.0;
  if (seen <= 0.0) return 0.6;
  // High up clouds get in the way too, but they let some of it through
  float cloudy = 0.7 * smoothstep(0.1, 0.35, Light.y);
  vec2 hop = (light * 0.5 + 0.5 - texCoord) / 22.0;
  vec2 uv = texCoord + hop * fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(0.0671, 0.00584))));
  float clear = 0.0;
  for (int i = 0; i < 22; i++) {
    vec2 at = clamp(uv, 0.001, 0.999);
    float open = step(0.99999, textureLod(DepthSampler, at, 0.0).r);
    open *= 1.0 - cloudy * (1.0 - textureLod(SkySampler, at, 0.0).a);
    clear += open * (1.0 - float(i) / 30.0) / 15.0;
    uv += hop;
  }
  return mix(0.6, mix(0.12, 1.4, clear), seen);
}

// `old` is the same picture in the old colors, before the film. Lamps can't add more than `room` to it
vec3 mist(vec3 scene, vec3 spot, vec3 dir, float dist, bool sky, float thick, out vec3 old, out vec3 room) {
  // Drain and darken things until only shapes are left, but let lava, fire and eyes burn.
  // Back then nothing was brighter than white
  vec3 was = scene / max(most(scene), 1.0);
  float grey = dot(was, vec3(0.3, 0.59, 0.11)), high = most(was);
  float vivid = 1.0 - min(was.r, min(was.g, was.b)) / max(high, 0.001);
  float burns = smoothstep(0.6, 0.85, vivid) * smoothstep(0.4, 0.8, high);
  vec3 drained = max(mix(was, vec3(grey), 0.45 - 0.4 * burns), 0.0);
  vec3 base = pow(drained, vec3(1.25 - 0.25 * Dark)) * (0.62 + 0.13 * Dark);
  base = mix(base, drained * (1.0 + 0.6 * Dark), burns);
  // The edge of the world already fades into the sky, so leave that part alone
  base = mix(base, drained, sky ? 1.0 : smoothstep(Edge * 0.9, Edge, length(spot.xz)));

  // Thicker low down, and slowly drifting past. Cam starts over every 32768 blocks, and so does this
  vec3 at = Cam + dir * min(dist, 34.0);
  float turn = GameTime * 6.2832;
  float drift = sin(at.x * 0.1300049 + sin(at.z * 0.0899296) + turn * 60.0);
  drift *= sin(at.z * 0.1100631 + sin(at.y * 0.2) + turn * 37.0);
  float low = Density * exp(-max(Cam.y - 64.0, 0.0) * 0.02) * (1.0 + 0.3 * drift);
  float rise = dir.y * 0.045;
  float path = abs(rise * dist) < 0.001 ? dist : (1.0 - exp(-rise * dist)) / rise;
  // Thin mist leaves the sky above you clear
  if (sky) low *= mix(1.0, 0.3, smoothstep(0.0, 0.28, dir.y) * (1.0 - thick));
  float fog = 1.0 - exp(-low * path);

  // The game's own fog always had the color of the sky low down
  vec3 air = enc(rim(dir)) * mix(0.04, 0.84, Open), color = mix(scene, air, fog);
  old = vec3(0.0);
  room = vec3(1.0);
  if (thick > 0.0) {
    // The closer you look to the sun or moon, the brighter the fog
    float ahead = max(dot(dir, Light), 0.0);
    float halo = 0.22 * pow(ahead, 3.0) + 0.5 * pow(ahead, 14.0) + 0.75 * pow(ahead, 90.0);
    vec3 near = NearColor * mix(0.12, 1.0, Open);
    vec3 far = FarColor * mix(0.05, 1.0, Open);
    vec3 deep = mix(near, far, smoothstep(4.0, 70.0, dist)) + RayColor * Open * halo * shafts();
    // Torches close to you still light up whatever is next to them. By day nobody sees that,
    // and lava and flames need less of it
    float lit = sky ? 0.0 : Dark * smoothstep(0.3, 0.85, levelsAt(spot).y) * (1.0 - smoothstep(12.0, 16.0, dist));
    lit *= 1.0 - 0.5 * smoothstep(1.0, 1.5, most(scene));
    vec3 today = lit > 0.0 ? before(scene) : vec3(0.0), top = mix(vec3(1.0), max(today, 1.0), lit);
    vec3 full = mix(mix(base, today, lit), deep, fog);
    room = max(1.0 - full * thick, 0.0);
    // Half-thick fog is mixed the way the old film did it. Whatever is brighter than the old white fades out first,
    // but not that fast right next to you
    vec3 thin = before(sky ? color : mix(was, air, fog));
    thin /= max(most(thin), 1.0);
    vec3 extra = lin(color) - asBefore(thin, 0.0);
    old = min(mix(thin, full, thick), mix(vec3(1.0), top, thick));
    color = enc(asBefore(old, Fog) + extra * pow(1.0 - thick, 2.0 - smoothstep(0.0, 0.5, lit)));
  }
  // The same while the mist itself is still on its way
  return mix(mix(scene, was, Fog), color, Strength);
}

// How much air a lamp lights up between here and whatever is behind it
float air(vec3 lamp, vec3 dir, float dist, float closest) {
  float along = dot(lamp, dir), off = sqrt(max(dot(lamp, lamp) - along * along, closest));
  return (atan((dist - along) / off) + atan(along / off)) / off;
}

// The same without the fog, where walls get in the way and the glow ends sooner
vec3 bulb(vec4 lamp, vec3 dir, float dist) {
  int kind = int(lamp.w);
  // Someone with a torch in their hand still needs a face
  float strength = fract(lamp.w) * (kind > 2 ? 0.2 : 1.0);
  // The old mist has its own warm lamps, and once it gets thick nothing else glows in it
  strength *= 1.0 - (kind == 0 || kind == 3 ? Strength : Fog);
  if (strength <= 0.0) return vec3(0.0);
  float along = dot(lamp.xyz, dir);
  strength *= air(lamp.xyz, dir, dist, 0.02) * exp(-0.3 * length(lamp.xyz - along * dir));
  if (strength < 1e-3) return vec3(0.0);
  vec3 close = dir * clamp(along, 0.0, max(dist - 0.1, 0.0));
  return FLAMES[kind] * strength * reaches(lamp, close, levelsAt(close).z);
}

// Adds light the way the old film did
vec3 kindle(vec3 color, vec3 more, inout float ready) {
  vec3 light = lin(color) * Exposure, shown = develop(light, ready);
  vec3 c = curve(1.0 - (1.0 - uncurve(shown)) * exp(-1.25 * more));
  float rest = most(shown) / max(most(c), 1e-4);
  light -= undevelop(shown, ready);
  ready = 1.0 - (1.0 - ready) * rest;
  return enc((undevelop(c, ready) + light * rest) / Exposure);
}

void main() {
  vec3 color = texture(SceneSampler, texCoord).rgb;
  float depth = texture(DepthSampler, texCoord).r;
  vec3 spot = placeOf(texCoord, depth);
  vec3 dir = normalize(spot);
  bool sky = depth >= 1.0;
  float dist = sky ? 260.0 : length(spot);
  if (sky && Beyond > 0.0) {
    float far = texture(BeyondSampler, texCoord).r;
    // Land of Distant Horizons gets as much fog as the last normal land in front of it
    if (far > 0.0 && far < 1.0) {
      dist = max(Beyond, 128.0);
      sky = false;
    }
  }
  float thick = smoothstep(0.008, 0.045, Density), ready = Fog;
  vec3 light = vec3(0.0), golden = vec3(0.0), old = vec3(0.0), room = vec3(1.0);
  if (Strength > 0.0) color = mist(color, spot, dir, dist, sky, thick, old, room);
  for (int i = 0; i < 4; i++) {
    light += bulb(LampsA[i], dir, dist) + bulb(LampsB[i], dir, dist);
    vec4 a = FogLampsA[i], b = FogLampsB[i];
    if (a.w > 0.0) golden += a.w * air(a.xyz, dir, dist, 0.012);
    if (b.w > 0.0) golden += b.w * air(b.xyz, dir, dist, 0.012);
    // Below zero is the Collector, and he's red
    if (a.w < 0.0) golden -= a.w * air(a.xyz, dir, dist, 0.012) * vec3(1.0, 0.09, 0.25);
  }
  // Blindness and the darkness of a Warden come closer from all sides
  light *= 0.1 * sqrt(Dust) * (1.0 - Shut.z * min(dist / 24.0, 1.0)) * left(dist);
  color = enc(lin(color) + light * Wither * Beat);
  golden *= vec3(1.0, 0.56, 0.16) * mix(0.02, 0.05, thick) * Dark * Strength * Wither * Beat;
  golden = min(golden, room);
  if (Glowing > 0.0) {
    old = min(old + golden, 1.0);
    fragColor = vec4(old, smoothstep(0.72, 1.07, most(old)) * ready);
    return;
  }
  // Bright fog spills over whatever stands in front of it
  if (ready > 0.0) golden += texture(GlowSampler, texCoord).rgb * 0.75;
  if (most(golden) > 1e-3) color = kindle(color, golden, ready);
  fragColor = vec4(color, 1.0 - ready);
}
