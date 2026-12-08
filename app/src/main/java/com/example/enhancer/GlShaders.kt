package com.example.enhancer

object GlShaders {

    const val VERTEX_SHADER = """
        attribute vec4 aPosition;
        attribute vec2 aTexCoord;
        varying vec2 vTexCoord;
        void main() {
            gl_Position = aPosition;
            vTexCoord = aTexCoord;
        }
    """

    // =========================================================================
    // Route A: Anime4K Real-Time GLSL Shader Pipeline (Lines, Anti-Ringing, Deblock)
    // =========================================================================

    const val FRAGMENT_LUMA = """
        precision highp float;
        uniform sampler2D uTexture;
        varying vec2 vTexCoord;
        void main() {
            vec4 c = texture2D(uTexture, vTexCoord);
            float luma = dot(c.rgb, vec3(0.2126, 0.7152, 0.0722));
            gl_FragColor = vec4(c.rgb, luma);
        }
    """

    // Stage C: Fast edge-preserving bilateral deblocking / JPEG artifact suppression
    const val FRAGMENT_ANIME4K_DENOISE_C = """
        precision highp float;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform float uSigma;
        varying vec2 vTexCoord;
        void main() {
            vec4 center = texture2D(uTexture, vTexCoord);
            vec3 sum = vec3(0.0);
            float wSum = 0.0;
            float inv2Sig = 1.0 / max(2.0 * uSigma * uSigma, 0.0002);
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    vec3 s = texture2D(uTexture, vTexCoord + vec2(float(dx), float(dy)) * uTexelSize).rgb;
                    vec3 d = s - center.rgb;
                    float rangeW = exp(-dot(d, d) * inv2Sig);
                    float spatialW = (dx == 0 && dy == 0) ? 1.0 : ((dx == 0 || dy == 0) ? 0.65 : 0.45);
                    float w = rangeW * spatialW;
                    sum += s * w;
                    wSum += w;
                }
            }
            vec3 outRgb = sum / max(wSum, 0.0001);
            float outLuma = dot(outRgb, vec3(0.2126, 0.7152, 0.0722));
            gl_FragColor = vec4(outRgb, outLuma);
        }
    """

