#version 330
#extension GL_ARB_separate_shader_objects : require

layout(std140) uniform DynamicTransforms {
    mat4 ModelViewMat;
    mat4 TextureMat;
    vec4 ColorModulator;
    vec3 ModelOffset;
};
layout(std140) uniform Projection {
    mat4 ProjMat;
};

// Attribute order follows ParallaxPipelines.VERTEX_FORMAT
layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec2 UV3;

layout(location = 0) out vec2 texCoord0;
// x = relief shading strength
layout(location = 1) flat out float reliefShading;
// x = lowest known surface Y, y = highest known surface Y, z = anchor Y (all in blocks)
layout(location = 2) flat out vec3 heightRange;
// Texture-space shift per block of height above the anchor
layout(location = 3) flat out vec2 shiftPerBlock;
// x = contour interval in blocks (0 = off), y = contour strength (0..1)
layout(location = 4) flat out vec2 contourParams;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord0 = UV0;
    reliefShading = Color.r;
    heightRange = vec3(float(UV1.x), float(UV1.y), float(UV2.x));
    shiftPerBlock = UV3;
    contourParams = vec2(floor(Color.g * 255.0 + 0.5), Color.b);
}
