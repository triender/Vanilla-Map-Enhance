#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

layout(location = 0) in vec2 texCoord0;
layout(location = 1) flat in float reliefShading;
layout(location = 2) flat in vec3 heightRange;
layout(location = 3) flat in vec2 shiftPerBlock;
layout(location = 4) flat in vec2 contourParams;

layout(location = 0) out vec4 fragColor;

#ifndef POM_STEPS
#define POM_STEPS 24
#endif

// Must match ParallaxMosaicRenderer.MIN_Y / HEIGHT_SPAN
const float MIN_Y = -64.0;
const float HEIGHT_SPAN = 384.0;
const int REFINE_STEPS = 5;
// Cells the blocky ray may cross before giving up; a typical ray needs far fewer
const int DDA_MAX_STEPS = POM_STEPS * 8;

float anchorY;

// Surface Y in blocks. Sampler0 and Sampler1 are 1:1 aligned across the entire viewport mosaic.
// R holds the height (unknown texels already filled with the nearest known height), G the
// confidence: unknown terrain eases toward the anchor plane instead of forming walls.
float terrainY(vec2 uv, vec2 texSize) {
    vec2 clamped = clamp(uv, vec2(0.5) / texSize, vec2(1.0) - vec2(0.5) / texSize);
    vec2 s = texture(Sampler1, clamped).rg;
    return mix(anchorY, MIN_Y + s.r * HEIGHT_SPAN, s.g);
}

// Darkens pixels lower than their 4 neighbors (pits, riverbeds, the foot of cliffs)
float cavityShade(vec2 uv, float centerY, float relief, vec2 texSize) {
    if (relief <= 0.001) {
        return 1.0;
    }
    vec2 e = vec2(1.0) / texSize;
    float avg = 0.25 * (
            terrainY(uv + vec2(0.0, -e.y), texSize)
            + terrainY(uv + vec2(0.0, e.y), texSize)
            + terrainY(uv + vec2(-e.x, 0.0), texSize)
            + terrainY(uv + vec2(e.x, 0.0), texSize)
    );
    float cavity = max(0.0, avg - centerY);
    return 1.0 - clamp(cavity * 0.11, 0.0, 0.30) * relief;
}

float contourBandAt(ivec2 cell, ivec2 texSizeI, float stepBlocks, out float confidence) {
    vec2 s = texelFetch(Sampler1, clamp(cell, ivec2(0), texSizeI - 1), 0).rg;
    confidence = s.g;
    float y = floor(MIN_Y + s.r * HEIGHT_SPAN + 0.5);
    return floor(y / stepBlocks);
}

// Draws crisp 1-texel topographic contour lines on the higher side of each elevation band step
vec3 applyContour(vec3 rgb, vec2 uv, vec2 texSize, float zoomFade) {
    float stepBlocks = contourParams.x;
    float strength = contourParams.y;
    if (stepBlocks < 0.5 || strength <= 0.001 || zoomFade <= 0.001) {
        return rgb;
    }
    ivec2 texSizeI = ivec2(texSize);
    ivec2 cell = ivec2(floor(uv * texSize));
    float cConf;
    float cBand = contourBandAt(cell, texSizeI, stepBlocks, cConf);
    if (cConf < 0.99) {
        return rgb;
    }

    float nConf;
    float bN = contourBandAt(cell + ivec2(0, -1), texSizeI, stepBlocks, nConf);
    float minConf = nConf;
    float minBand = bN;

    float bS = contourBandAt(cell + ivec2(0, 1), texSizeI, stepBlocks, nConf);
    minConf = min(minConf, nConf);
    minBand = min(minBand, bS);

    float bW = contourBandAt(cell + ivec2(-1, 0), texSizeI, stepBlocks, nConf);
    minConf = min(minConf, nConf);
    minBand = min(minBand, bW);

    float bE = contourBandAt(cell + ivec2(1, 0), texSizeI, stepBlocks, nConf);
    minConf = min(minConf, nConf);
    minBand = min(minBand, bE);

    if (minConf < 0.99 || minBand >= cBand) {
        return rgb;
    }
    bool major = floor(cBand / 4.0) > floor(minBand / 4.0);
    float alpha = (major ? 0.72 : 0.42) * strength * zoomFade;
    return mix(rgb, rgb * vec3(0.24, 0.21, 0.19), alpha);
}