    // Stage A / B: Directional push-pull gradient line reconstruction
    // uSoftBias: 0.0 for Stage A (crisp lines), 0.35 for Stage B (soft anti-ringing)
    const val FRAGMENT_ANIME4K_RESTORE = """
        precision highp float;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform float uStrength;
        uniform float uSoftBias;
        varying vec2 vTexCoord;

        vec4 getLargest(vec4 cc, vec4 lightest, vec4 a, vec4 b, vec4 c) {
            vec4 newColor = cc * (1.0 - uStrength) + ((a + b + c) / 3.0) * uStrength;
            return (newColor.a > lightest.a) ? newColor : lightest;
        }

        vec4 getSmallest(vec4 cc, vec4 darkest, vec4 a, vec4 b, vec4 c) {
            vec4 newColor = cc * (1.0 - uStrength) + ((a + b + c) / 3.0) * uStrength;
            return (newColor.a < darkest.a) ? newColor : darkest;
        }

        void main() {
            vec2 d = uTexelSize;
            vec4 mc = texture2D(uTexture, vTexCoord);
            vec4 tl = texture2D(uTexture, vTexCoord + vec2(-d.x, -d.y));
            vec4 tc = texture2D(uTexture, vTexCoord + vec2(0.0, -d.y));
            vec4 tr = texture2D(uTexture, vTexCoord + vec2(d.x, -d.y));
            vec4 ml = texture2D(uTexture, vTexCoord + vec2(-d.x, 0.0));
            vec4 mr = texture2D(uTexture, vTexCoord + vec2(d.x, 0.0));
            vec4 bl = texture2D(uTexture, vTexCoord + vec2(-d.x, d.y));
            vec4 bc = texture2D(uTexture, vTexCoord + vec2(0.0, d.y));
            vec4 br = texture2D(uTexture, vTexCoord + vec2(d.x, d.y));

            vec4 lightest = mc;
            vec4 darkest = mc;

            float maxDark = max(max(bl.a, bc.a), br.a);
            float minLight = min(min(tl.a, tc.a), tr.a);
            if (minLight > mc.a && minLight > maxDark) {
                lightest = getLargest(mc, lightest, tl, tc, tr);
            } else {
                maxDark = max(max(tl.a, tc.a), tr.a);
                minLight = min(min(bl.a, bc.a), br.a);
                if (minLight > mc.a && minLight > maxDark) {
                    lightest = getLargest(mc, lightest, bl, bc, br);
                }
            }

            float minD = min(min(tl.a, tc.a), tr.a);
            float maxL = max(max(bl.a, bc.a), br.a);
            if (maxL < mc.a && maxL < minD) {
                darkest = getSmallest(mc, darkest, bl, bc, br);
            } else {
                minD = min(min(bl.a, bc.a), br.a);
                maxL = max(max(tl.a, tc.a), tr.a);
                if (maxL < mc.a && maxL < minD) {
                    darkest = getSmallest(mc, darkest, tl, tc, tr);
                }
            }

            float gx = (tr.a + 2.0 * mr.a + br.a) - (tl.a + 2.0 * ml.a + bl.a);
            float gy = (bl.a + 2.0 * bc.a + br.a) - (tl.a + 2.0 * tc.a + tr.a);
            float grad = clamp(length(vec2(gx, gy)) * 1.45, 0.0, 1.0);

            vec4 pushed = (mc.a - darkest.a) < (lightest.a - mc.a) ? darkest : lightest;
            vec3 softAvg = (tc.rgb + bc.rgb + ml.rgb + mr.rgb) * 0.25;
            vec3 blendedTarget = mix(pushed.rgb, softAvg, uSoftBias * 0.45);
            vec3 outRgb = mix(mc.rgb, blendedTarget, grad * uStrength);
            float outLuma = dot(outRgb, vec3(0.2126, 0.7152, 0.0722));
            gl_FragColor = vec4(outRgb, outLuma);
        }
    """

    // Anime4K optional toggle: 细化线条 (Line Thinning)
    const val FRAGMENT_ANIME4K_THIN = """
        precision highp float;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform float uThinStrength;
        varying vec2 vTexCoord;
        void main() {
            vec2 d = uTexelSize;
            vec4 c = texture2D(uTexture, vTexCoord);
            vec4 n = texture2D(uTexture, vTexCoord + vec2(0.0, -d.y));
            vec4 s = texture2D(uTexture, vTexCoord + vec2(0.0, d.y));
            vec4 w = texture2D(uTexture, vTexCoord + vec2(-d.x, 0.0));
            vec4 e = texture2D(uTexture, vTexCoord + vec2(d.x, 0.0));

            vec4 lightest = c;
            if (n.a > lightest.a) lightest = n;
            if (s.a > lightest.a) lightest = s;
            if (w.a > lightest.a) lightest = w;
            if (e.a > lightest.a) lightest = e;

            float delta = max(0.0, lightest.a - c.a);
            float blend = clamp(delta * uThinStrength * 1.35, 0.0, 0.72);
            vec3 outRgb = mix(c.rgb, lightest.rgb, blend);
            float outLuma = dot(outRgb, vec3(0.2126, 0.7152, 0.0722));
            gl_FragColor = vec4(outRgb, outLuma);
        }
    """

