#version 150

uniform sampler2D SceneSampler;
uniform sampler2D GlowSampler;
uniform float Grain;
uniform float Strength;
// The game fills these in by itself
uniform vec2 ScreenSize;
uniform float GameTime;

in vec2 texCoord;
out vec4 fragColor;

float speck(vec2 p) {
  return fract(sin(dot(floor(p), vec2(12.9898, 78.233)) + GameTime * 44400.0) * 43758.5453);
}

void main() {
  // The lens splits colors a little near the corners
  vec2 off = texCoord - 0.5;
  vec2 split = off * dot(off, off) * 0.012;
  vec3 before = texture(SceneSampler, texCoord).rgb;
  vec3 c = before;
  c.r = texture(SceneSampler, texCoord + split).r;
  c.b = texture(SceneSampler, texCoord - split).b;

  c += texture(GlowSampler, texCoord).rgb * 0.75;
  c = 1.0 - exp(-c * 1.25);
  c = mix(c, c * c * (3.0 - 2.0 * c), 0.35);
  c *= 1.0 - smoothstep(0.35, 0.95, length(off * vec2(1.05, 1.15))) * 0.75;
  vec2 pixel = texCoord * ScreenSize;
  float grain = speck(pixel) * 0.65 + speck(pixel * 0.5) * 0.35 - 0.5;
  c += grain * Grain * 0.055 * (1.0 - c * 0.6);
  fragColor = vec4(mix(before, c, Strength), 1.0);
}
