// All four normalized Lanczos-2 weights share 2*sin(pi*t)/(pi*pi).
// Cancel it analytically, leaving a single sine/cosine pair per axis.
vec4 historyWeights(float t) {
    float a = sin(1.5707963268 * t);
    float b = cos(1.5707963268 * t);
    vec4 d = vec4(1.0+t, t, 1.0-t, 2.0-t);
    vec4 w = vec4(-b, a, b, -a) / max(d*d, vec4(1e-12));
    if (t < 1e-6) return vec4(0,1,0,0);
    if (t > 0.999999) return vec4(0,0,1,0);
    return w / dot(w, vec4(1));
}

// Use one fetch on stationary pixels. For a subpixel move combine the
// two positive inner weights along each outer edge using linear sampling.
// Keep all four centre texels separate for the original deringing clamp.
vec4 historyFast(ivec2 pos, vec2 mv, ivec2 dims) {
    vec2 motionPx = mv * vec2(dims);
    if (all(lessThan(abs(motionPx), vec2(0.001)))) return LoadHistory(pos);
    vec2 delta = floor(motionPx);
    vec2 f = motionPx - delta;
    ivec2 p = pos + ivec2(delta);
    vec4 wx = historyWeights(f.x), wy = historyWeights(f.y);
    vec2 pair = vec2(wx.y+wx.z, wy.y+wy.z);
    vec2 mid = vec2(wx.z,wy.z) / pair;
    vec2 inv = vec2(1.0) / vec2(dims);
    vec2 uv = (vec2(p) + 0.5 + mid) * inv;
    vec2 lo = (vec2(p) - 0.5) * inv, hi = (vec2(p) + 2.5) * inv;
    vec4 a = textureLod(r_internal_upscaled_color, lo, 0.0);
    vec4 b = textureLod(r_internal_upscaled_color, vec2(hi.x,lo.y), 0.0);
    vec4 c = textureLod(r_internal_upscaled_color, vec2(lo.x,hi.y), 0.0);
    vec4 d = textureLod(r_internal_upscaled_color, hi, 0.0);
    vec4 e = textureLod(r_internal_upscaled_color, vec2(uv.x,lo.y), 0.0);
    vec4 g = textureLod(r_internal_upscaled_color, vec2(uv.x,hi.y), 0.0);
    vec4 h = textureLod(r_internal_upscaled_color, vec2(lo.x,uv.y), 0.0);
    vec4 j = textureLod(r_internal_upscaled_color, vec2(hi.x,uv.y), 0.0);
    ivec2 l = clamp(p, ivec2(0), dims-1), r = clamp(p+1, ivec2(0), dims-1);
    vec4 q = LoadHistory(l);
    vec4 u = LoadHistory(ivec2(r.x,l.y));
    vec4 v = LoadHistory(ivec2(l.x,r.y));
    vec4 k = LoadHistory(r);
    vec4 center = (q * wx.y + u * wx.z) * wy.y + (v * wx.y + k * wx.z) * wy.z;
    vec4 filtered = center + (a*wx.x + e*pair.x + b*wx.w)*wy.x
         + (c*wx.x + g*pair.x + d*wx.w)*wy.w + (h*wx.x + j*wx.w)*pair.y;
    return clamp(filtered, min(min(q,u),min(v,k)), max(max(q,u),max(v,k)));
}