    // Anime4K optional toggle: 线条加黑 (Darken Ink Lines)
    const val FRAGMENT_ANIME4K_DARKEN = """
        precision highp float;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform float uDarkenStrength;
        varying vec2 vTexCoord;
        void main() {
            vec2 d = uTexelSize;
            vec4 c = texture2D(uTexture, vTexCoord);
            float n = texture2D(uTexture, vTexCoord + vec2(0.0, -d.y)).a;
            float s = texture2D(uTexture, vTexCoord + vec2(0.0, d.y)).a;
            float w = texture2D(uTexture, vTexCoord + vec2(-d.x, 0.0)).a;
            float e = texture2D(uTexture, vTexCoord + vec2(d.x, 0.0)).a;
            float avgLuma = (n + s + w + e) * 0.25;
            float inkDepth = max(0.0, avgLuma - c.a);
            float scale = clamp(1.0 - inkDepth * uDarkenStrength * 2.2, 0.35, 1.0);
            vec3 outRgb = c.rgb * scale;
            float outLuma = dot(outRgb, vec3(0.2126, 0.7152, 0.0722));
            gl_FragColor = vec4(outRgb, outLuma);
        }
    """

    // Anime4K Edge-Directed Upscale + Anti-Ringing Sharpen
    const val FRAGMENT_ANIME4K_UPSCALE = """
        precision highp float;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform float uSharpness;
        varying vec2 vTexCoord;

        void main() {
            vec2 d = uTexelSize;
            vec3 c = texture2D(uTexture, vTexCoord).rgb;
            vec3 n = texture2D(uTexture, vTexCoord + vec2(0.0, -d.y)).rgb;
            vec3 s = texture2D(uTexture, vTexCoord + vec2(0.0, d.y)).rgb;
            vec3 w = texture2D(uTexture, vTexCoord + vec2(-d.x, 0.0)).rgb;
            vec3 e = texture2D(uTexture, vTexCoord + vec2(d.x, 0.0)).rgb;
            vec3 nw = texture2D(uTexture, vTexCoord + vec2(-d.x, -d.y)).rgb;
            vec3 ne = texture2D(uTexture, vTexCoord + vec2(d.x, -d.y)).rgb;
            vec3 sw = texture2D(uTexture, vTexCoord + vec2(-d.x, d.y)).rgb;
            vec3 se = texture2D(uTexture, vTexCoord + vec2(d.x, d.y)).rgb;

            float diag1 = length(nw - se);
            float diag2 = length(ne - sw);
            float card1 = length(n - s);
            float card2 = length(w - e);

            vec3 blur = (n + s + w + e) * 0.15 + (nw + ne + sw + se) * 0.05 + c * 0.20;
            vec3 detail = c - blur;

            vec3 minC = min(min(min(n, s), min(w, e)), c);
            vec3 maxC = max(max(max(n, s), max(w, e)), c);

            float dirBias = clamp(abs(diag1 - diag2) + abs(card1 - card2), 0.0, 1.0);
            vec3 sharpened = c + detail * (uSharpness * (0.75 + 0.5 * dirBias));
            vec3 clamped = clamp(sharpened, minC - vec3(0.02), maxC + vec3(0.02));
            float outLuma = dot(clamped, vec3(0.2126, 0.7152, 0.0722));
            gl_FragColor = vec4(clamp(clamped, 0.0, 1.0), outLuma);
        }
    """

    const val FRAGMENT_FINALIZE_ALPHA = """
        precision highp float;
        uniform sampler2D uTexture;
        varying vec2 vTexCoord;
        void main() {
            vec3 c = texture2D(uTexture, vTexCoord).rgb;
            gl_FragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
        }
    """

    // =========================================================================
    // Route B: Waifu2x Multi-Layer RGBA-Packed CNN Shaders (Conv3x3 + LeakyReLU(0.1) + PixelShuffle 2x)
    // Feature value encoding in GL_RGBA UNSIGNED_BYTE: encoded = clamp(val * 0.25 + 0.5, 0.0, 1.0)
    // Decoding: val = (encoded - 0.5) * 4.0  (covers dynamic range [-2.0, +2.0])
    // =========================================================================

