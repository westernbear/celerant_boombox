#version 330
#extension GL_ARB_separate_shader_objects : require

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;

layout(std140) uniform SamplerInfo {
    vec2 OutSize;
    vec2 InSize;
    vec2 DepthSize;
};

layout(std140) uniform CinematicConfig {
    float FocusDistance;
    float FocusRange;
    float BlurStrength;
    float FxaaStrength;
    float AoStrength;
    float NearPlane;
    float FarPlane;
    float ReverseDepth;
    float RayStrength;
    float Aspect;
    float TanHalfFov;
    float HitZoom;
    float HitSplit;
    float HitFlash;
    float HitInvert;
    float HitShakeX;
    float HitShakeY;
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

const vec3 LUMA = vec3(0.299, 0.587, 0.114);
const float GOLDEN_ANGLE = 2.39996323;

vec3 sampleColor(vec2 uv) {
    return texture(InSampler, clamp(uv, vec2(0.0), vec2(1.0))).rgb;
}

// Minecraft 26.2+ renders with a reversed zero-to-one depth buffer (near = 1, far = 0).
// ReverseDepth = 1 un-inverts it, then the zero-to-one perspective formula recovers view distance.
float linearDepthAt(vec2 uv) {
    float raw = texture(DepthSampler, clamp(uv, vec2(0.0), vec2(1.0))).r;
    float forward = mix(raw, 1.0 - raw, clamp(ReverseDepth, 0.0, 1.0));
    float near = max(NearPlane, 0.001);
    float far = max(FarPlane, near + 1.0);
    float denominator = far - forward * (far - near);
    return (far * near) / max(denominator, 0.0001);
}

float circleOfConfusion(float distance) {
    if (BlurStrength <= 0.01) {
        return 0.0;
    }
    float outOfFocus = abs(distance - FocusDistance) - max(FocusRange, 0.05);
    float t = clamp(outOfFocus / max(FocusRange, 0.5), 0.0, 1.0);
    t = t * t * (3.0 - 2.0 * t);
    return t * BlurStrength;
}

vec3 depthOfField(vec2 uv, float coc) {
    if (coc <= 0.15) {
        return sampleColor(uv);
    }
    float resolutionScale = max(OutSize.y / 1080.0, 0.35);
    float radius = coc * resolutionScale;
    vec2 texel = 1.0 / InSize;
    vec3 sum = sampleColor(uv);
    float weightSum = 1.0;
    const int SAMPLES = 20;
    for (int i = 0; i < SAMPLES; i++) {
        float angle = float(i) * GOLDEN_ANGLE;
        float r = sqrt((float(i) + 0.5) / float(SAMPLES));
        vec2 offset = vec2(cos(angle), sin(angle)) * r * radius * texel;
        sum += sampleColor(uv + offset);
        weightSum += 1.0;
    }
    return sum / weightSum;
}

vec3 fxaa(vec2 uv) {
    vec3 rgbM = sampleColor(uv);
    if (FxaaStrength <= 0.001) {
        return rgbM;
    }
    vec2 texel = 1.0 / InSize;
    vec3 rgbNW = sampleColor(uv + vec2(-1.0, -1.0) * texel);
    vec3 rgbNE = sampleColor(uv + vec2(1.0, -1.0) * texel);
    vec3 rgbSW = sampleColor(uv + vec2(-1.0, 1.0) * texel);
    vec3 rgbSE = sampleColor(uv + vec2(1.0, 1.0) * texel);
    float lumaM = dot(rgbM, LUMA);
    float lumaNW = dot(rgbNW, LUMA);
    float lumaNE = dot(rgbNE, LUMA);
    float lumaSW = dot(rgbSW, LUMA);
    float lumaSE = dot(rgbSE, LUMA);
    float lumaMin = min(lumaM, min(min(lumaNW, lumaNE), min(lumaSW, lumaSE)));
    float lumaMax = max(lumaM, max(max(lumaNW, lumaNE), max(lumaSW, lumaSE)));
    float range = lumaMax - lumaMin;
    if (range < max(0.0312, lumaMax * 0.125)) {
        return rgbM;
    }
    vec2 dir;
    dir.x = -((lumaNW + lumaNE) - (lumaSW + lumaSE));
    dir.y = ((lumaNW + lumaSW) - (lumaNE + lumaSE));
    float dirReduce = max((lumaNW + lumaNE + lumaSW + lumaSE) * 0.03125, 0.0078125);
    float rcpDirMin = 1.0 / (min(abs(dir.x), abs(dir.y)) + dirReduce);
    dir = clamp(dir * rcpDirMin, vec2(-8.0), vec2(8.0)) * texel;
    vec3 rgbA = 0.5 * (sampleColor(uv + dir * (1.0 / 3.0 - 0.5))
        + sampleColor(uv + dir * (2.0 / 3.0 - 0.5)));
    vec3 rgbB = rgbA * 0.5 + 0.25 * (sampleColor(uv + dir * -0.5) + sampleColor(uv + dir * 0.5));
    float lumaB = dot(rgbB, LUMA);
    vec3 filtered = (lumaB < lumaMin || lumaB > lumaMax) ? rgbA : rgbB;
    return mix(rgbM, filtered, clamp(FxaaStrength, 0.0, 1.0));
}

// Screen-space ray-marched ambient occlusion: short rays march across neighbouring depth samples.
float ambientOcclusion(vec2 uv, float centerDistance) {
    if (AoStrength <= 0.001) {
        return 1.0;
    }
    vec2 texel = 1.0 / InSize;
    float pixelReach = max(5.0, OutSize.y / 140.0);
    float worldReach = clamp(centerDistance * 0.085, 0.45, 8.0);
    float occlusion = 0.0;
    const int DIRECTIONS = 8;
    const int STEPS = 3;
    float jitter = fract(sin(dot(uv * InSize, vec2(12.9898, 78.233))) * 43758.5453);
    for (int d = 0; d < DIRECTIONS; d++) {
        float angle = (float(d) + jitter) * (6.2831853 / float(DIRECTIONS));
        vec2 direction = vec2(cos(angle), sin(angle));
        float closest = 1.0;
        for (int s = 1; s <= STEPS; s++) {
            float stepDistance = (float(s) / float(STEPS)) * pixelReach;
            vec2 sampleUv = clamp(uv + direction * stepDistance * texel, vec2(0.0), vec2(1.0));
            float sampleDistance = linearDepthAt(sampleUv);
            float delta = centerDistance - sampleDistance;
            if (delta > 0.03 && delta < worldReach) {
                closest = min(closest, delta / worldReach);
            }
        }
        occlusion += 1.0 - closest;
    }
    occlusion = clamp(occlusion / float(DIRECTIONS * STEPS) * 2.2, 0.0, 1.0);
    return 1.0 - occlusion * clamp(AoStrength, 0.0, 1.0) * 0.65;
}

// Reconstructs a view-space position (camera at origin, forward = -Z) from a screen uv and
// linear forward depth. Keep this in sync with the perspective conventions used by Minecraft.
vec3 viewPositionAt(vec2 uv, float distanceAlongForward) {
    float aspect = max(Aspect, 0.1);
    float tanHalf = max(TanHalfFov, 0.1);
    vec2 ndc = uv * 2.0 - 1.0;
    ndc.y = -ndc.y;
    vec3 ray = normalize(vec3(ndc.x * aspect * tanHalf, ndc.y * tanHalf, -1.0));
    float forward = max(-ray.z, 0.0001);
    return ray * (distanceAlongForward / forward);
}

vec2 projectViewPosition(vec3 position) {
    float z = max(-position.z, 0.0001);
    float aspect = max(Aspect, 0.1);
    float tanHalf = max(TanHalfFov, 0.1);
    vec2 ndc = vec2(position.x / (z * aspect * tanHalf), position.y / (z * tanHalf));
    return vec2(ndc.x * 0.5 + 0.5, 0.5 - ndc.y * 0.5);
}

// Screen-space ray-marched reflections: reconstructs the view-space normal from depth
// derivatives, reflects the view ray and marches it against the depth buffer.
vec3 rayTracedSpecular(vec2 uv, float centerDistance) {
    if (RayStrength <= 0.001) {
        return vec3(0.0);
    }
    vec3 center = viewPositionAt(uv, centerDistance);
    vec2 texel = 1.0 / InSize;
    vec2 uvR = clamp(uv + vec2(texel.x, 0.0), vec2(0.0), vec2(1.0));
    vec2 uvU = clamp(uv + vec2(0.0, texel.y), vec2(0.0), vec2(1.0));
    float distanceR = linearDepthAt(uvR);
    float distanceU = linearDepthAt(uvU);
    vec3 positionR = viewPositionAt(uvR, distanceR);
    vec3 positionU = viewPositionAt(uvU, distanceU);
    vec3 normal = normalize(cross(positionR - center, positionU - center));
    if (normal.z < 0.0) {
        normal = -normal;
    }
    if (abs(distanceR - centerDistance) > max(centerDistance * 0.15, 1.5)
            || abs(distanceU - centerDistance) > max(centerDistance * 0.15, 1.5)) {
        normal = vec3(0.0, 0.0, 1.0);
    }
    vec3 viewDirection = normalize(center);
    vec3 reflected = reflect(viewDirection, normal);
    if (reflected.z >= -0.01) {
        return vec3(0.0);
    }
    float fresnel = pow(1.0 - clamp(dot(normal, -viewDirection), 0.0, 1.0), 3.0);
    fresnel = mix(0.15, 1.0, fresnel);
    vec3 position = center + normal * 0.06;
    float stepLength = 0.22;
    const int MARCH_STEPS = 18;
    vec3 hitColor = vec3(0.0);
    float hitWeight = 0.0;
    for (int i = 0; i < MARCH_STEPS; i++) {
        position += reflected * stepLength;
        if (position.z > -0.08) {
            break;
        }
        vec2 sampleUv = projectViewPosition(position);
        if (sampleUv.x < 0.0 || sampleUv.x > 1.0 || sampleUv.y < 0.0 || sampleUv.y > 1.0) {
            break;
        }
        float sampleDistance = linearDepthAt(sampleUv);
        float delta = position.z - (-sampleDistance);
        if (delta > -0.06 && delta < 0.55) {
            vec3 surface = viewPositionAt(sampleUv, sampleDistance);
            if (length(position.xy - surface.xy) < 0.65) {
                float edge = smoothstep(0.0, 0.12, min(min(sampleUv.x, 1.0 - sampleUv.x),
                        min(sampleUv.y, 1.0 - sampleUv.y)));
                hitColor = sampleColor(sampleUv);
                hitWeight = (1.0 - float(i) / float(MARCH_STEPS)) * edge;
                break;
            }
        }
        stepLength *= 1.16;
    }
    return hitColor * hitWeight * fresnel;
}

void main() {
    // Zooming in a little more than the shake moves keeps the picture's edge out of sight.
    vec2 shake = vec2(HitShakeX / max(Aspect, 0.1), HitShakeY);
    float zoom = 1.0 + HitZoom + 2.0 * max(abs(shake.x), abs(shake.y));
    vec2 uv = (texCoord - 0.5) / zoom + 0.5 + shake;
    float centerDistance = linearDepthAt(uv);
    float coc = circleOfConfusion(centerDistance);
    vec3 color;
    if (coc > 0.15) {
        color = depthOfField(uv, coc);
    } else {
        color = fxaa(uv);
    }
    float occlusion = ambientOcclusion(uv, centerDistance);
    color *= occlusion;
    vec3 reflection = rayTracedSpecular(uv, centerDistance);
    color += reflection * clamp(RayStrength, 0.0, 1.0) * occlusion * 0.65;
    if (HitSplit > 0.0001) {
        // Red and blue part along the line from the middle, a little even in the middle itself.
        vec2 away = (uv - 0.5) * 2.0 + vec2(0.35, 0.0);
        vec2 split = away * HitSplit / vec2(max(Aspect, 0.1), 1.0);
        color.r = sampleColor(uv + split).r;
        color.b = sampleColor(uv - split).b;
    }
    float negative = 1.0 - smoothstep(0.12, 0.45, dot(color, LUMA));
    color = mix(color, vec3(negative), clamp(HitInvert, 0.0, 1.0));
    color += (1.0 - color) * clamp(HitFlash, 0.0, 1.0);
    fragColor = vec4(clamp(color, vec3(0.0), vec3(1.0)), 1.0);
}
