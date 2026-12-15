uniform sampler2D maskTex;
uniform sampler2D noiseTex;
uniform sampler2D farTex;
uniform sampler2D cloudTex;

uniform float alphaMult;
uniform float maskSize;
uniform vec2 maskTexScale;
uniform float time;
uniform float burn;
uniform float heat;
uniform float pxUnit;
uniform vec2 parallax;
uniform float maskOnly;
uniform float soft;
uniform vec2 seed;

const vec3 RIM_HOT = vec3(1.0, 0.93, 1.0);
const vec3 RIM_BLUE = vec3(0.36, 0.42, 1.0);
const vec3 RIM_VIOLET = vec3(0.62, 0.30, 1.0);
const vec3 EMBER = vec3(0.85, 0.22, 0.95);

// half width of the outline's alpha ramp in mask texels, and its slope at 0.5
const float RAMP_HALF = 100.0;
const float MASK_RAMP = 0.0075;
const float BURN_LAG = 0.8;

// overall brightness of what shows through the hole, and of the line, glow and spill around it
const float FILL_GAIN = 0.63;
const float RIM_GAIN = 0.75;

// two layers sliding against each other, so bays open and close in place instead of drifting
float burnField(vec2 p, float t) {
    float n1 = texture2D(noiseTex, p / 1400.0 + t * vec2(0.0120, 0.0070)).g;
    float n2 = texture2D(noiseTex, p / 1000.0 + vec2(0.37, 0.11) - t * vec2(0.0100, -0.0150)).g;
    return (n1 + n2 - 1.0) * 1.6;
}

// radius of fishing_hole_1.png's alpha 0.5 contour in mask texels, 8 harmonics over the angle
// the 8-bit mask itself steps the contour by a pixel, so the cut never samples it
float outline(vec2 dir) {
    float c1 = dir.x;
    float c0 = 1.0;
    float s0 = 0.0;
    float c = dir.x;
    float s = dir.y;
    float r = 328.9 - 2.29 * c + 9.55 * s;
    float cn = 2.0 * c1 * c - c0;
    float sn = 2.0 * c1 * s - s0;
    r += 9.44 * cn + 5.83 * sn;
    c0 = c; s0 = s; c = cn; s = sn;
    cn = 2.0 * c1 * c - c0;
    sn = 2.0 * c1 * s - s0;
    r += 4.42 * cn + 8.05 * sn;
    c0 = c; s0 = s; c = cn; s = sn;
    cn = 2.0 * c1 * c - c0;
    sn = 2.0 * c1 * s - s0;
    r += 22.1 * cn + 5.24 * sn;
    c0 = c; s0 = s; c = cn; s = sn;
    cn = 2.0 * c1 * c - c0;
    sn = 2.0 * c1 * s - s0;
    r += -4.72 * cn - 0.15 * sn;
    c0 = c; s0 = s; c = cn; s = sn;
    cn = 2.0 * c1 * c - c0;
    sn = 2.0 * c1 * s - s0;
    r += -3.07 * cn - 2.51 * sn;
    c0 = c; s0 = s; c = cn; s = sn;
    cn = 2.0 * c1 * c - c0;
    sn = 2.0 * c1 * s - s0;
    r += 1.86 * cn - 3.21 * sn;
    c0 = c; s0 = s; c = cn; s = sn;
    cn = 2.0 * c1 * c - c0;
    sn = 2.0 * c1 * s - s0;
    r += 1.45 * cn + 0.54 * sn;
    return r;
}

