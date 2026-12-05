#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

// Les effets des sorts de Mushoku. La géométrie ne donne que la forme ; tout le reste est calculé ici.
//   MODE 0 : un filament de lumière (u : en travers, v : le long, en blocs)
//   MODE 1 : du feu (u : autour du jet, périodique ; v : de la bouche à la pointe, 0 à 1)
//   MODE 2 : un voile d'énergie (u : autour, périodique ; v : du bas vers le haut, 0 à 1)
//   MODE 3 : de l'air tranchant (u : en travers ; v : le long, en blocs)
//   MODE 4 : de l'eau qui tombe (u : autour, périodique ; v : la hauteur, en blocs, depuis le sol)
//   MODE 5 : de la brume, mélangée et non additionnée (u : autour, périodique ; v : de bas en haut, 0 à 1)
//   MODE 6 : l'air qui tremble de chaleur : la scène copiée, relue avec un décalage (v : 0 à 1 d'un bord à l'autre)

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec4 vertexColor;
layout(location = 3) in vec2 shapeCoord;

layout(location = 0) out vec4 fragColor;

#if MODE == 6
uniform sampler2D Sampler0;
#endif

const float TAU = 6.28318530718;

float hash(vec3 p) {
    p = fract(p * 0.3183099 + 0.1);
    p *= 17.0;
    return fract(p.x * p.y * p.z * (p.x + p.y + p.z));
}

float noise(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash(i + vec3(0, 0, 0)), hash(i + vec3(1, 0, 0)), f.x),
                   mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x),
                   mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}

float fbm(vec3 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += amp * noise(p);
        p = p * 2.03 + vec3(1.7, 9.2, 3.1);
        amp *= 0.5;
    }
    return sum;
}

// Un point sur un cercle : pour que le bruit ne fasse pas de couture là où u repasse de 1 à 0.
vec2 around(float u, float radius) {
    return vec2(cos(u * TAU), sin(u * TAU)) * radius;
}

// Le feu : du blanc au cœur, puis jaune, orange, rouge, et une fumée sombre aux franges.
vec3 fireRamp(float heat) {
    vec3 c = mix(vec3(0.35, 0.04, 0.0), vec3(1.0, 0.25, 0.02), smoothstep(0.0, 0.35, heat));
    c = mix(c, vec3(1.0, 0.62, 0.12), smoothstep(0.3, 0.6, heat));
    c = mix(c, vec3(1.0, 0.95, 0.75), smoothstep(0.6, 0.95, heat));
    return c;
}

