#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:dynamictransforms.glsl>
#include <minecraft:globals.glsl>

// Les passages des portails anciens (u, v : de 0 à 1 d'un bord à l'autre du rectangle qui porte l'ellipse).
//   MODE 0 : la fenêtre : l'image de l'autre côté (Sampler0), relue au pixel près, dans un liseré de runes
//   MODE 1 : le voile : sans image de l'autre côté (de dos, de trop loin), une brume qui tourne
//   MODE 2 : la boule de magie qui se concentre pendant la charge (u, v : un disque face à la caméra)
// La couleur du sommet est celle du rang ; son alpha, l'ouverture (de 0 à 1).

layout(location = 0) in vec4 vertexColor;
layout(location = 1) in vec2 shapeCoord;

layout(location = 0) out vec4 fragColor;

#if MODE == 0 || MODE == 3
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

void main() {
    float time = GameTime * 1200.0;
    vec3 tint = vertexColor.rgb;
    float open = vertexColor.a;
    vec2 c = shapeCoord * 2.0 - 1.0;
    float r = length(c);
    float angle = atan(c.y, c.x) / TAU;

#if MODE == 3
    // La couverture plein écran, juste après la bascule : la copie de l'autre côté, telle quelle.
    fragColor = vec4(texture(Sampler0, gl_FragCoord.xy / ScreenSize).rgb, 1.0);
#elif MODE == 2
    // La boule : un cœur blanc, un halo coloré, des volutes qui s'enroulent vers le centre.
    float swirl = noise(vec3(angle * 8.0 + r * 4.0 - time * 3.0, r * 6.0, time));
    float core = exp(-r * r * 14.0);
    float halo = exp(-r * r * 3.5) * (0.55 + 0.45 * swirl);
    vec3 color = mix(tint, vec3(1.0), core);
    float alpha = clamp(core + halo, 0.0, 1.0) * (1.0 - smoothstep(0.85, 1.0, r));
    if (alpha <= 0.01) {
        discard;
    }
    fragColor = vec4(color * 1.4, alpha) * ColorModulator;
#else
    // Le bord de l'ellipse ondule un peu, comme une flamme de mana.
    float edge = 1.0 + 0.008 * sin(angle * TAU * 9.0 + time * 4.0) + 0.006 * (noise(vec3(angle * 30.0, time * 2.0, 0.0)) - 0.5);
    if (r > edge) {
        discard;
    }
    float rim = smoothstep(edge - 0.07, edge, r);
    float runes = step(0.55, noise(vec3(angle * 48.0 - time * 1.5, 0.0, 3.0))) * smoothstep(edge - 0.07, edge - 0.03, r);
#if MODE == 0
    vec3 inside = texture(Sampler0, gl_FragCoord.xy / ScreenSize).rgb;
    // L'ouverture : la vue se dégage du centre vers le bord.
    float reveal = smoothstep(open * 1.15 - 0.15, open * 1.15, r);
    inside = mix(inside, tint * 0.6 + 0.4, reveal);
#else
    float mist = noise(vec3(angle * 6.0 - time * 1.2, r * 5.0 - time * 0.8, time * 0.3));
    vec3 inside = mix(tint * 0.25, tint * 0.9, mist * (1.0 - r * 0.5));
#endif
    vec3 color = mix(inside, tint * 1.6 + 0.3, clamp(rim * 0.85 + runes, 0.0, 1.0));
    fragColor = vec4(color, 1.0) * ColorModulator;
#endif
}
