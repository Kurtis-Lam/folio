package com.folio

import android.graphics.Bitmap
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI

internal object CompositorShader {
    const val VERTEX = """
attribute vec2 aPosition;
varying vec2 vUv;
void main() {
    vUv = vec2((aPosition.x + 1.0) * 0.5, (1.0 - aPosition.y) * 0.5);
    gl_Position = vec4(aPosition, 0.0, 1.0);
}
"""

    const val EXTERNAL_HEADER = "#extension GL_OES_EGL_image_external : require\n#define SOURCE_SAMPLER samplerExternalOES\n"
    const val TEXTURE_HEADER = "#define SOURCE_SAMPLER sampler2D\n"

    const val FRAGMENT = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vUv;
uniform SOURCE_SAMPLER uTex;
uniform sampler2D uPrev;
uniform sampler2D uOverlay;
uniform mat4 uTexMatrix;
uniform vec2 uCanvas;
uniform vec2 uSource;
uniform float uZoom;
uniform float uRotation;
uniform float uFill;
uniform vec2 uOffset;
uniform int uTurns;
uniform vec2 uFlip;
uniform vec4 uCrop;
uniform vec4 uBgColor;
uniform float uBlurBg;
uniform mat4 uLookMatrix;
uniform vec4 uLookOffset;
uniform float uBrightness;
uniform float uContrast;
uniform float uSaturation;
uniform float uExposure;
uniform float uWarmth;
uniform float uTint;
uniform float uHighlights;
uniform float uShadows;
uniform float uFade;
uniform float uSharpen;
uniform float uVignette;
uniform float uGrain;
uniform float uHue;
uniform vec3 uKeyColor;
uniform vec3 uKey;
uniform int uMask;
uniform vec2 uMaskShape;
uniform float uOpacity;
uniform int uEffect;
uniform float uStrength;
uniform float uTime;
uniform int uTransition;
uniform float uProgress;
uniform float uHasOverlay;

float rand(vec2 p) {
    return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453);
}

float luma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

vec2 rotate2(vec2 p, float a) {
    float s = sin(a);
    float c = cos(a);
    return vec2(c * p.x - s * p.y, s * p.x + c * p.y);
}

vec2 sourceCoord(vec2 s) {
    if (uFlip.x > 0.5) s.x = 1.0 - s.x;
    if (uFlip.y > 0.5) s.y = 1.0 - s.y;
    vec2 c = s;
    if (uTurns == 1) c = vec2(s.y, 1.0 - s.x);
    if (uTurns == 2) c = vec2(1.0 - s.x, 1.0 - s.y);
    if (uTurns == 3) c = vec2(1.0 - s.y, s.x);
    return uCrop.xy + c * (uCrop.zw - uCrop.xy);
}

vec3 sampleSource(vec2 c) {
    return texture2D(uTex, (uTexMatrix * vec4(c.x, 1.0 - c.y, 0.0, 1.0)).xy).rgb;
}

vec2 placed(vec2 uv) {
    vec2 pos = (uv - 0.5) * uCanvas - uOffset * uCanvas;
    pos = rotate2(pos, -uRotation);
    float fit = uFill > 0.5 ? max(uCanvas.x / uSource.x, uCanvas.y / uSource.y) : min(uCanvas.x / uSource.x, uCanvas.y / uSource.y);
    return pos / (uSource * fit * uZoom) + 0.5;
}

float inside(vec2 s) {
    vec2 px = 1.5 / uCanvas;
    vec2 a = smoothstep(-px, vec2(0.0), s);
    vec2 b = 1.0 - smoothstep(vec2(1.0), vec2(1.0) + px, s);
    return a.x * a.y * b.x * b.y;
}

vec3 rawAt(vec2 uv) {
    vec2 s = clamp(placed(uv), 0.0, 1.0);
    return sampleSource(sourceCoord(s));
}