#ifdef BLOCKY
// Whole-block surface Y of one map pixel column, read without filtering
float columnY(ivec2 cell, ivec2 texSizeI) {
    vec2 s = texelFetch(Sampler1, clamp(cell, ivec2(0), texSizeI - 1), 0).rg;
    return floor(mix(anchorY, MIN_Y + s.r * HEIGHT_SPAN, s.g) + 0.5);
}
#endif

void main() {
    anchorY = heightRange.z;
    float relief = reliefShading;
    vec2 shift = shiftPerBlock;
    vec2 texSize = vec2(textureSize(Sampler0, 0));

    // The visible surface lies between the lowest and highest terrain (or the anchor for unknown
    // texels), so the ray only needs to march through that band
    float topY = max(heightRange.y, anchorY) + 0.5;
    float bottomY = min(heightRange.x, anchorY) - 0.5;

#ifdef BLOCKY
    // Every map pixel is a column of whole blocks. Walk the ray cell by cell (DDA) in texel space:
    // descending one block moves the sampled point by `dir` texels, so the ray enters each column
    // at some Y and leaves it lower. It hits the column's top if the top lies in that range, or the
    // wall it just crossed if the column already rises above the entry height.
    ivec2 texSizeI = ivec2(texSize);
    float span = topY - bottomY;
    vec2 dir = shift * texSize;
    vec2 start = texCoord0 * texSize - dir * (topY - anchorY);
    ivec2 cell = ivec2(floor(start));
    const float DIR_EPS = 1.0e-6;
    ivec2 stepDir = ivec2(
            dir.x > DIR_EPS ? 1 : (dir.x < -DIR_EPS ? -1 : 0),
            dir.y > DIR_EPS ? 1 : (dir.y < -DIR_EPS ? -1 : 0)
    );
    vec2 tDelta = vec2(
            stepDir.x != 0 ? 1.0 / abs(dir.x) : 1.0e30,
            stepDir.y != 0 ? 1.0 / abs(dir.y) : 1.0e30
    );
    vec2 tMax = vec2(
            stepDir.x > 0 ? (float(cell.x) + 1.0 - start.x) * tDelta.x : (stepDir.x < 0 ? (start.x - float(cell.x)) * tDelta.x : 1.0e30),
            stepDir.y > 0 ? (float(cell.y) + 1.0 - start.y) * tDelta.y : (stepDir.y < 0 ? (start.y - float(cell.y)) * tDelta.y : 1.0e30)
    );

    float tEnter = 0.0;
    // 0: the ray last crossed an x boundary (east/west wall), 1: a z boundary (north/south wall)
    int face = 0;
    bool found = false;
    bool wall = false;
    float hitY = bottomY;
    float columnTop = bottomY;
    for (int i = 0; i < DDA_MAX_STEPS; i++) {
        float h = columnY(cell, texSizeI);
        float yEnter = topY - tEnter;
        float yExit = topY - min(min(tMax.x, tMax.y), span);
        if (h >= yEnter) {
            wall = true;
            hitY = yEnter;
        } else if (h >= yExit) {
            hitY = h;
        }
        if (h >= yExit) {
            columnTop = h;
            found = true;
            break;
        }
        if (tMax.x < tMax.y) {
            cell.x += stepDir.x;
            tEnter = tMax.x;
            tMax.x += tDelta.x;
            face = 0;
        } else {
            cell.y += stepDir.y;
            tEnter = tMax.y;
            tMax.y += tDelta.y;
            face = 1;
        }
    }
    if (!found) {
        // Out of steps: show the top of the column the ray reached
        hitY = columnY(cell, texSizeI);
        columnTop = hitY;
    }

    // Height of one block layer on screen and texel density; computed before discard so derivatives stay defined
    float layerPixels = fwidth(hitY);
    float texelSpan = length(fwidth(texCoord0 * texSize));
    float contourFade = smoothstep(1.8, 0.75, texelSpan);

    if (cell.x < 0 || cell.y < 0 || cell.x >= texSizeI.x || cell.y >= texSizeI.y) {
        discard;
    }
    // Kept inside the hit cell: on a cell border, rounding must not pick the neighbor's color
    vec2 cellOrigin = vec2(cell);
    vec2 hitUV = clamp(start + dir * (topY - hitY), cellOrigin + 0.001, cellOrigin + 0.999) / texSize;
    vec4 color = wall ? texelFetch(Sampler0, cell, 0) : texture(Sampler0, hitUV);
    if (color.a == 0.0) {
        discard;
    }
    float shade;
    if (wall) {
        // Side light like block faces in the world: east/west walls darker than north/south ones
        float faceLight = face == 0 ? 0.64 : 0.80;
        // Alternate the shade of every other block layer, faded out once layers get thinner than
        // about two screen pixels so they do not shimmer
        float layerFade = 1.0 - smoothstep(0.3, 0.6, layerPixels);
        float band = 1.0 - 0.08 * mod(floor(hitY), 2.0) * layerFade;
        // Deeper parts of a wall sit in the shadow of the column above
        float foot = 1.0 - clamp((columnTop - hitY) * 0.04, 0.0, 0.30) * relief;
        shade = faceLight * band * foot;
    } else {
        shade = cavityShade(hitUV, hitY, relief, texSize);
    }
    color.rgb *= shade;
    if (!wall) {
        color.rgb = applyContour(color.rgb, hitUV, texSize, contourFade);
    }
    fragColor = color;
#else
    vec2 hitUV = texCoord0;
    float hitY;
    float wallShade = 0.0;

    if (dot(shift, shift) < 1.0e-14) {
        hitY = terrainY(texCoord0, texSize);
    } else {
        float stepY = (topY - bottomY) / float(POM_STEPS);
        float rayY = topY;
        float prevRayY = topY;
        hitUV = texCoord0 - shift * (bottomY - anchorY);
        hitY = bottomY;

        for (int i = 0; i <= POM_STEPS; i++) {
            vec2 uv = texCoord0 - shift * (rayY - anchorY);
            float t = terrainY(uv, texSize);
            if (t >= rayY) {
                if (i == 0) {
                    hitUV = uv;
                    hitY = t;
                } else {
                    // Binary search between prevRayY (above the surface) and rayY (below it)
                    float hiY = prevRayY;
                    float loY = rayY;
                    vec2 bestUV = uv;
                    float bestY = t;
                    for (int b = 0; b < REFINE_STEPS; b++) {
                        float midY = 0.5 * (hiY + loY);
                        vec2 midUV = texCoord0 - shift * (midY - anchorY);
                        float midT = terrainY(midUV, texSize);
                        if (midT >= midY) {
                            loY = midY;
                            bestUV = midUV;
                            bestY = midT;
                        } else {
                            hiY = midY;
                        }
                    }
                    hitUV = bestUV;
                    hitY = bestY;
                    // Step-independent viewer-facing cliff shading
                    vec2 viewStep = normalize(shift) / texSize;
                    float frontY = terrainY(hitUV + viewStep, texSize);
                    float stepRise = max(0.0, hitY - frontY);
                    wallShade = clamp(stepRise * 0.06, 0.0, 0.22) * relief;
                }
                break;
            }
            prevRayY = rayY;
            rayY -= stepY;
        }
    }

    float texelSpan = length(fwidth(texCoord0 * texSize));
    float contourFade = smoothstep(1.8, 0.75, texelSpan);

    if (hitUV.x < 0.0 || hitUV.x > 1.0 || hitUV.y < 0.0 || hitUV.y > 1.0) {
        discard;
    }
    vec4 color = texture(Sampler0, hitUV);
    if (color.a == 0.0) {
        discard;
    }
    color.rgb *= cavityShade(hitUV, hitY, relief, texSize) * (1.0 - wallShade);
    color.rgb = applyContour(color.rgb, hitUV, texSize, contourFade);
    fragColor = color;
#endif
}
