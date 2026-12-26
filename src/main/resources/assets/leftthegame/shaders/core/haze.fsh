#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:air.glsl>
#moj_import <leftthegame:surface.glsl>

uniform sampler2D NoiseSampler;
uniform vec3 Light;
uniform vec3 LightColor;
uniform vec3 TorchLight;
uniform vec3 Dye;
uniform float Sea;
uniform float Clock;
uniform float Low;
uniform float Beat;

in vec2 texCoord;
out vec4 fragColor;

// Everything between you and what you see under water. Walks along the view and asks at every step whether the
// sun or the moon reaches it
void main() {
  vec2 size = vec2(textureSize(DepthSampler, 0));
  // Our pixels are bigger, so this is right between two of theirs. Without a nudge rounding decides
  ivec2 px = ivec2(texCoord * size + 0.1);
  float depth = texelFetch(DepthSampler, px, 0).r;
  vec3 p = placeOf(texCoord, depth), dir = normalize(p);
  float dist = depth >= 1.0 ? 400.0 : length(p), reach = min(dist, 40.0);

  float c = dot(dir, Light);
  float phase = (hg(c, 0.78) * 0.65 + hg(c, 0.2) * 0.35) * 4.0 * PI;
  float jump = ign(gl_FragCoord.xy), before = 0.0, through = 1.0;
  float open = 0.0, beams = 0.0, fire = 0.0;
  int steps = Low > 0.5 ? 18 : 36;
  for (int i = 0; i < steps; i++) {
    float next = reach * pow((float(i) + 1.0) / float(steps), 1.7);
    float t = mix(before, next, jump), len = next - before;
    before = next;
    vec3 q = dir * t, w = q + Cam;
    vec3 level = levelsAt(q);
    float lit = level.x > 0.03 ? shadowRaw(q) : 0.0;
    vec2 at = w.xz + Light.xz / max(Light.y, 0.2) * (62.9 - w.y);
    lit *= 0.3 + 2.4 * pow(noise3(NoiseSampler, vec3(at * 0.7 + Clock * 0.1, Clock * 0.3)), 3.0);
    // The rays get weaker on their way down instead of all ending at the same depth
    lit *= smoothstep(0.0, 0.5, level.x);
    float rest = exp(-0.06 * len), part = through * (1.0 - rest);
    // Deep down the game has no light left at all, but open water never gets completely black
    float murk = Sea * 0.15 * exp(min(q.y, 0.0) * 0.05);
    open += part * max(level.x * level.x, murk);
    beams += part * lit;
    fire += part * pow(level.z, 3.0);
    through *= rest;
  }

  vec3 body = Dye * cooler(Horizon * 0.35 + LightColor * 0.012) * vec3(0.3, 0.85, 0.9);
  // The rays of a low sun don't get down here, but all of the water glows a bit instead
  body *= 1.0 + 2.5 * (1.0 - smoothstep(0.1, 0.45, Light.y));
  vec3 beam = Dye * cooler(LightColor) * phase * 0.09 * vec3(0.3, 0.8, 0.9);
  vec3 sum = body * open + beam * beams + TorchLight * fire * 0.35;
  fragColor = vec4(sum * Beat, through);
}
