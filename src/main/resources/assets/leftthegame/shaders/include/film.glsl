uniform vec3 Shadows;
uniform vec3 Lights;
uniform float Exposure;
uniform float Color;
uniform float Full;

const vec3 GREY = vec3(0.2126, 0.7152, 0.0722);

// In the dark eyes lose color, but a flame or a red eye keeps all of it. Whatever is `ready` stays as it is
float colorful(vec3 c, float ready) {
  return mix(mix(Color, Full, smoothstep(0.05, 0.6, max(c.r, max(c.g, c.b)))), 1.0, ready);
}

vec3 toned(float grey) { return mix(Shadows, Lights, smoothstep(0.0, 0.25, grey)); }

// Squeezes light of any strength into what a screen can show, the way film does
vec3 develop(vec3 c, float ready) {
  float grey = dot(c, GREY);
  c = mix(vec3(grey), c, colorful(c, ready)) * toned(grey);
  return enc(clamp(c * (2.51 * c + 0.03) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0));
}

// All of that backwards: the light that ends up as this color
vec3 undevelop(vec3 c, float ready) {
  c = lin(c);
  vec3 a = 0.59 * c - 0.03, b = 2.51 - 2.43 * c;
  c = (a + sqrt(a * a + 0.56 * b * c)) / (2.0 * b);
  c /= toned(dot(c, GREY));
  float grey = dot(c, GREY);
  return grey + (c - grey) / colorful(c, ready);
}
