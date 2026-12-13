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

const vec3 RIM_HOT = vec3(1.0, 0.93, 1.0);
const vec3 RIM_BLUE = vec3(0.36, 0.42, 1.0);
const vec3 RIM_VIOLET = vec3(0.62, 0.30, 1.0);
const vec3 EMBER = vec3(0.85, 0.22, 0.95);

// mask alpha per texel around the 0.5 contour of fishing_hole_1.png
const float MASK_RAMP = 0.0075;
const float BURN_LAG = 0.8;

// two layers sliding against each other, so bays open and close in place instead of drifting
float burnField(vec2 p, float t) {
    float n1 = texture2D(noiseTex, p / 1700.0 + t * vec2(0.0100, 0.0060)).r;
    float n2 = texture2D(noiseTex, p / 1100.0 + vec2(0.37, 0.11) - t * vec2(0.0080, -0.0120)).r;
    return n1 + n2 - 1.0;
}

void main() {
    vec2 uvq = gl_TexCoord[0].xy;
    vec2 d = uvq - vec2(0.5);
    vec2 p = d * maskSize;
    float rq = length(d);

    float a = 0.0;
    if (uvq.x >= 0.0 && uvq.x <= 1.0 && uvq.y >= 0.0 && uvq.y <= 1.0) {
        a = texture2D(maskTex, uvq * maskTexScale).a;
    }

    float fray1 = texture2D(noiseTex, p / 435.0 + time * vec2(0.0078, -0.0050)).r;
    float fray2 = texture2D(noiseTex, p / 140.0 + vec2(0.23, 0.07) + time * vec2(-0.0118, 0.0)).r;
    float fray = (fray1 - 0.5) * 0.26 + (fray2 - 0.5) * 0.12;

    float field = 0.0;
    float rate = 0.0;
    if (burn > 0.0) {
        field = burnField(p, time);
        rate = clamp((field - burnField(p, time - BURN_LAG)) * 14.0, -1.0, 1.0);
    }

    // noise only moves the edge inside the mask's own ramp, the core stays open and the far field closed
    float zone = smoothstep(0.02, 0.30, a) * (1.0 - smoothstep(0.70, 0.98, a));
    float pinch = 1.0 - abs(2.0 * a - 1.0);
    float e = a + fray * pinch + field * burn * 0.42 * zone;

    // e per world unit and per screen pixel at the edge
    float g = MASK_RAMP * 1000.0 / max(maskSize, 1.0);
    float gPx = g * max(pxUnit, 0.25);

    float hole = smoothstep(0.5 - gPx, 0.5 + gPx, e);

    if (maskOnly > 0.5) {
        if (hole < 0.5) discard;
        gl_FragColor = vec4(1.0);
        return;
    }

    float fade = 1.0 - smoothstep(0.50, 0.64, rq);
    float hot = smoothstep(0.10, 0.85, rate) * burn;
    float cold = smoothstep(-0.10, -0.85, rate) * burn;

    vec3 fill = vec3(0.0);
    if (hole > 0.0) {
        float rn = clamp(rq * 2.0 / 0.70, 0.0, 1.2);

        vec2 uvFar = (p + parallax) / 4096.0 + vec2(0.5) + time * vec2(0.0004, 0.0002);
        vec3 deep = texture2D(farTex, uvFar).rgb;
        deep = deep * 1.5 + deep * deep * 1.8;

        vec2 uvMid = (p + parallax * 0.6) * 2.1 / 1024.0 + vec2(0.29, 0.12) + time * vec2(0.0050, 0.0020);
        vec3 mid = texture2D(cloudTex, uvMid).rgb;
        mid *= (0.2 + 1.2 * smoothstep(0.2, 0.7, mid.b)) * vec3(0.50, 0.42, 0.80);

        float twist = 0.35 * smoothstep(0.3, 1.0, rn);
        float ct = cos(twist);
        float st = sin(twist);
        vec2 pn = vec2(p.x * ct - p.y * st, p.x * st + p.y * ct);
        vec2 uvNear = (pn + parallax * 0.3) / 1024.0 + vec2(0.04, 0.68) + time * vec2(0.0108, -0.0058);
        vec3 cloud = texture2D(cloudTex, uvNear).rgb;
        cloud *= 0.30 + 1.6 * smoothstep(0.22, 0.72, cloud.b);

        // bright cloud in a band under the rim, dark in the middle so motes read there
        float band = 0.10 + 0.90 * pow(smoothstep(0.38, 1.0, rn), 1.3);
        float well = 0.35 + 0.65 * smoothstep(0.0, 0.8, rn);
        fill = deep * well + mid * (0.22 + 0.5 * band) * well + cloud * band * 1.3;

        // opening: light comes through first, the cloud shows behind it as the heat drops
        fill = fill * (1.0 - 0.5 * heat) + RIM_BLUE * (pow(heat, 1.5) * 0.9) + RIM_HOT * (heat * heat * heat * 0.5);

        // the cut has a wall: a dark step just inside the edge, then light under the lip
        float wall = smoothstep(0.5 + 0.8 * g, 0.5 + 3.5 * g, e) * (1.0 - smoothstep(0.5 + 5.0 * g, 0.5 + 16.0 * g, e));
        fill *= 1.0 - 0.6 * wall * (1.0 - heat);
        float lipD = (e - 0.5 - 20.0 * g) / (12.0 * g);
        fill += RIM_BLUE * (exp(-lipD * lipD) * (0.16 + 0.5 * heat + 0.25 * hot));
    }

    // the line on the edge: white where the fabric is burning back, thin and violet where it mends
    float flicker = 0.35 + 1.3 * texture2D(noiseTex, p / 770.0 + vec2(0.035, 0.0) + time * vec2(0.0040, 0.0)).r;
    flicker = mix(flicker, 1.4, max(heat, hot * 0.6));
    float lineW = max(2.3, 1.3 * pxUnit) * g * (1.0 + 0.9 * hot - 0.35 * cold);
    float lineD = (e - 0.5) / lineW;
    float line = exp(-lineD * lineD) * flicker;
    float glowD = (e - 0.5) / ((8.0 + 6.0 * hot) * g);
    float glow = exp(-glowD * glowD) * flicker;

    vec3 add = RIM_HOT * (line * (0.75 + 0.25 * heat) * (1.0 - 0.45 * cold));
    add += mix(RIM_VIOLET, EMBER, hot * 0.6) * (glow * (0.5 + 0.3 * hot));

    float outside = 1.0 - hole;
    float reach = clamp(e / 0.5, 0.0, 1.0);

    // embers ahead of a burning edge, and the scorched fabric they sit on
    float ahead = clamp((0.5 - e) / (22.0 * g), 0.0, 1.0);
    float ember = (1.0 - ahead) * (1.0 - ahead) * outside * hot;
    float spark = smoothstep(0.62, 0.90, fray2) * smoothstep(0.45, 0.75, fray1);
    add += EMBER * (ember * (0.22 + 0.9 * spark));
    float scorch = (1.0 - smoothstep(0.0, 45.0 * g, 0.5 - e)) * outside * (0.20 + 0.45 * hot) * burn;

    // light spilling onto the fabric around the hole, wider while it opens
    add += RIM_BLUE * (pow(reach, 2.2) * outside * (0.50 + 0.6 * heat));
    add += RIM_VIOLET * (pow(reach, 0.9) * outside * (0.12 + 0.1 * heat));
    if (heat > 0.0) {
        float halo = exp(-max(rq - 0.36, 0.0) / (0.028 + 0.04 * heat));
        add += RIM_BLUE * (halo * outside * 0.5 * heat);
    }

    float coverage = hole + scorch * outside;
    vec3 colour = fill * hole + add;
    float k = alphaMult * fade;

    if (coverage * k <= 0.0 && colour.r + colour.g + colour.b <= 0.0) discard;

    // premultiplied: the fill covers, the rim and spill add
    gl_FragColor = vec4(colour * k, coverage * k);
}
