#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:surface.glsl>

uniform sampler2D SolidSampler;
uniform sampler2D SolidDepthSampler;
uniform float Low;
uniform float Flames;

in vec2 texCoord;
out vec4 fragColor;

// How boxed in each spot is: corners, under leaves, between roots. Next to that the light of flames that
// move, because whoever burns has them all around
void main() {
  vec2 size = vec2(textureSize(DepthSampler, 0));
  // Our pixels are bigger, so this is right between two of theirs. Without a nudge rounding decides
  ivec2 px = ivec2(texCoord * size + 0.1);
  float depth = texelFetch(DepthSampler, px, 0).r;
  if (depth >= 1.0 || Low > 0.5) { fragColor = vec4(1.0, 0.0, 0.0, 0.0); return; }
  vec3 p = placeAt(DepthSampler, px, size), n = normalAt(DepthSampler, px, size, p);
  if (!body(texelFetch(SolidSampler, px, 0).a)) n = straight(n);
  float dist = length(p), reach = 1.6 + dist * 0.02;
  ivec2 k = ivec2(gl_FragCoord.xy) & 3;
  float spin = (float(k.x * 4 + k.y) + 0.5) / 16.0;
  float jump = fract(float(k.y * 4 + k.x) * 0.61803 + 0.5);
  float wide = clamp(reach / dist * 0.9, 0.004, 0.22);
  float shut = 0.0;
  vec3 fire = vec3(0.0);
  for (int i = 0; i < 6; i++) {
    float a = (float(i) + spin) * PI / 3.0;
    vec2 way = vec2(cos(a), sin(a)) * wide * vec2(size.y / size.x, 1.0);
    float worst = 0.0, last = 0.0;
    int hits = 0;
    for (int j = 1; j <= 4; j++) {
      float s = pow((float(j) - 0.5 + jump * 0.9) / 4.6, 1.6);
      vec2 uv = texCoord + way * s;
      if (uv.x < 0.0 || uv.y < 0.0 || uv.x > 1.0 || uv.y > 1.0) continue;
      ivec2 at = ivec2(uv * size);
      vec4 there = Flames > 0.0 ? texelFetch(SolidSampler, at, 0) : vec4(0.0);
      bool burns = flame(there.a);
      // Behind colored glass a flame is further away than the glass
      vec3 q = placeOf(uv, burns ? texelFetch(SolidDepthSampler, at, 0).r : textureLod(DepthSampler, uv, 0.0).r) - p;
      float gap = length(q);
      float rise = dot(q, n) / max(gap, 1e-3);
      float near = clamp(1.0 - gap / reach, 0.0, 1.0);
      if (burns) { fire += lin(there.rgb) * near * (0.6 + 0.4 * rise); continue; }
      last = (rise - 0.06) * near * 1.35;
      if (last > 0.0) hits++;
      worst = max(worst, last);
    }
    // Bars, fences and the edges of glass are so thin that most light gets past them
    if (hits == 1 && last <= 0.0) worst *= 0.3;
    shut += clamp(worst, 0.0, 1.0);
  }
  fragColor = vec4(clamp(1.0 - shut / 6.0 * 1.55, 0.0, 1.0), fire * 0.8);
}
