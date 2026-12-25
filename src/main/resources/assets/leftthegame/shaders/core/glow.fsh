#version 150

uniform sampler2D SceneSampler;
uniform vec2 Step;

in vec2 texCoord;
out vec4 fragColor;

// Blurs whatever glows, one direction at a time
void main() {
  vec4 sum = vec4(0.0);
  for (int i = -8; i <= 8; i++) {
    vec4 c = texture(SceneSampler, texCoord + Step * float(i));
    sum += vec4(c.rgb * c.a, 1.0) * exp(-float(i * i) / 26.0);
  }
  fragColor = vec4(sum.rgb / sum.a, 1.0);
}
