#version 150

uniform sampler2D Sampler0;

in vec2 texCoord;
out vec4 fragColor;

void main() {
  if (texCoord.x >= 0.0 && texture(Sampler0, texCoord).a < 0.3) discard;
  fragColor = vec4(1.0);
}
