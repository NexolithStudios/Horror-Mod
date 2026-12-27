const float PI = 3.14159265;

// pow() must never get anything below 0. Some graphics cards paint that black, and then the black spreads
vec3 lin(vec3 c) { return pow(max(vec3(0.0), c), vec3(2.2)); }
vec3 enc(vec3 c) { return pow(max(vec3(0.0), c), vec3(1.0 / 2.2)); }
float square(float x) { return x * x; }

// How much of a mirror water is. The flatter you look at it, the more
float mirrors(float straight) { return 0.02 + 0.98 * pow(clamp(1.0 - straight, 0.0, 1.0), 5.0); }

// A fine even grain that hides steps
float ign(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }

float hash1(vec3 p) {
  p = fract(p * 0.1031);
  p += dot(p, p.zyx + 31.32);
  return fract((p.x + p.y) * p.z);
}

vec3 hash3(vec3 p) {
  p = fract(p * vec3(0.1031, 0.1030, 0.0973));
  p += dot(p, p.yxz + 33.33);
  return fract((p.xxy + p.yxx) * p.zyx);
}

// One texture read gives a whole 3D cell: green is this slice, red the next one.
// It repeats every 256, and only small numbers are exact enough
float noise3(sampler2D tex, vec3 x) {
  vec3 i = floor(x), f = fract(x);
  f = f * f * (3.0 - 2.0 * f);
  vec2 uv = mod(i.xy + vec2(37.0, 239.0) * i.z, 256.0) + f.xy;
  vec2 gr = textureLod(tex, (uv + 0.5) / 256.0, 0.0).yx;
  return mix(gr.x, gr.y, f.z);
}

// How steep the noise is there. In between two dots a graphics card only knows 256 steps, and in a
// mirror you'd see every one of them, so this mixes the dots itself
vec2 steep3(sampler2D tex, vec3 x) {
  vec3 i = floor(x), f = fract(x), s = f * f * (3.0 - 2.0 * f);
  ivec2 at = ivec2(mod(i.xy + vec2(37.0, 239.0) * i.z, 256.0));
  vec2 a = texelFetch(tex, at, 0).yx, b = texelFetch(tex, (at + ivec2(1, 0)) & 255, 0).yx;
  vec2 c = texelFetch(tex, (at + ivec2(0, 1)) & 255, 0).yx, d = texelFetch(tex, (at + ivec2(1, 1)) & 255, 0).yx;
  vec4 h = mix(vec4(a.x, b.x, c.x, d.x), vec4(a.y, b.y, c.y, d.y), s.z);
  return 6.0 * f.xy * (1.0 - f.xy) * vec2(mix(h.y - h.x, h.w - h.z, s.y), mix(h.z - h.x, h.w - h.y, s.x));
}

float fbm3(sampler2D tex, vec3 p, int n) {
  float sum = 0.0, amp = 0.5, all = 0.0;
  for (int i = 0; i < n; i++) {
    sum += amp * noise3(tex, p);
    all += amp;
    p = p * 2.03 + vec3(1.7, 9.2, 4.1);
    amp *= 0.5;
  }
  return sum / all;
}

// How much light carries on in its old direction after hitting dust
float hg(float c, float g) {
  float k = 1.0 + g * g - 2.0 * g * c;
  return (1.0 - g * g) / (4.0 * PI * k * sqrt(k));
}

vec3 rayOf(mat4 inv, vec2 uv) {
  vec4 p = inv * vec4(uv * 2.0 - 1.0, 1.0, 1.0);
  return normalize(p.xyz / p.w);
}
