// A flat overlay blends as F = K + t * B. Differences between pixels
// cancel K, including a coloured panel's tint. A label/opaque icon has
// t = 0. Reject taps across a label, a panel edge or a different tint.
float bridgeTransmission(sampler2D scene, ivec2 p, vec3 full, vec3 base) {
    const ivec2 offsets[12] = ivec2[12](
        ivec2(-2,0), ivec2(2,0), ivec2(0,-2), ivec2(0,2),
        ivec2(-7,-3), ivec2(7,3), ivec2(-3,7), ivec2(3,-7),
        ivec2(-17,0), ivec2(17,0), ivec2(0,-17), ivec2(0,17));
    ivec2 limit = textureSize(scene, 0) - 1;
    float energy = 0.0;
    float slope = 0.0;
    int support = 0;
    for (int i = 0; i < 12; ++i) {
        ivec2 q = clamp(p + offsets[i], ivec2(0), limit);
        vec3 db = texelFetch(scene, q, 0).rgb * bridgeVig(q) - base;
        vec3 df = texelFetch(FullSampler, q, 0).rgb - full;
        float e = dot(db, db);
        float t = clamp(dot(db, df) / max(e, 1e-6), 0.0, 1.0);
        vec3 err = abs(df - db * t);
        if (max(max(err.x, err.y), err.z) > 0.013) continue;
        ++support;
        energy += e;
        slope += t * e;
    }
    if (support < 5 || energy < 0.001) return 0.0;
    float t = slope / energy;
    vec3 tint = full - t * base;
    if (t < 0.06 || t > 0.985 || any(lessThan(tint, vec3(-0.018)))
            || any(greaterThan(tint, vec3(1.018 - t)))) return 0.0;
    return t;
}
