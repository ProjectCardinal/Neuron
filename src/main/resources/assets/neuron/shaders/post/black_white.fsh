#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D SceneSampler;
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec4 scene = texture(SceneSampler, texCoord);
    float luma = dot(scene.rgb, vec3(0.2126, 0.7152, 0.0722));
    // Screen-anchored ink dots keep midtone paths legible without adding grey or temporal noise.
    const int bayer[16] = int[16](0,8,2,10, 12,4,14,6, 3,11,1,9, 15,7,13,5);
    ivec2 p = ivec2(gl_FragCoord.xy) & 3;
    float cutoff = 0.24 + 0.016 * float(bayer[p.y*4+p.x]);
    fragColor = vec4(vec3(step(cutoff, luma)), scene.a);
}