vec3 foreground(vec2 s) {
    vec2 c = sourceCoord(clamp(s, 0.0, 1.0));
    vec3 color = sampleSource(c);
    if (uSharpen > 0.0) {
        vec2 d = 1.2 / uCanvas;
        vec3 around = sampleSource(c + vec2(d.x, 0.0)) + sampleSource(c - vec2(d.x, 0.0))
            + sampleSource(c + vec2(0.0, d.y)) + sampleSource(c - vec2(0.0, d.y));
        color = color * (1.0 + 4.0 * uSharpen) - around * uSharpen;
    }
    return clamp(color, 0.0, 1.0);
}

vec3 grade(vec3 c) {
    c *= pow(2.0, uExposure * 1.5);
    c += uBrightness * 0.35;
    c = (c - 0.5) * (1.0 + uContrast) + 0.5;
    float l = luma(c);
    c += uHighlights * 0.35 * smoothstep(0.4, 1.0, l);
    c += uShadows * 0.35 * (1.0 - smoothstep(0.0, 0.6, l));
    c = mix(vec3(luma(c)), c, 1.0 + uSaturation);
    c.r += uWarmth * 0.1;
    c.b -= uWarmth * 0.1;
    c.g -= uTint * 0.08;
    c.rb += uTint * 0.04;
    if (uHue != 0.0) {
        float a = uHue * 3.14159265;
        vec3 k = vec3(0.57735);
        c = c * cos(a) + cross(k, c) * sin(a) + k * dot(k, c) * (1.0 - cos(a));
    }
    c = mix(c, c * 0.72 + 0.2, uFade);
    c = (uLookMatrix * vec4(c, 1.0)).rgb + uLookOffset.rgb;
    return clamp(c, 0.0, 1.0);
}

vec3 background(vec2 uv) {
    if (uBlurBg < 0.5) return uBgColor.rgb;
    float cover = max(uCanvas.x / uSource.x, uCanvas.y / uSource.y) * 1.12;
    vec2 s = (uv - 0.5) * uCanvas / (uSource * cover) + 0.5;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 16; i++) {
        float a = float(i) * 2.39996;
        float r = sqrt((float(i) + 0.5) / 16.0) * 0.07;
        sum += sampleSource(sourceCoord(clamp(s + vec2(cos(a), sin(a)) * r, 0.0, 1.0)));
    }
    return grade(sum / 16.0) * 0.72;
}

float maskAlpha(vec2 uv) {
    if (uMask == 0) return 1.0;
    float aspect = uCanvas.x / uCanvas.y;
    vec2 p = (uv - 0.5) * vec2(aspect, 1.0) / min(aspect, 1.0);
    float size = uMaskShape.x;
    float feather = uMaskShape.y * 0.25 + 0.002;
    float d = 0.0;
    if (uMask == 1) d = length(p) - size * 0.5;
    if (uMask == 2) d = max(abs(p.x), abs(p.y)) - size * 0.5;
    if (uMask == 3) d = uv.x - size;
    if (uMask == 4) d = abs(uv.y - 0.5) - size * 0.35;
    if (uMask == 5) {
        vec2 q = vec2(abs(p.x), -p.y) / (size * 0.62);
        q.y += 0.45;
        float h = q.y + q.x > 1.0 ? length(q - vec2(0.25, 0.75)) - 0.3536
            : min(length(q - vec2(0.0, 1.0)), length(q - 0.5 * max(q.x + q.y, 0.0))) * sign(q.x - q.y);
        d = h * size * 0.62;
    }
    if (uMask == 6) {
        float a = atan(p.x, -p.y);
        float wave = abs(fract(a / 6.2831853 * 5.0) - 0.5) * 2.0;
        d = length(p) - size * (0.26 + 0.3 * wave * wave);
    }
    return 1.0 - smoothstep(-feather, feather, d);
}

