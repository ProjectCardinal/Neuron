#version 330
#extension GL_ARB_separate_shader_objects : require
uniform sampler2D SceneSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform Finish { float Strength; };
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Pack authors mark polished facets with a flat mint in the unlit display texture.
// This is a screen-space approximation. Fall back to the baked highlight off screen.
void main() {
    vec4 c = texture(SceneSampler, texCoord);
    fragColor = c;
    float mask = 1.0 - smoothstep(0.015, 0.043, distance(c.rgb, vec3(0.26,0.97,0.80)));
    if (mask <= 0.0) return;
    float z = texture(DepthSampler, texCoord).r;
    vec2 ray = vec2((0.5-texCoord.x)*0.008,0.014);
    for (int i=1; i<=14; ++i) {
        vec2 uv = texCoord + ray * float(i);
        if (uv.y >= 1.0) break;
        if (texture(DepthSampler,uv).r < z*0.96) {
            fragColor.rgb = mix(c.rgb, texture(SceneSampler,uv).rgb, Strength*mask*0.36*(1.0-uv.y*uv.y));
            break;
        }
    }
}
