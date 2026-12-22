package com.mineradio.android.ui

internal object StageShaders {
    const val VERTEX = """
        attribute vec2 aPosition;
        attribute vec2 aUv;
        varying mediump vec2 vUv;
        void main() {
            vUv = aUv;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """

    const val FRAGMENT = """
        precision mediump float;
        varying mediump vec2 vUv;
        uniform sampler2D uCover;
        uniform float uHasCover;
        uniform vec3 uPrimary;
        uniform vec3 uSecondary;
        uniform vec3 uGlow;
        uniform float uPulse;
        uniform float uBass;
        uniform float uEnergy;
        uniform float uRhythmGain;

        void main() {
            float kick = clamp(uPulse * uRhythmGain, 0.0, 1.0);
            float bass = clamp(uBass * uRhythmGain, 0.0, 1.0);
            float body = clamp(uEnergy * uRhythmGain, 0.0, 1.0);
            vec2 p = vUv - 0.5;
            float edge = 1.0 - smoothstep(0.31, 0.495, length(p));
            vec2 grid = (p / (1.0 + 0.04 * kick) + 0.5) * 72.0;
            vec2 center = (floor(grid) + 0.5) / 72.0;
            float d = length(fract(grid) - 0.5);
            float radius = 0.35 + 0.08 * kick;
            float dotMask = 1.0 - smoothstep(radius - 0.105, radius + 0.105, d);
            float halo = 1.0 - smoothstep(0.12, 0.71, d);

            float sweep = smoothstep(0.04, 0.94, center.x * 0.6 + center.y * 0.4);
            vec3 palette = mix(uSecondary, uGlow, sweep);
            vec3 ambient = mix(palette, uPrimary, 0.13) * (0.055 + 0.055 * body);
            vec3 fallback = palette * (0.48 + 0.26 * center.y);
            vec3 cover = texture2D(uCover, center).rgb;
            vec3 led = mix(fallback, cover * 0.86 + palette * 0.09, uHasCover);
            vec3 tint = mix(vec3(1.0, 0.61, 0.30), vec3(0.18, 0.94, 0.91), sweep);
            vec3 color = ambient + led * (0.53 + 0.10 * kick) * dotMask
                       + (led * 0.075 + tint * (0.12 * bass)) * halo;
            gl_FragColor = vec4(min(color, vec3(0.84)) * edge, 1.0);
        }
    """
}
