#version 150
#moj_import <leftthegame:common.glsl>

uniform sampler2D SceneSampler;
uniform float First;

in vec2 texCoord;
out vec4 fragColor;

vec3 pick(float x, float y) {
  vec3 c = texture(SceneSampler, texCoord + vec2(x, y) / vec2(textureSize(SceneSampler, 0))).rgb;
  return First > 0.5 ? min(lin(c), vec3(24.0)) : c;
}

vec4 box(vec3 a, vec3 b, vec3 c, vec3 d) {
  vec3 s = (a + b + c + d) * 0.25;
  // Keeps single hot pixels from sparkling
  float w = First > 0.5 ? 1.0 / (1.0 + max(s.r, max(s.g, s.b))) : 1.0;
  return vec4(s * w, w);
}

// Half the size without flicker: five boxes on top of each other, the middle one counts most
void main() {
  vec3 a = pick(-2.0, -2.0), b = pick(0.0, -2.0), c = pick(2.0, -2.0);
  vec3 d = pick(-2.0, 0.0), e = pick(0.0, 0.0), f = pick(2.0, 0.0);
  vec3 g = pick(-2.0, 2.0), h = pick(0.0, 2.0), i = pick(2.0, 2.0);
  vec4 sum = box(pick(-1.0, -1.0), pick(1.0, -1.0), pick(-1.0, 1.0), pick(1.0, 1.0)) * 0.5;
  sum += (box(a, b, d, e) + box(b, c, e, f) + box(d, e, g, h) + box(e, f, h, i)) * 0.125;
  fragColor = vec4(sum.rgb / sum.a, 1.0);
}
