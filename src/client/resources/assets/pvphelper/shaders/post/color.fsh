#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

layout(std140) uniform ColorConfig {
    float Saturation;
    float Contrast;
    float Brightness;
    float Hue;
};

void main() {
    vec4 pixel = texture(InSampler, texCoord);
    vec3 color = (pixel.rgb * Brightness - 0.5) * Contrast + 0.5;
    color = mix(vec3(dot(color, vec3(0.2126, 0.7152, 0.0722))), color, Saturation);
    vec3 axis = vec3(0.57735);
    float c = cos(Hue), s = sin(Hue);
    color = color * c + cross(axis, color) * s + axis * dot(axis, color) * (1.0 - c);
    fragColor = vec4(clamp(color, 0.0, 1.0), pixel.a);
}
