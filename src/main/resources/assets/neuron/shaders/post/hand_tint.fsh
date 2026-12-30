#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D SceneSampler;
uniform sampler2D BaseSampler;
uniform sampler2D BeforeSampler;
uniform sampler2D AfterSampler;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 scene = texture(SceneSampler, texCoord);
    // Vanilla clears its dedicated hand depth to zero. Iris starts with world depth.
    float beforeDepth = texture(BeforeSampler, texCoord).r;
    float afterDepth = texture(AfterSampler, texCoord).r;
    vec3 base = texture(BaseSampler, texCoord).rgb;
    if (afterDepth != beforeDepth) scene.rgb = mix(base, scene.rgb, 0.35);
    fragColor = scene;
}