void main() {
    vec2 uvq = gl_TexCoord[0].xy;
    vec2 d = uvq - vec2(0.5);
    vec2 p = d * maskSize;
    float rq = length(d);
    float torn = 1.0 - soft;

    float a = 0.0;
    if (soft > 0.5) {
        if (uvq.x >= 0.0 && uvq.x <= 1.0 && uvq.y >= 0.0 && uvq.y <= 1.0) {
            a = texture2D(maskTex, uvq * maskTexScale).a;
        }
    } else {
        a = smoothstep(-RAMP_HALF, RAMP_HALF, outline(d / max(rq, 0.00001)) - rq * 1000.0);
    }

    // per-pond offset, so two ponds never show the same outline or cloud
    vec2 q = p + seed;

    float fray = 0.0;
    float field = 0.0;
    float rate = 0.0;
    if (torn > 0.0) {
        float fray1 = texture2D(noiseTex, q / 960.0 + time * vec2(0.0030, -0.0020)).r;
        float fray2 = texture2D(noiseTex, q / 600.0 + vec2(0.23, 0.07) + time * vec2(-0.0040, 0.0012)).b;
        fray = (fray1 - 0.5) * 0.55 + (fray2 - 0.5) * 0.20;

        if (burn > 0.0) {
            field = burnField(q, time);
            rate = clamp((field - burnField(q, time - BURN_LAG)) * 9.0, -1.0, 1.0);
        }
    }

    // noise only moves the edge inside the mask's own ramp, the core stays open and the far field closed
    float zone = smoothstep(0.02, 0.30, a) * (1.0 - smoothstep(0.70, 0.98, a));
    float pinch = 1.0 - abs(2.0 * a - 1.0);
    float e = a + fray * pinch + field * burn * 0.42 * zone;

    // e per world unit at the edge
    float g = MASK_RAMP * 1000.0 / max(maskSize, 1.0);

    // widths of everything beside the line, capped so a small pond keeps them on the mask's ramp
    float gb = min(g, 0.011);
    float ramp = smoothstep(0.0, 0.08, a) * (1.0 - smoothstep(0.80, 0.97, a));

    // the cut is feathered over a few units, never under two pixels
    float feather = max(2.5, 1.2 * pxUnit) * g;
    float hole = mix(smoothstep(0.5 - feather, 0.5 + feather, e), a, soft);

    if (maskOnly > 0.5) {
        if (e < 0.5) discard;
        gl_FragColor = vec4(1.0);
        return;
    }

    float fade = 1.0 - smoothstep(0.50, 0.64, rq);
    float hot = smoothstep(0.10, 0.85, rate) * burn;
    float cold = smoothstep(-0.10, -0.85, rate) * burn;
    float calm = 1.0 - heat;

    vec3 fill = vec3(0.0);
    if (hole > 0.0) {
        float rn = clamp(rq * 2.0 / 0.70, 0.0, 1.2);

        vec2 uvFar = (q + parallax) / 4096.0 + vec2(0.5) + time * vec2(0.0004, 0.0002);
        vec3 deep = texture2D(farTex, uvFar).rgb;
        deep = deep * 1.5 + deep * deep * 1.8;

        vec2 uvMid = (q + parallax * 0.6) * 2.1 / 1024.0 + vec2(0.29, 0.12) + time * vec2(0.0050, 0.0020);
        vec3 mid = texture2D(cloudTex, uvMid).rgb;
        mid *= (0.2 + 1.2 * smoothstep(0.2, 0.7, mid.b)) * vec3(0.50, 0.42, 0.80);

        float twist = 0.35 * smoothstep(0.3, 1.0, rn);
        float ct = cos(twist);
        float st = sin(twist);
        vec2 pn = vec2(p.x * ct - p.y * st, p.x * st + p.y * ct);
        vec2 uvNear = (pn + seed + parallax * 0.3) / 1024.0 + vec2(0.04, 0.68) + time * vec2(0.0108, -0.0058);
        vec3 cloud = texture2D(cloudTex, uvNear).rgb;
        cloud *= 0.30 + 1.6 * smoothstep(0.22, 0.72, cloud.b);

        // bright cloud in a band under the rim, dark in the middle so motes read there
        float band = 0.10 + 0.90 * pow(smoothstep(0.38, 1.0, rn), 1.3);
        float well = 0.35 + 0.65 * smoothstep(0.0, 0.8, rn);
        fill = deep * well + mid * (0.22 + 0.5 * band) * well + cloud * band * 1.3;

        // opening: plain light comes through first, the cloud only shows once the hole is wide enough to read it
        vec3 light = mix(RIM_BLUE, RIM_HOT, heat * heat * (1.0 - 0.6 * rn)) * (0.55 + 0.45 * heat);
        fill = mix(fill, light, smoothstep(0.0, 0.55, heat));

        // the cut has a wall: a dark step just inside the edge, then light under the lip
        float wall = smoothstep(0.5 + 2.0 * gb, 0.5 + 6.0 * gb, e) * (1.0 - smoothstep(0.5 + 8.0 * gb, 0.5 + 22.0 * gb, e));
        fill *= 1.0 - 0.5 * wall * calm * calm * torn;
        float lipD = (e - 0.5 - 26.0 * gb) / (14.0 * gb);
        fill += RIM_BLUE * (exp(-lipD * lipD) * (0.12 + 0.25 * hot) * calm * torn * ramp);
    }

    vec3 add = vec3(0.0);
    float coverage = hole;
    if (torn > 0.0) {
        // the line on the edge: white where the fabric is burning back, thin and violet where it mends
        float flicker = 0.55 + 0.9 * texture2D(noiseTex, q / 770.0 + vec2(0.035, 0.0) + time * vec2(0.0040, 0.0)).b;
        flicker = mix(flicker, 1.2, max(heat, hot * 0.6));
        float lineW = max(3.5, 1.6 * pxUnit) * g * (1.0 + 0.7 * hot - 0.3 * cold);
        float lineD = (e - 0.5) / lineW;
        float line = exp(-lineD * lineD) * flicker;
        float glowD = (e - 0.5) / ((14.0 + 8.0 * hot) * gb);
        float glow = exp(-glowD * glowD) * flicker;

        add = RIM_HOT * (line * (0.48 + 0.42 * heat) * (1.0 - 0.45 * cold));
        add += mix(RIM_VIOLET, EMBER, hot * 0.6) * (glow * (0.35 + 0.3 * hot));

        float outside = 1.0 - hole;
        float reach = clamp(e / 0.5, 0.0, 1.0);

        // a burning edge glows ahead of itself and leaves the fabric it crossed scorched
        float ahead = clamp((0.5 - e) / (30.0 * gb), 0.0, 1.0);
        add += EMBER * ((1.0 - ahead) * (1.0 - ahead) * outside * hot * calm * ramp * 0.35);
        float scorch = (1.0 - smoothstep(0.0, 45.0 * gb, 0.5 - e)) * outside * (0.20 + 0.45 * hot) * burn * calm * ramp;

        // light spilling onto the fabric around the hole, wider while it opens
        add += RIM_BLUE * (pow(reach, 2.2) * outside * (0.34 + 0.76 * heat));
        add += RIM_VIOLET * (pow(reach, 0.9) * outside * (0.08 + 0.14 * heat));
        if (heat > 0.0) {
            float halo = exp(-max(rq - 0.36, 0.0) / (0.028 + 0.04 * heat));
            add += RIM_BLUE * (halo * outside * 0.5 * heat);
        }

        add *= torn;
        coverage = hole + scorch * outside * torn;
    }

    vec3 colour = fill * (hole * FILL_GAIN) + add * RIM_GAIN;
    float k = alphaMult * fade;

    if (coverage * k <= 0.0 && colour.r + colour.g + colour.b <= 0.0) discard;

    // premultiplied: the fill covers, the rim and spill add
    gl_FragColor = vec4(colour * k, coverage * k);
}
