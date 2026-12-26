#version 150
#moj_import <leftthegame:common.glsl>

uniform sampler2D SceneSampler;
uniform sampler2D GlowSampler;
uniform sampler2D DepthSampler;
uniform vec3 Shadows;
uniform vec3 Lights;
uniform vec3 HandLight;
uniform float Exposure;
uniform float Color;
uniform float Full;
uniform float Bloom;
uniform float Grain;
uniform float Clock;

in vec2 texCoord;
out vec4 fragColor;

// Squeezes light of any strength into what a screen can show, the way film does
vec3 film(vec3 x) {
  return clamp(x * (2.51 * x + 0.03) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
  // The lens splits colors a little near the corners
  vec2 off = texCoord - 0.5, split = off * dot(off, off) * 0.0035;
  vec3 c = texture(SceneSampler, texCoord).rgb;
  c.r = texture(SceneSampler, texCoord + split).r;
  c.b = texture(SceneSampler, texCoord - split).b;
  c = lin(c);
  // The game wipes how far away everything is before it draws your hand, so that's all that's left
  if (texelFetch(DepthSampler, ivec2(gl_FragCoord.xy), 0).r < 1.0) c *= HandLight;
  c = mix(c, texture(GlowSampler, texCoord).rgb, Bloom);
  c *= Exposure * mix(1.0, 0.5, smoothstep(0.35, 0.95, length(off * vec2(1.05, 1.0))));
  float grey = dot(c, vec3(0.2126, 0.7152, 0.0722));
  // In the dark eyes lose color, but a flame or a red eye keeps all of it
  float awake = smoothstep(0.05, 0.6, max(c.r, max(c.g, c.b)));
  c = mix(vec3(grey), c, mix(Color, Full, awake));
  c *= mix(Shadows, Lights, smoothstep(0.0, 0.25, grey));
  c = enc(film(c));
  // A bit of grain stays even at 0 percent, or dark skies would show steps
  float seed = fract(Clock * 7.13) * 61.0;
  float grain = hash1(vec3(gl_FragCoord.xy, seed)) + hash1(vec3(gl_FragCoord.xy, seed + 7.0)) - 1.0;
  c += grain * (Grain * 0.022 * (1.0 - 0.5 * min(grey, 1.0)) + 1.0 / 255.0);
  fragColor = vec4(c, 1.0);
}
