#version 150
#moj_import <leftthegame:common.glsl>
#moj_import <leftthegame:air.glsl>

uniform sampler2D NoiseSampler;
uniform sampler2D BeforeSampler;
uniform vec3 CloudDir;
uniform vec3 CloudLight;
uniform vec3 CloudTop;
uniform vec3 CloudLow;
uniform vec3 CloudCam;
uniform vec3 Shift;
uniform vec3 Hand;
uniform vec3 Wind;
uniform float Keep;
uniform float Seed;
uniform float Steps;
uniform float Cover;
uniform float Closed;
uniform float Base;
uniform float Thick;
uniform float Murk;
uniform float Billow;
uniform float Five;

in vec2 texCoord;
out vec4 fragColor;

const float EARTH = 14000.0;

float density(vec3 p, float h, float cover, int octaves) {
  if (h <= 0.0 || h >= 1.0) return 0.0;
  vec3 q = p / 173.0 + vec3(Wind.x, 0.0, Wind.y);
  float big = noise3(NoiseSampler, q * vec3(0.31, 0.05, 0.31) + 7.0);
  float n = fbm3(NoiseSampler, q * vec3(1.0, 1.3, 1.0), 4);
  float profile = smoothstep(0.0, 0.1, h) * (1.0 - smoothstep(0.25, 1.0, h) * 0.8);
  float d = (n - 1.0 + (cover + (big - 0.5) * 0.9) * profile) * 5.0;
  if (d <= 0.0) return 0.0;
  if (octaves > 4) {
    // Fine noise eats into the thin parts. Upside down near the bottom, so wisps hang there
    float fine = 0.0, amp = 0.55;
    vec3 r = q * 5.7 + vec3(0.0, Wind.z, 0.0);
    for (int i = 0; i < octaves - 3; i++) {
      float lump = 1.0 - abs(noise3(NoiseSampler, r) * 2.0 - 1.0);
      fine += lump * amp;
      r = r * 2.17 + vec3(3.1, 1.7, 5.3);
      amp *= 0.5;
    }
    fine = mix(1.0 - fine, fine, smoothstep(0.1, 0.35, h));
    d -= fine * Billow * (1.0 - smoothstep(0.0, 1.7, d) * 0.8);
  }
  return clamp(d, 0.0, 1.0);
}

// Walks through the clouds in one direction. What's left is how much sky shows through
void main() {
  vec3 dir = fromDome(texCoord);
  if (Cover <= 0.0) { fragColor = vec4(0.0, 0.0, 0.0, 1.0); return; }
  float r = EARTH + CloudCam.y, lo = EARTH + Base, hi = lo + Thick;
  float b = r * dir.y;
  float t0 = -b + sqrt(max(b * b - (r - lo) * (r + lo), 0.0));
  float t1 = -b + sqrt(max(b * b - (r - hi) * (r + hi), 0.0));
  float len = min(t1 - t0, 1100.0) / Steps;
  float t = t0 + len * fract(ign(gl_FragCoord.xy) + Seed);
  // They thin out around the five stars and the moon, with torn edges so nobody sees a hole
  float torn = noise3(NoiseSampler, dir * 5.0 + 4.0) + 0.5 * noise3(NoiseSampler, dir * 13.0) - 0.75;
  float hand = min(Five, 1.0) * smoothstep(0.72, 0.98, dot(dir, Hand) + torn * 0.22);
  float moon = Night * smoothstep(0.84, 1.0, dot(dir, Moon) + torn * 0.12);
  float cover = Cover + Closed * (1.0 - hand) * (1.0 - moon) - 0.42 * hand - 0.34 * moon;

  float c = dot(dir, CloudDir);
  vec3 phase = vec3(
    mix(hg(c, 0.62), hg(c, -0.2), 0.5),
    mix(hg(c, 0.5), hg(c, -0.15), 0.35),
    mix(hg(c, 0.25), hg(c, -0.1), 0.35)
  );
  vec3 sum = vec3(0.0);
  float through = 1.0, depth = 0.0, weight = 0.0;
  for (int i = 0; i < int(Steps); i++) {
    vec3 p = dir * t;
    float h = (length(vec3(p.x, p.y + r, p.z)) - lo) / Thick;
    vec3 at = vec3(p.x + CloudCam.x, h * Thick, p.z + CloudCam.z);
    float d = density(at, h, cover, 7);
    if (d > 0.002) {
      float tau = 0.0, hop = 9.0, far = 5.0;
      for (int j = 0; j < 6; j++) {
        float up = h + CloudDir.y * far / Thick;
        if (up > 1.0 || up < 0.0) break;
        tau += density(at + CloudDir * far, up, cover, j < 2 ? 5 : 4) * hop;
        far += hop;
        hop *= 1.75;
      }
      tau *= Murk;
      // Light bounces around inside, so thick clouds are dim but not black
      float lit = phase.x * exp(-tau) + phase.y * 0.5 * exp(-tau * 0.4) + phase.z * 0.25 * exp(-tau * 0.12);
      lit *= mix(1.0, 1.0 - exp(-d * 5.0), 0.6);
      vec3 glow = CloudLight * lit * 4.0 * PI + mix(CloudLow, CloudTop, clamp(h, 0.0, 1.0));
      float left = exp(-d * Murk * len);
      sum += through * glow * (1.0 - left);
      depth += t * through * (1.0 - left);
      weight += through * (1.0 - left);
      through *= left;
      if (through < 0.01) break;
    }
    t += len;
  }
  // Reaches zero without a jump, or the moon behind it gets a hard edge
  through = max(through - 0.01, 0.0) / 0.99;
  // Far clouds melt into the sky behind them
  float gone = weight > 0.0 ? depth / weight : t0 + 0.4 * (t1 - t0);
  if (weight > 0.0) {
    float haze = exp(-pow(gone / 2900.0, 1.5));
    sum = mix(backdrop(dir) * (1.0 - through), sum, haze);
  }
  // Averaging with the last dome smooths out the grain. A broken number would stay in there forever,
  // and max() throws those out
  vec3 was = dir * gone + Shift;
  vec4 before = texture(BeforeSampler, toDome(normalize(vec3(was.x, max(was.y, 0.0), was.z))));
  fragColor = mix(max(vec4(0.0), vec4(sum, through)), max(vec4(0.0), before), Keep);
}
