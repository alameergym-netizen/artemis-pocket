#version 450
// The three decoded planes (R8 or R16 UNORM) to RGB: the matrix and range of the stream.
layout(set = 0, binding = 0) uniform sampler2D Y;
layout(set = 0, binding = 1) uniform sampler2D Cb;
layout(set = 0, binding = 2) uniform sampler2D Cr;

layout(push_constant) uniform Push
{
    // rgb = M * (y, cb, cr), after the range expansion below
    vec4 col0;
    vec4 col1;
    vec4 col2;
    // x: luma offset, y: luma scale, z: chroma scale, w: chroma midpoint
    vec4 range;
} push;

layout(location = 0) in vec2 vUV;
layout(location = 0) out vec4 FragColor;

void main()
{
    float y = textureLod(Y, vUV, 0.0).x;
    float cb = textureLod(Cb, vUV, 0.0).x - push.range.w;
    float cr = textureLod(Cr, vUV, 0.0).x - push.range.w;
    y = clamp((y - push.range.x) * push.range.y, 0.0, 1.0);
    cb = clamp(cb * push.range.z, -0.5, 0.5);
    cr = clamp(cr * push.range.z, -0.5, 0.5);
    mat3 m = mat3(push.col0.xyz, push.col1.xyz, push.col2.xyz);
    FragColor = vec4(clamp(m * vec3(y, cb, cr), 0.0, 1.0), 1.0);
}