void main() {
    float time = GameTime * 1200.0;
    vec2 uv = shapeCoord;
    vec3 tint = vertexColor.rgb;
    float strength = vertexColor.a;
    vec3 color;
    float alpha;

#if MODE == 0
    float d = abs(uv.x - 0.5) * 2.0;
    float core = exp(-d * d * 30.0);
    float halo = exp(-d * d * 4.0) * 0.6;
    float shimmer = 0.75 + 0.5 * noise(vec3(uv.y * 2.5 - time * 9.0, uv.x * 3.0, time * 4.0));
    color = mix(tint, vec3(1.0), core * 0.85) * shimmer;
    alpha = strength * (core + halo) * (1.0 - smoothstep(0.85, 1.0, d));
#elif MODE == 1
    vec2 ring = around(uv.x, 1.3);
    float v = uv.y;
    // Les langues de flamme montent le long du jet en se tordant.
    float n = fbm(vec3(ring, v * 6.0 - time * 5.0));
    float m = fbm(vec3(ring * 2.0 + n, v * 11.0 - time * 8.0));
    float heat = (1.0 - v) * 1.15 - 0.15 + (n - 0.5) * 0.9 + (m - 0.5) * 0.5;
    float body = smoothstep(0.05, 0.35, heat);
    color = fireRamp(heat) * mix(vec3(1.0), tint, 0.25) * 1.6;
    alpha = strength * body * smoothstep(0.0, 0.08, v);
#elif MODE == 2
    float v = uv.y;
    vec2 ring = around(uv.x, 3.0);
    // Un treillis de losanges, dont les fils s'allument quand un courant les traverse.
    vec2 cell = vec2(uv.x * 36.0 + v * 6.0, uv.x * 36.0 - v * 6.0 * 2.0);
    vec2 grid = abs(fract(cell) - 0.5);
    float lines = smoothstep(0.42, 0.5, max(grid.x, grid.y));
    float flow = fbm(vec3(ring, v * 4.0 - time * 1.4));
    // Une bande plus vive remonte le voile.
    float band = 1.0 - smoothstep(0.0, 0.12, abs(fract(v - time * 0.35) - 0.5));
    float pulse = 0.6 + 0.4 * sin(time * 3.0 + flow * 6.0);
    color = mix(tint, vec3(1.0), lines * 0.5 + band * 0.3);
    alpha = strength * (0.22 + lines * (0.5 + flow) * pulse + band * 0.6 + flow * 0.25);
#elif MODE == 3
    float d = abs(uv.x - 0.5) * 2.0;
    // Des stries d'air étirées le long du souffle, qui filent vers l'arrière.
    float streak = fbm(vec3(uv.x * 9.0, uv.y * 0.9 - time * 7.0, time * 0.5));
    float fine = noise(vec3(uv.x * 26.0, uv.y * 2.0 - time * 12.0, 0.0));
    float cut = smoothstep(0.42, 0.78, streak * 0.8 + fine * 0.35);
    float edge = 1.0 - smoothstep(0.55, 1.0, d);
    float core = exp(-d * d * 16.0);
    color = mix(tint, vec3(1.0), core * 0.6 + cut * 0.3);
    alpha = strength * edge * (cut * 0.85 + core * 0.35);
#elif MODE == 4
    vec2 ring = around(uv.x, 4.0);
    // Des filets d'eau qui dévalent la colonne ; de l'écume là où ils se heurtent, et tout en bas.
    float flow = fbm(vec3(ring, uv.y * 0.35 + time * 7.0));
    float streak = noise(vec3(ring * 3.0, uv.y * 0.12 + time * 9.0));
    float foam = smoothstep(0.58, 0.8, flow) + (1.0 - smoothstep(0.0, 2.5, uv.y)) * 0.8;
    foam = clamp(foam, 0.0, 1.0);
    color = mix(tint * 0.9, vec3(0.92, 0.97, 1.0), foam);
    alpha = strength * (0.18 + streak * 0.4 + foam * 0.55);
#elif MODE == 5
    vec2 ring = around(uv.x, 2.5);
    // Des volutes lentes, qui roulent sur elles-mêmes ; plus denses au ras du sol.
    float n = fbm(vec3(ring + vec2(time * 0.05, 0.0), uv.y * 3.0 + time * 0.12));
    float m = fbm(vec3(ring * 2.0 + n, uv.y * 5.0 - time * 0.08));
    color = tint * (0.82 + 0.18 * m);
    alpha = strength * smoothstep(0.28, 0.72, n * 0.7 + m * 0.5) * (1.1 - uv.y * 0.6);
#else
    // On relit la scène un peu à côté de ce pixel ; le décalage ondule et monte, comme l'air chaud.
    vec2 screen = gl_FragCoord.xy / ScreenSize;
    float edge = sin(3.14159 * clamp(uv.y, 0.0, 1.0));
    vec3 p = vec3(around(uv.x, 2.0), uv.y * 4.0 - time * 3.0);
    vec2 wobble = vec2(fbm(p), fbm(p + vec3(5.2, 1.3, 2.7))) - 0.5;
    vec2 offset = wobble * 0.03 * edge * strength;
    color = texture(Sampler0, screen + offset).rgb;
    alpha = edge * min(1.0, strength * 1.5);
#endif

    float fog = total_fog_value(sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd,
            FogRenderDistanceStart, FogRenderDistanceEnd);
    alpha *= 1.0 - fog;
    if (alpha <= 0.002) {
        discard;
    }
    fragColor = vec4(color, clamp(alpha, 0.0, 1.0)) * ColorModulator;
}
