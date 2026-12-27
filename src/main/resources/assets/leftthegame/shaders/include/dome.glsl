uniform sampler2D OldSampler;
uniform sampler2D NewSampler;
uniform vec3 CloudCam;
uniform vec3 OldShift;
uniform vec3 NewShift;
uniform float Base;
uniform float Thick;
uniform float Age;
uniform vec3 Flash;
uniform vec3 Light;
uniform vec3 LightColor;
uniform float Dust;

const float EARTH = 14000.0;

// Looks up a dome from where you stand now, not from where you stood when it got painted
vec4 dome(sampler2D tex, vec3 dir, vec3 shift) {
  float r = EARTH + CloudCam.y, mid = EARTH + Base + 0.35 * Thick, b = r * dir.y;
  float away = -b + sqrt(max(b * b - (r - mid) * (r + mid), 0.0));
  vec3 p = dir * away + shift;
  return texture(tex, toDome(normalize(vec3(p.x, max(p.y, 0.0), p.z))));
}

vec4 clouds(vec3 dir) {
  return mix(dome(OldSampler, dir, OldShift), dome(NewSampler, dir, NewShift), Age);
}

// The sun and the moon are so bright that they still show through thin clouds
float peeks(float through) {
  return pow(through, 0.45) * smoothstep(0.0, 0.15, through);
}

// Dust in front of the clouds lights up around the sun and the moon, most of all low down
vec3 dusty(vec3 dir) {
  float c = dot(dir, Light), up = max(dir.y, 0.0) * 3.0 + 1e-3;
  float deep = Dust * 140.0 * mix(1.0, 0.3, smoothstep(0.0, 0.28, dir.y)) * (1.0 - exp(-up)) / up;
  return LightColor * (hg(c, 0.78) + 0.5 * hg(c, 0.2)) * (1.0 - exp(-deep)) * 0.7;
}

// Lightning in and behind the clouds, too far away to hear. A clear sky lets even more of it through
vec3 flash(vec3 dir, float through) {
  if (Flash.z <= 0.0) return vec3(0.0);
  float aside = atan(dot(dir.xz, vec2(-Flash.y, Flash.x)), dot(dir.xz, Flash.xy));
  vec2 off = vec2(aside / 0.5, (dir.y - 0.06) / 0.24);
  return vec3(0.62, 0.74, 1.0) * Flash.z * exp(-dot(off, off)) * (0.95 + 0.7 * pow(through, 0.35));
}
