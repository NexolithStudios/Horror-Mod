#version 150

uniform sampler2D KeptSampler;

out vec4 fragColor;

// Puts the last number back that Distant Horizons wrote over
void main() { fragColor = texelFetch(KeptSampler, ivec2(gl_FragCoord.xy), 0); }