vec3 compose(vec2 uv) {
    vec3 bg = background(uv);
    vec2 s = placed(uv);
    float a = inside(s);
    if (a <= 0.0) return bg;
    vec3 fg = foreground(s);
    if (uKey.x > 0.5) {
        vec2 fc = vec2(fg.b - luma(fg), fg.r - luma(fg));
        vec2 kc = vec2(uKeyColor.b - luma(uKeyColor), uKeyColor.r - luma(uKeyColor));
        float dist = length(fc - kc);
        a *= smoothstep(uKey.y * 0.6, uKey.y * 0.6 + uKey.z * 0.4 + 0.001, dist);
    }
    a *= maskAlpha(uv) * uOpacity;
    return mix(bg, grade(fg), a);
}

vec2 warp(vec2 uv) {
    float t = uTime;
    float k = uStrength;
    if (uEffect == 1) {
        uv = (uv - 0.5) * (1.0 - 0.05 * k) + 0.5;
        uv += vec2(sin(t * 41.0) + sin(t * 23.0), cos(t * 37.0) + sin(t * 17.0)) * 0.012 * k;
    } else if (uEffect == 2) {
        float line = floor(uv.y * 24.0);
        float beat = floor(t * 9.0);
        if (rand(vec2(line, beat)) > 0.78) uv.x += (rand(vec2(beat, line)) - 0.5) * 0.16 * k;
    } else if (uEffect == 4) {
        float z = 1.0 + 0.16 * k * pow(abs(sin(t * 3.14159265 * 1.6)), 3.0);
        uv = (uv - 0.5) / z + 0.5;
    } else if (uEffect == 8) {
        float n = mix(140.0, 18.0, k);
        vec2 cells = vec2(n, n * uCanvas.y / uCanvas.x);
        uv = (floor(uv * cells) + 0.5) / cells;
    } else if (uEffect == 9) {
        uv.x += sin(uv.y * 260.0 + t * 22.0) * 0.0022 * k + (rand(vec2(floor(uv.y * 90.0), floor(t * 20.0))) - 0.5) * 0.004 * k;
    } else if (uEffect == 11) {
        if (uv.x > 0.5) uv.x = 1.0 - uv.x;
    } else if (uEffect == 12) {
        vec2 p = (uv - 0.5) * vec2(uCanvas.x / uCanvas.y, 1.0);
        float r = length(p);
        float seg = 6.2831853 / 8.0;
        float a = abs(mod(atan(p.y, p.x) + t * 0.25, seg) - seg * 0.5);
        uv = vec2(cos(a), sin(a)) * r / vec2(uCanvas.x / uCanvas.y, 1.0) + 0.5;
    }
    return uv;
}

float particles(vec2 uv, float speed, float scale, float drift, float stretch) {
    vec2 p = uv * vec2(uCanvas.x / uCanvas.y, 1.0) * scale;
    p.y -= uTime * speed * scale;
    p.x += sin(uTime + p.y * 0.7) * drift;
    vec2 cell = floor(p);
    vec2 f = fract(p) - 0.5;
    f.x -= (rand(cell) - 0.5) * 0.6;
    f.y -= (rand(cell + 7.3) - 0.5) * 0.6;
    f.y /= stretch;
    float size = 0.04 + rand(cell + 3.1) * 0.08;
    return (1.0 - smoothstep(size * 0.5, size, length(f))) * step(0.45, rand(cell + 11.7));
}

