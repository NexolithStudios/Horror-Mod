#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:film.glsl>

uniform sampler2D SceneSampler;
uniform sampler2D GlowSampler;
uniform sampler2D DepthSampler;
uniform sampler2D MistSampler;
uniform vec3 HandLight;
uniform float Bloom;
uniform float Fog;
uniform float Strength;
uniform float Grain;
uniform float Clock;

in vec2 texCoord;
out vec4 fragColor;

void main() {
  // The lens splits colors a little near the corners
  vec2 off = texCoord - 0.5, split = off * dot(off, off) * 0.0035;
  vec3 c = texture(SceneSampler, texCoord).rgb;
  c.r = texture(SceneSampler, texCoord + split).r;
  c.b = texture(SceneSampler, texCoord - split).b;
  c = lin(c);
  // The colors of the old fog are already the way they should be. Its last number says where it is
  float ready = Strength > 0.0 ? 1.0 - texelFetch(MistSampler, ivec2(gl_FragCoord.xy), 0).a : 0.0;
  // The game wipes how far away everything is before it draws your hand, so that's all that's left
  if (texelFetch(DepthSampler, ivec2(gl_FragCoord.xy), 0).r < 1.0) {
    c *= HandLight;
    ready = 0.0;
  }
  c = mix(c, texture(GlowSampler, texCoord).rgb, Bloom * (1.0 - ready));
  c *= Exposure * mix(1.0, 0.5, smoothstep(0.35, 0.95, length(off * vec2(1.05, 1.0))) * (1.0 - Fog));
  float grey = dot(c, GREY);
  c = develop(c, ready);
  // Thick fog closes in from all corners
  c *= 1.0 - smoothstep(0.35, 0.95, length(off * vec2(1.05, 1.15))) * 0.75 * Fog;
  // A bit of grain stays even at 0 percent, or dark skies would show steps
  float seed = fract(Clock * 7.13) * 61.0;
  float grain = hash1(vec3(gl_FragCoord.xy, seed)) + hash1(vec3(gl_FragCoord.xy, seed + 7.0)) - 1.0;
  c += grain * (Grain * 0.022 * (1.0 - 0.5 * min(grey, 1.0)) + 1.0 / 255.0);
  fragColor = vec4(c, 1.0);
}
