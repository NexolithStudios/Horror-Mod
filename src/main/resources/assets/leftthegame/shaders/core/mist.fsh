#version 150

uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
uniform mat4 View;
uniform mat4 InvView;
uniform mat4 LampsA;
uniform mat4 LampsB;
uniform vec3 LightDir;
uniform vec3 LightColor;
uniform vec3 NearColor;
uniform vec3 FarColor;
uniform vec3 Cam;
uniform float Open;
uniform float Dark;
uniform float Density;
uniform float Strength;
// The game fills these in by itself
uniform vec4 FogColor;
uniform float FogEnd;
uniform float GameTime;

in vec2 texCoord;
out vec4 fragColor;

// Light on whatever is behind the pixel, plus glow in the fog in front of it.
// A lamp with negative brightness is red
vec3 lamp(vec4 l, vec3 dir, float dist, vec3 spot, vec3 normal, vec3 surface, float haze) {
  if (l.w == 0.0) return vec3(0.0);
  vec3 tint = abs(l.w) * (l.w > 0.0 ? vec3(1.0, 0.56, 0.16) : vec3(1.0, 0.05, 0.04));
  vec3 to = l.xyz - spot;
  float gap = max(dot(to, to), 0.01);
  float facing = 0.15 + 0.85 * max(dot(normal, to / sqrt(gap)), 0.0);
  float along = dot(l.xyz, dir);
  float off = sqrt(max(dot(l.xyz, l.xyz) - along * along, 0.012));
  float glow = (atan((dist - along) / off) + atan(along / off)) / off;
  return tint * Dark * (surface * 2.4 * facing / (1.0 + gap * 0.55) + glow * haze);
}

void main() {
  vec3 scene = texture(SceneSampler, texCoord).rgb;
  float depth = texture(DepthSampler, texCoord).r;
  vec4 p = InvView * vec4(vec3(texCoord, depth) * 2.0 - 1.0, 1.0);
  vec3 spot = p.xyz / p.w;
  vec3 dir = normalize(spot);
  vec3 normal = cross(dFdx(spot), dFdy(spot));
  normal /= max(length(normal), 1e-20);
  bool sky = depth >= 0.99999;
  float dist = sky ? 260.0 : length(spot);
  float thick = smoothstep(0.008, 0.045, Density);

  // Drain and darken things until only shapes are left, but let lava, fire and eyes burn
  float grey = dot(scene, vec3(0.3, 0.59, 0.11));
  float high = max(scene.r, max(scene.g, scene.b));
  float vivid = 1.0 - min(scene.r, min(scene.g, scene.b)) / max(high, 0.001);
  float burns = smoothstep(0.6, 0.85, vivid) * smoothstep(0.4, 0.8, high);
  vec3 drained = mix(scene, vec3(grey), 0.45 - 0.4 * burns);
  vec3 base = pow(drained, vec3(1.25 - 0.25 * Dark));
  base *= mix(1.3 - 0.2 * Dark, 0.62 + 0.13 * Dark, thick);
  base = mix(base, drained * (1.0 + 0.6 * Dark), burns);
  // Vanilla fog already hides the edge of the world, so leave that part alone
  float edge = smoothstep(FogEnd * 0.9, FogEnd, length(spot.xz));
  base = sky ? drained : mix(base, drained, edge);

  // Thicker low down, and slowly drifting past
  vec3 at = Cam + dir * min(dist, 34.0);
  float turn = GameTime * 6.2832;
  float drift = sin(at.x * 0.13 + sin(at.z * 0.09) + turn * 60.0);
  drift *= sin(at.z * 0.11 + sin(at.y * 0.2) + turn * 37.0);
  float low = Density * exp(-max(Cam.y - 64.0, 0.0) * 0.02) * (1.0 + 0.3 * drift);
  float rise = dir.y * 0.045;
  float path = abs(rise * dist) < 0.001 ? dist : (1.0 - exp(-rise * dist)) / rise;
  float fog = 1.0 - exp(-low * path);

  // Light shafts: how much open sky is there between here and the sun or moon?
  vec4 l = View * vec4(LightDir, 0.0);
  vec2 light = l.xy / l.w;
  float seen = l.w > 0.0 ? clamp(3.0 - 2.0 * max(abs(light.x), abs(light.y)), 0.0, 1.0) : 0.0;
  vec2 hop = (light * 0.5 + 0.5 - texCoord) / 22.0;
  vec2 uv = texCoord + hop * fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(0.0671, 0.00584))));
  float clear = 0.0;
  for (int i = 0; i < 22; i++) {
    float d = textureLod(DepthSampler, clamp(uv, 0.001, 0.999), 0.0).r;
    clear += step(0.99999, d) * (1.0 - float(i) / 30.0) / 15.0;
    uv += hop;
  }
  float shafts = mix(0.6, mix(0.12, 1.4, clear), seen);

  // The closer you look to the sun or moon, the brighter the fog
  float toward = max(dot(dir, LightDir), 0.0);
  float halo = 0.22 * pow(toward, 3.0) + 0.5 * pow(toward, 14.0) + 0.75 * pow(toward, 90.0);
  vec3 near = NearColor * mix(0.12, 1.0, Open);
  vec3 far = FarColor * mix(0.05, 1.0, Open);
  vec3 thin = FogColor.rgb * mix(0.04, 0.84, Open);
  vec3 body = mix(thin, mix(near, far, smoothstep(4.0, 70.0, dist)), thick);
  body += LightColor * Open * halo * shafts * thick;
  vec3 color = mix(base, body, fog);
  float haze = mix(0.02, 0.05, thick);
  for (int i = 0; i < 4; i++) {
    color += lamp(LampsA[i], dir, dist, spot, normal, drained, haze);
    color += lamp(LampsB[i], dir, dist, spot, normal, drained, haze);
  }

  // The alpha says how much of this should glow
  color = mix(scene, color, Strength);
  fragColor = vec4(color, smoothstep(0.72, 1.07, max(color.r, max(color.g, color.b))));
}