vec3 scene(vec2 uv) {
    float t = uTime;
    float k = uStrength;
    vec2 w = warp(uv);
    vec3 c = compose(w);
    if (uEffect == 2 || uEffect == 3 || uEffect == 9) {
        float off = (uEffect == 3 ? 0.012 : 0.007) * k;
        if (uEffect == 2) off *= step(0.5, rand(vec2(floor(t * 9.0), 3.0))) * 2.0;
        c.r = mix(c.r, grade(rawAt(w + vec2(off, 0.0))).r, inside(placed(w + vec2(off, 0.0))));
        c.b = mix(c.b, grade(rawAt(w - vec2(off, 0.0))).b, inside(placed(w - vec2(off, 0.0))));
    }
    if (uEffect == 7) {
        vec3 sum = c;
        for (int i = 0; i < 12; i++) {
            float a = float(i) * 2.39996;
            float r = sqrt((float(i) + 0.5) / 12.0) * 0.022 * k;
            sum += grade(rawAt(w + vec2(cos(a), sin(a) * uCanvas.x / uCanvas.y) * r));
        }
        c = sum / 13.0;
    }
    if (uEffect == 13 || uEffect == 14) {
        vec2 d = 1.6 / uCanvas;
        float gx = luma(rawAt(w + vec2(d.x, 0.0))) - luma(rawAt(w - vec2(d.x, 0.0)));
        float gy = luma(rawAt(w + vec2(0.0, d.y))) - luma(rawAt(w - vec2(0.0, d.y)));
        float edge = clamp(length(vec2(gx, gy)) * 4.0, 0.0, 1.0);
        if (uEffect == 13) c = mix(c, vec3(1.0 - edge * 1.4), k);
        else c = mix(c, (floor(c * 5.0 + 0.5) / 5.0) * (1.0 - edge * 0.8), k);
    }
    if (uEffect == 5) c += vec3(k * max(0.0, 1.0 - fract(t * 1.5) * 4.0));
    if (uEffect == 6 && fract(t * 7.0) > 0.5) c *= 1.0 - 0.85 * k;
    if (uEffect == 9) {
        c *= 1.0 - 0.18 * k * step(0.5, fract(uv.y * 220.0));
        c += (rand(uv * uCanvas + fract(t) * 91.0) - 0.5) * 0.14 * k;
    }
    if (uEffect == 10) {
        vec3 sepia = vec3(luma(c)) * vec3(1.12, 0.98, 0.78);
        c = mix(c, sepia, k);
        c *= 1.0 - 0.18 * k * rand(vec2(floor(t * 14.0), 1.0));
        float x = rand(vec2(floor(t * 11.0), 5.0));
        c += k * 0.45 * (1.0 - smoothstep(0.0, 0.0025, abs(uv.x - x))) * step(0.4, rand(vec2(floor(t * 11.0), 9.0)));
        c -= k * 0.7 * step(0.9965, rand(floor(uv * uCanvas / 4.0) + floor(t * 14.0)));
        c *= 1.0 - k * 0.6 * smoothstep(0.35, 0.8, length(uv - 0.5));
    }
    if (uEffect == 15) c = mix(c, 1.0 - c, k);
    if (uEffect == 16) {
        vec2 center = vec2(0.5 + 0.55 * sin(t * 0.8), 0.2 + 0.2 * cos(t * 1.1));
        c += vec3(1.0, 0.45, 0.12) * k * 0.8 * exp(-4.0 * dot(uv - center, uv - center));
    }
    if (uEffect == 17) {
        float snow = particles(uv, 0.12, 9.0, 0.3, 1.0) + particles(uv, 0.2, 15.0, 0.25, 1.0) + particles(uv, 0.3, 24.0, 0.2, 1.0);
        c = mix(c, vec3(1.0), clamp(snow, 0.0, 1.0) * k);
    }
    if (uEffect == 18) {
        vec2 seed = floor(uv * vec2(uCanvas.x / uCanvas.y, 1.0) * 11.0 - vec2(0.0, t * 2.4));
        vec3 paper = 0.55 + 0.45 * cos(6.2831853 * (rand(seed + 2.0) + vec3(0.0, 0.33, 0.67)));
        c = mix(c, paper, clamp(particles(uv, 0.22, 11.0, 0.45, 1.7), 0.0, 1.0) * k);
    }
    if (uEffect == 19) {
        vec2 slant = uv + vec2(uv.y * 0.12, 0.0);
        float rain = particles(slant, 1.1, 14.0, 0.0, 6.0) + particles(slant, 1.5, 22.0, 0.0, 6.0);
        c = mix(c * (1.0 - 0.15 * k), vec3(0.8, 0.86, 0.95), clamp(rain, 0.0, 1.0) * k * 0.7);
    }
    return clamp(c, 0.0, 1.0);
}