    const val FRAGMENT_W2X_LAYER0_RGB_TO_RGBA = """
        precision highp float;
        uniform sampler2D uTexture;
        uniform vec2 uTexelSize;
        uniform vec4 uKR[9];
        uniform vec4 uKG[9];
        uniform vec4 uKB[9];
        uniform vec4 uBias;
        varying vec2 vTexCoord;

        void main() {
            vec4 acc = uBias;
            int idx = 0;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    vec3 s = texture2D(uTexture, vTexCoord + vec2(float(dx), float(dy)) * uTexelSize).rgb;
                    acc += uKR[idx] * s.r + uKG[idx] * s.g + uKB[idx] * s.b;
                    idx++;
                }
            }
            vec4 act = max(acc, acc * 0.1);
            gl_FragColor = clamp(act * 0.25 + 0.5, 0.0, 1.0);
        }
    """

    const val FRAGMENT_W2X_CONV_8TO4 = """
        precision highp float;
        uniform sampler2D uTexG0;
        uniform sampler2D uTexG1;
        uniform vec2 uTexelSize;
        uniform mat4 uM0[9];
        uniform mat4 uM1[9];
        uniform vec4 uBias;
        uniform float uApplyLeaky;
        varying vec2 vTexCoord;

        void main() {
            vec4 acc = uBias;
            int idx = 0;
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    vec2 uv = vTexCoord + vec2(float(dx), float(dy)) * uTexelSize;
                    vec4 f0 = (texture2D(uTexG0, uv) - 0.5) * 4.0;
                    vec4 f1 = (texture2D(uTexG1, uv) - 0.5) * 4.0;
                    acc += uM0[idx] * f0 + uM1[idx] * f1;
                    idx++;
                }
            }
            vec4 act = (uApplyLeaky > 0.5) ? max(acc, acc * 0.1) : acc;
            gl_FragColor = clamp(act * 0.25 + 0.5, 0.0, 1.0);
        }
    """

    // Combines 0.25-subpixel bilinear base from uTexSrc + 12-channel PixelShuffle residual from uRes0..2
    const val FRAGMENT_W2X_PIXEL_SHUFFLE_2X = """
        precision highp float;
        uniform sampler2D uTexSrc;
        uniform sampler2D uRes0;
        uniform sampler2D uRes1;
        uniform sampler2D uRes2;
        uniform vec2 uSrcSize;
        uniform vec2 uSrcTexelSize;
        varying vec2 vTexCoord;

        void main() {
            vec2 outCoord = floor(vTexCoord * uSrcSize * 2.0);
            vec2 quad = mod(outCoord, 2.0); // (0 or 1, 0 or 1)
            vec2 srcPix = floor(outCoord * 0.5);
            vec2 srcUv = (srcPix + 0.5) * uSrcTexelSize;

            float sx = (quad.x < 0.5) ? -uSrcTexelSize.x : uSrcTexelSize.x;
            float sy = (quad.y < 0.5) ? -uSrcTexelSize.y : uSrcTexelSize.y;

            vec3 c00 = texture2D(uTexSrc, srcUv).rgb;
            vec3 c10 = texture2D(uTexSrc, srcUv + vec2(sx, 0.0)).rgb;
            vec3 c01 = texture2D(uTexSrc, srcUv + vec2(0.0, sy)).rgb;
            vec3 c11 = texture2D(uTexSrc, srcUv + vec2(sx, sy)).rgb;
            vec3 baseRgb = c00 * 0.5625 + c10 * 0.1875 + c01 * 0.1875 + c11 * 0.0625;

            vec4 r0 = (texture2D(uRes0, srcUv) - 0.5) * 4.0;
            vec4 r1 = (texture2D(uRes1, srcUv) - 0.5) * 4.0;
            vec4 r2 = (texture2D(uRes2, srcUv) - 0.5) * 4.0;

            vec3 resRgb;
            if (quad.y < 0.5 && quad.x < 0.5) {
                resRgb = r0.rgb;
            } else if (quad.y < 0.5 && quad.x >= 0.5) {
                resRgb = vec3(r0.a, r1.rg);
            } else if (quad.y >= 0.5 && quad.x < 0.5) {
                resRgb = vec3(r1.ba, r2.r);
            } else {
                resRgb = r2.gba;
            }

            gl_FragColor = vec4(clamp(baseRgb + resRgb, 0.0, 1.0), 1.0);
        }
    """
}
