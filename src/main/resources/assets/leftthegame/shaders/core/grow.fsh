#version 150

uniform sampler2D SmallSampler;
uniform sampler2D SameSampler;

in vec2 texCoord;
out vec4 fragColor;

// Twice the size again, softly, mixed with the picture that had this size on the way down
void main() {
  vec2 t = 1.0 / vec2(textureSize(SmallSampler, 0));
  vec3 sum = vec3(0.0);
  for (int y = -1; y <= 1; y++)
    for (int x = -1; x <= 1; x++) {
      float w = float((2 - abs(x)) * (2 - abs(y)));
      sum += texture(SmallSampler, texCoord + t * vec2(x, y)).rgb * w;
    }
  fragColor = vec4(mix(texture(SameSampler, texCoord).rgb, sum / 16.0, 0.62), 1.0);
}