void main() {
    vec2 uv = vUv;
    vec2 cur = uv;
    vec2 old = uv;
    float mixNew = 1.0;
    vec3 flash = vec3(0.0);
    float flashAmount = 0.0;
    float p = uProgress;
    float aspect = uCanvas.x / uCanvas.y;
    if (uTransition == 1) mixNew = p;
    else if (uTransition == 2 || uTransition == 3) {
        mixNew = step(0.5, p);
        flash = uTransition == 3 ? vec3(1.0) : vec3(0.0);
        flashAmount = 1.0 - abs(p - 0.5) * 2.0;
    } else if (uTransition == 4) {
        mixNew = step(1.0 - p, uv.x);
        old = uv + vec2(p, 0.0);
        cur = uv - vec2(1.0 - p, 0.0);
    } else if (uTransition == 5) {
        mixNew = step(uv.x, p);
        old = uv - vec2(p, 0.0);
        cur = uv + vec2(1.0 - p, 0.0);
    } else if (uTransition == 6) {
        mixNew = step(1.0 - p, uv.y);
        old = uv + vec2(0.0, p);
        cur = uv - vec2(0.0, 1.0 - p);
    } else if (uTransition == 7) {
        mixNew = step(uv.y, p);
        old = uv - vec2(0.0, p);
        cur = uv + vec2(0.0, 1.0 - p);
    } else if (uTransition == 8) {
        mixNew = 1.0 - smoothstep(p * 1.1 - 0.08, p * 1.1, uv.x);
    } else if (uTransition == 9) {
        float radius = p * (length(vec2(aspect, 1.0)) * 0.5 + 0.03);
        mixNew = 1.0 - smoothstep(radius - 0.02, radius, length((uv - 0.5) * vec2(aspect, 1.0)));
    } else if (uTransition == 10) {
        old = (uv - 0.5) / (1.0 + p) + 0.5;
        cur = (uv - 0.5) / (2.0 - p) + 0.5;
        mixNew = smoothstep(0.1, 0.9, p);
    } else if (uTransition == 11) {
        vec2 q = (uv - 0.5) * vec2(aspect, 1.0);
        cur = rotate2(q, (1.0 - p) * 3.14159265) / max(p, 0.001) / vec2(aspect, 1.0) + 0.5;
        mixNew = inside(cur) * smoothstep(0.0, 0.3, p);
    } else if (uTransition == 12) {
        mixNew = smoothstep(0.2, 0.8, p);
    } else if (uTransition == 13) {
        float amount = sin(p * 3.14159265);
        float line = floor(uv.y * 30.0);
        float shift = (rand(vec2(line, floor(p * 12.0))) - 0.5) * 0.3 * amount;
        cur.x += shift;
        old.x += shift;
        mixNew = step(rand(vec2(line, 2.0)), p * 1.4 - 0.2);
    }
    vec3 color = scene(cur);
    if (uTransition != 0 && mixNew < 1.0) {
        vec3 before = texture2D(uPrev, clamp(old, 0.0, 1.0)).rgb;
        if (uTransition == 12) {
            vec3 sum = vec3(0.0);
            float spread = sin(p * 3.14159265) * 0.05;
            for (int i = 0; i < 12; i++) {
                float a = float(i) * 2.39996;
                float r = sqrt((float(i) + 0.5) / 12.0) * spread;
                sum += texture2D(uPrev, clamp(uv + vec2(cos(a), sin(a) * aspect) * r, 0.0, 1.0)).rgb;
            }
            before = sum / 12.0;
        }
        color = mix(before, color, clamp(mixNew, 0.0, 1.0));
    }
    color = mix(color, flash, flashAmount);
    color *= 1.0 - uVignette * smoothstep(0.3, 0.85, length(uv - 0.5));
    color += (rand(uv * uCanvas + fract(uTime) * 57.0) - 0.5) * uGrain * 0.25;
    if (uHasOverlay > 0.5) {
        vec4 top = texture2D(uOverlay, uv);
        color = color * (1.0 - top.a) + top.rgb;
    }
    gl_FragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
"""
}

internal object TexMatrix {
    val identity = floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f)
    val bitmap = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 1f, 0f, 1f)
}

internal class FrameInput(
    val texture: Int,
    val external: Boolean,
    val matrix: FloatArray,
    val sourceWidth: Int,
    val sourceHeight: Int
)

internal class FrameCompositor(private val external: Boolean) {
    private val program = link(
        CompositorShader.VERTEX,
        (if (external) CompositorShader.EXTERNAL_HEADER else CompositorShader.TEXTURE_HEADER) + CompositorShader.FRAGMENT
    )
    private val locations = HashMap<String, Int>()
    private val quad: FloatBuffer = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        position(0)
    }

    private fun location(name: String) = locations.getOrPut(name) { GLES20.glGetUniformLocation(program, name) }

    private fun set(name: String, value: Float) = GLES20.glUniform1f(location(name), value)

    fun draw(
        input: FrameInput,
        clip: VideoClip,
        project: VideoProject,
        localMs: Long,
        canvasWidth: Int,
        canvasHeight: Int,
        previousTexture: Int,
        overlayTexture: Int
    ) {
        GLES20.glUseProgram(program)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        val position = GLES20.glGetAttribLocation(program, "aPosition")
        GLES20.glEnableVertexAttribArray(position)
        GLES20.glVertexAttribPointer(position, 2, GLES20.GL_FLOAT, false, 0, quad)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        val target = if (input.external) GLES11Ext.GL_TEXTURE_EXTERNAL_OES else GLES20.GL_TEXTURE_2D
        GLES20.glBindTexture(target, input.texture)
        GLES20.glUniform1i(location("uTex"), 0)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, previousTexture)
        GLES20.glUniform1i(location("uPrev"), 1)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexture)
        GLES20.glUniform1i(location("uOverlay"), 2)
        GLES20.glUniformMatrix4fv(location("uTexMatrix"), 1, false, input.matrix, 0)

        val frame = clip.frame
        val cropW = input.sourceWidth * (frame.cropRight - frame.cropLeft)
        val cropH = input.sourceHeight * (frame.cropBottom - frame.cropTop)
        val turned = frame.quarterTurns % 2 != 0
        val progress = (localMs.toFloat() / clip.durationMs).coerceIn(0f, 1f)
        val animatedZoom = if (clip.zoomAnimation >= 0f) 1f + clip.zoomAnimation * 0.3f * progress
        else 1f - clip.zoomAnimation * 0.3f * (1f - progress)

        GLES20.glUniform2f(location("uCanvas"), canvasWidth.toFloat(), canvasHeight.toFloat())
        GLES20.glUniform2f(location("uSource"), if (turned) cropH else cropW, if (turned) cropW else cropH)
        set("uZoom", (frame.zoom * animatedZoom).coerceIn(0.1f, 8f))
        set("uRotation", (frame.rotation * PI / 180.0).toFloat())
        set("uFill", if (frame.fill) 1f else 0f)
        GLES20.glUniform2f(location("uOffset"), frame.offsetX, frame.offsetY)
        GLES20.glUniform1i(location("uTurns"), ((frame.quarterTurns % 4) + 4) % 4)
        GLES20.glUniform2f(location("uFlip"), if (frame.mirror) 1f else 0f, if (frame.flip) 1f else 0f)
        GLES20.glUniform4f(location("uCrop"), frame.cropLeft, frame.cropTop, frame.cropRight, frame.cropBottom)
        uniformColor("uBgColor", project.backgroundColor)
        set("uBlurBg", if (project.blurBackground) 1f else 0f)

        val look = clip.look.matrix(clip.lookStrength)
        val matrix = FloatArray(16)
        for (row in 0 until 3) for (col in 0 until 3) matrix[col * 4 + row] = look[row * 5 + col]
        matrix[15] = 1f
        GLES20.glUniformMatrix4fv(location("uLookMatrix"), 1, false, matrix, 0)
        GLES20.glUniform4f(location("uLookOffset"), look[4] / 255f, look[9] / 255f, look[14] / 255f, 0f)

        val color = clip.color
        set("uBrightness", color.brightness)
        set("uContrast", color.contrast)
        set("uSaturation", color.saturation)
        set("uExposure", color.exposure)
        set("uWarmth", color.warmth)
        set("uTint", color.tint)
        set("uHighlights", color.highlights)
        set("uShadows", color.shadows)
        set("uFade", color.fade)
        set("uSharpen", color.sharpen)
        set("uVignette", color.vignette)
        set("uGrain", color.grain)
        set("uHue", color.hue)

        val key = clip.chroma
        GLES20.glUniform3f(
            location("uKeyColor"),
            (key.color shr 16 and 0xFF) / 255f,
            (key.color shr 8 and 0xFF) / 255f,
            (key.color and 0xFF) / 255f
        )
        GLES20.glUniform3f(location("uKey"), if (key.enabled) 1f else 0f, key.similarity, key.smoothness)
        GLES20.glUniform1i(location("uMask"), clip.mask.code)
        GLES20.glUniform2f(location("uMaskShape"), clip.maskSize, clip.maskFeather)
        set("uOpacity", clip.opacity)
        GLES20.glUniform1i(location("uEffect"), clip.effect.code)
        set("uStrength", clip.effectStrength)
        set("uTime", localMs / 1000f)

        val transitionMs = clip.transitionMs.coerceAtMost(clip.durationMs).coerceAtLeast(1L)
        val transitioning = previousTexture != 0 && clip.transition != VideoTransition.NONE && localMs < transitionMs
        GLES20.glUniform1i(location("uTransition"), if (transitioning) clip.transition.code else 0)
        set("uProgress", if (transitioning) (localMs.toFloat() / transitionMs).coerceIn(0f, 1f) else 1f)
        set("uHasOverlay", if (overlayTexture != 0) 1f else 0f)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(position)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
    }

    private fun uniformColor(name: String, color: Int) = GLES20.glUniform4f(
        location(name),
        (color shr 16 and 0xFF) / 255f,
        (color shr 8 and 0xFF) / 255f,
        (color and 0xFF) / 255f,
        1f
    )

    fun release() = GLES20.glDeleteProgram(program)

    companion object {
        private fun compile(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            check(status[0] != 0) { "Shader error: " + GLES20.glGetShaderInfoLog(shader) }
            return shader
        }

        private fun link(vertex: String, fragment: String): Int {
            val vs = compile(GLES20.GL_VERTEX_SHADER, vertex)
            val fs = compile(GLES20.GL_FRAGMENT_SHADER, fragment)
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vs)
            GLES20.glAttachShader(program, fs)
            GLES20.glLinkProgram(program)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            check(status[0] != 0) { "Program error: " + GLES20.glGetProgramInfoLog(program) }
            return program
        }

        fun newTexture(): Int {
            val id = IntArray(1)
            GLES20.glGenTextures(1, id, 0)
            configure(GLES20.GL_TEXTURE_2D, id[0])
            return id[0]
        }

        fun newExternalTexture(): Int {
            val id = IntArray(1)
            GLES20.glGenTextures(1, id, 0)
            configure(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, id[0])
            return id[0]
        }

        private fun configure(target: Int, id: Int) {
            GLES20.glBindTexture(target, id)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(target, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        }

        fun upload(texture: Int, bitmap: Bitmap) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        }

        fun delete(vararg textures: Int) {
            val ids = textures.filter { it != 0 }.toIntArray()
            if (ids.isNotEmpty()) GLES20.glDeleteTextures(ids.size, ids, 0)
        }
    }
}
