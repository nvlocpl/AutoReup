package com.locstudio.autoreup.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.google.common.util.concurrent.MoreExecutors
import java.util.concurrent.Executor

/**
 * Single-stage 9:16 compositor for sharp export with optional 1/4-to-1/6 resolution ambient blur.
 * Applies Contrast-Adaptive Luminance Sharpening (CAS) directly when drawing the foreground video
 * to eliminate bilinear scaling softness without halos, chroma shift, or UI lag.
 */
@OptIn(UnstableApi::class)
class FastAmbientBlurEffect(
    private val outputWidth: Int = VideoMath.SHORTS_OUTPUT_WIDTH,
    private val outputHeight: Int = VideoMath.SHORTS_OUTPUT_HEIGHT,
    private val innerBoxWidth: Int,
    private val innerBoxHeight: Int,
    private val useBlurBackground: Boolean = true,
    private val sharpenStrength: Float = DEFAULT_SHARPEN_STRENGTH
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return FastAmbientBlurShaderProgram(
            useHdr = useHdr,
            outputWidth = outputWidth,
            outputHeight = outputHeight,
            innerBoxWidth = innerBoxWidth,
            innerBoxHeight = innerBoxHeight,
            useBlurBackground = useBlurBackground,
            sharpenStrength = sharpenStrength
        )
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = false

    companion object {
        const val DOWNSAMPLE_TEX_WIDTH = 270
        const val DOWNSAMPLE_TEX_HEIGHT = 480
        const val BLUR_TEX_WIDTH = 180
        const val BLUR_TEX_HEIGHT = 320
        const val DEFAULT_SHARPEN_STRENGTH = 0.55f

        /**
         * Computes centered texture UV crop spans `[cropX, cropY]` in `(0, 1]` so the blurred
         * background fills the `outputWidth x outputHeight` aspect ratio without stretching.
         */
        fun computeCoverCropFactors(
            inputWidth: Int,
            inputHeight: Int,
            outputWidth: Int,
            outputHeight: Int
        ): Pair<Float, Float> {
            val inAspect = inputWidth.coerceAtLeast(1).toFloat() / inputHeight.coerceAtLeast(1).toFloat()
            val outAspect = outputWidth.coerceAtLeast(1).toFloat() / outputHeight.coerceAtLeast(1).toFloat()
            return if (inAspect > outAspect) {
                (outAspect / inAspect).coerceIn(0.05f, 1f) to 1f
            } else {
                1f to (inAspect / outAspect).coerceIn(0.05f, 1f)
            }
        }

        /**
         * Computes NDC vertex scale factors `[scaleX, scaleY]` that fit the sharp input video
         * proportionally inside `innerBoxWidth x innerBoxHeight` within `outputWidth x outputHeight`.
         */
        fun computeSharpScaleFactors(
            inputWidth: Int,
            inputHeight: Int,
            innerBoxWidth: Int,
            innerBoxHeight: Int,
            outputWidth: Int,
            outputHeight: Int
        ): Pair<Float, Float> {
            val inW = inputWidth.coerceAtLeast(1).toFloat()
            val inH = inputHeight.coerceAtLeast(1).toFloat()
            val boxW = innerBoxWidth.coerceAtLeast(2).toFloat()
            val boxH = innerBoxHeight.coerceAtLeast(2).toFloat()
            val scale = minOf(boxW / inW, boxH / inH)
            val scaleX = ((inW * scale) / outputWidth.coerceAtLeast(2).toFloat()).coerceIn(0.05f, 1f)
            val scaleY = ((inH * scale) / outputHeight.coerceAtLeast(2).toFloat()).coerceIn(0.05f, 1f)
            return scaleX to scaleY
        }

        internal fun createScaleMatrix(scaleX: Float, scaleY: Float): FloatArray = floatArrayOf(
            scaleX, 0f, 0f, 0f,
            0f, scaleY, 0f, 0f,
            0f, 0f, 1f, 0f,
            0f, 0f, 0f, 1f
        )

        internal fun createTexCropMatrix(cropX: Float, cropY: Float): FloatArray {
            val offsetX = 0.5f * (1f - cropX)
            val offsetY = 0.5f * (1f - cropY)
            return floatArrayOf(
                cropX, 0f, 0f, 0f,
                0f, cropY, 0f, 0f,
                0f, 0f, 1f, 0f,
                offsetX, offsetY, 0f, 1f
            )
        }
    }
}

@OptIn(UnstableApi::class)
private class FastAmbientBlurShaderProgram(
    private val useHdr: Boolean,
    private val outputWidth: Int,
    private val outputHeight: Int,
    private val innerBoxWidth: Int,
    private val innerBoxHeight: Int,
    private val useBlurBackground: Boolean,
    private val sharpenStrength: Float
) : GlShaderProgram {

    private var inputListener: GlShaderProgram.InputListener = object : GlShaderProgram.InputListener {}
    private var outputListener: GlShaderProgram.OutputListener = object : GlShaderProgram.OutputListener {}
    private var errorListener: GlShaderProgram.ErrorListener = GlShaderProgram.ErrorListener {}
    private var errorListenerExecutor: Executor = MoreExecutors.directExecutor()

    private val downsampleProgram: GlProgram?
    private val blurProgram: GlProgram?
    private val copyProgram: GlProgram?
    private val sharpCasProgram: GlProgram

    private val quadVertices = GlUtil.getNormalizedCoordinateBounds()
    private val identityMatrix = GlUtil.create4x4IdentityMatrix()

    private var downsampleTexture = GlTextureInfo.UNSET
    private var blurTempTexture = GlTextureInfo.UNSET
    private var blurFinalTexture = GlTextureInfo.UNSET
    private var outputTexture = GlTextureInfo.UNSET
    private var outputTextureInUse = false

    private var lastInputWidth = -1
    private var lastInputHeight = -1
    private var coverCropTexMatrix = identityMatrix
    private var sharpTransformMatrix = identityMatrix
    private var downsampleTexelOffset = floatArrayOf(0.001f, 0.001f)
    private var sharpTexelSize = floatArrayOf(0.001f, 0.001f)

    init {
        try {
            if (useBlurBackground) {
                downsampleProgram = GlProgram(VERTEX_SHADER_GLSL, FRAGMENT_DOWNSAMPLE_GLSL)
                blurProgram = GlProgram(VERTEX_SHADER_GLSL, FRAGMENT_SEPARABLE_BLUR_GLSL)
                copyProgram = GlProgram(VERTEX_SHADER_GLSL, FRAGMENT_COPY_GLSL)
            } else {
                downsampleProgram = null
                blurProgram = null
                copyProgram = null
            }
            sharpCasProgram = GlProgram(VERTEX_SHADER_GLSL, FRAGMENT_SHARP_CAS_GLSL)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    override fun setInputListener(inputListener: GlShaderProgram.InputListener) {
        this.inputListener = inputListener
        if (!outputTextureInUse) {
            inputListener.onReadyToAcceptInputFrame()
        }
    }

    override fun setOutputListener(outputListener: GlShaderProgram.OutputListener) {
        this.outputListener = outputListener
    }

    override fun setErrorListener(
        errorListenerExecutor: Executor,
        errorListener: GlShaderProgram.ErrorListener
    ) {
        this.errorListenerExecutor = errorListenerExecutor
        this.errorListener = errorListener
    }

    override fun queueInputFrame(
        glObjectsProvider: GlObjectsProvider,
        inputTexture: GlTextureInfo,
        presentationTimeUs: Long
    ) {
        if (outputTextureInUse) {
            errorListenerExecutor.execute {
                errorListener.onError(
                    VideoFrameProcessingException(
                        "Output texture is still in use before releaseOutputFrame.",
                        presentationTimeUs
                    )
                )
            }
            return
        }

        try {
            ensureConfigured(glObjectsProvider, inputTexture.width, inputTexture.height)
            outputTextureInUse = true

            if (useBlurBackground && downsampleProgram != null && blurProgram != null && copyProgram != null) {
                // Pass 1: 4-tap anti-aliased downsample + aspect cover crop -> 270x480
                GlUtil.focusFramebufferUsingCurrentContext(
                    downsampleTexture.fboId,
                    downsampleTexture.width,
                    downsampleTexture.height
                )
                GlUtil.clearFocusedBuffers()
                downsampleProgram.use()
                downsampleProgram.setSamplerTexIdUniform("uTexSampler", inputTexture.texId, 0)
                downsampleProgram.setBufferAttribute(
                    "aFramePosition",
                    quadVertices,
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
                downsampleProgram.setFloatsUniform("uTransformationMatrix", identityMatrix)
                downsampleProgram.setFloatsUniform("uTexTransformationMatrix", coverCropTexMatrix)
                downsampleProgram.setFloatsUniform("uTexelOffset", downsampleTexelOffset)
                downsampleProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()

                // Passes 2-5: Two H+V separable Gaussian passes at 180x320
                runBlurPass(
                    program = blurProgram,
                    source = downsampleTexture,
                    target = blurTempTexture,
                    stepX = 1.25f / FastAmbientBlurEffect.DOWNSAMPLE_TEX_WIDTH,
                    stepY = 0f
                )
                runBlurPass(
                    program = blurProgram,
                    source = blurTempTexture,
                    target = blurFinalTexture,
                    stepX = 0f,
                    stepY = 1.25f / FastAmbientBlurEffect.BLUR_TEX_HEIGHT
                )
                runBlurPass(
                    program = blurProgram,
                    source = blurFinalTexture,
                    target = blurTempTexture,
                    stepX = 1.65f / FastAmbientBlurEffect.BLUR_TEX_WIDTH,
                    stepY = 0f
                )
                runBlurPass(
                    program = blurProgram,
                    source = blurTempTexture,
                    target = blurFinalTexture,
                    stepX = 0f,
                    stepY = 1.65f / FastAmbientBlurEffect.BLUR_TEX_HEIGHT
                )
            }

            // Output Pass: solid #000000 clear + optional ambient blur backdrop + CAS-sharpened video
            GlUtil.focusFramebufferUsingCurrentContext(
                outputTexture.fboId,
                outputTexture.width,
                outputTexture.height
            )
            GLES20.glClearColor(0f, 0f, 0f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            GlUtil.checkGlError()

            if (useBlurBackground && copyProgram != null) {
                copyProgram.use()
                copyProgram.setBufferAttribute(
                    "aFramePosition",
                    quadVertices,
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
                copyProgram.setSamplerTexIdUniform("uTexSampler", blurFinalTexture.texId, 0)
                copyProgram.setFloatsUniform("uTransformationMatrix", identityMatrix)
                copyProgram.setFloatsUniform("uTexTransformationMatrix", identityMatrix)
                copyProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            }

            sharpCasProgram.use()
            sharpCasProgram.setBufferAttribute(
                "aFramePosition",
                quadVertices,
                GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
            )
            sharpCasProgram.setSamplerTexIdUniform("uTexSampler", inputTexture.texId, 0)
            sharpCasProgram.setFloatsUniform("uTransformationMatrix", sharpTransformMatrix)
            sharpCasProgram.setFloatsUniform("uTexTransformationMatrix", identityMatrix)
            sharpCasProgram.setFloatsUniform("uTexelSize", sharpTexelSize)
            sharpCasProgram.setFloatUniform("uSharpness", sharpenStrength.coerceIn(0f, 1.2f))
            sharpCasProgram.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()

            inputListener.onInputFrameProcessed(inputTexture)
            outputListener.onOutputFrameAvailable(outputTexture, presentationTimeUs)
        } catch (e: Exception) {
            outputTextureInUse = false
            errorListenerExecutor.execute {
                errorListener.onError(VideoFrameProcessingException.from(e, presentationTimeUs))
            }
        }
    }

    override fun releaseOutputFrame(outputTexture: GlTextureInfo) {
        if (!outputTextureInUse || outputTexture.texId != this.outputTexture.texId) {
            return
        }
        outputTextureInUse = false
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun signalEndOfCurrentInputStream() {
        outputListener.onCurrentOutputStreamEnded()
    }

    override fun flush() {
        outputTextureInUse = false
        inputListener.onFlush()
        inputListener.onReadyToAcceptInputFrame()
    }

    override fun release() {
        try {
            downsampleTexture.release()
            blurTempTexture.release()
            blurFinalTexture.release()
            outputTexture.release()
            downsampleProgram?.delete()
            blurProgram?.delete()
            copyProgram?.delete()
            sharpCasProgram.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    private fun runBlurPass(
        program: GlProgram,
        source: GlTextureInfo,
        target: GlTextureInfo,
        stepX: Float,
        stepY: Float
    ) {
        GlUtil.focusFramebufferUsingCurrentContext(target.fboId, target.width, target.height)
        GlUtil.clearFocusedBuffers()
        program.use()
        program.setSamplerTexIdUniform("uTexSampler", source.texId, 0)
        program.setBufferAttribute(
            "aFramePosition",
            quadVertices,
            GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
        )
        program.setFloatsUniform("uTransformationMatrix", identityMatrix)
        program.setFloatsUniform("uTexTransformationMatrix", identityMatrix)
        program.setFloatsUniform("uStep", floatArrayOf(stepX, stepY))
        program.bindAttributesAndUniforms()
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    private fun ensureConfigured(
        glObjectsProvider: GlObjectsProvider,
        inputWidth: Int,
        inputHeight: Int
    ) {
        if (useBlurBackground) {
            downsampleTexture = ensureTextureSize(
                glObjectsProvider,
                downsampleTexture,
                FastAmbientBlurEffect.DOWNSAMPLE_TEX_WIDTH,
                FastAmbientBlurEffect.DOWNSAMPLE_TEX_HEIGHT
            )
            blurTempTexture = ensureTextureSize(
                glObjectsProvider,
                blurTempTexture,
                FastAmbientBlurEffect.BLUR_TEX_WIDTH,
                FastAmbientBlurEffect.BLUR_TEX_HEIGHT
            )
            blurFinalTexture = ensureTextureSize(
                glObjectsProvider,
                blurFinalTexture,
                FastAmbientBlurEffect.BLUR_TEX_WIDTH,
                FastAmbientBlurEffect.BLUR_TEX_HEIGHT
            )
        }
        outputTexture = ensureTextureSize(
            glObjectsProvider,
            outputTexture,
            outputWidth,
            outputHeight
        )

        if (inputWidth != lastInputWidth || inputHeight != lastInputHeight) {
            lastInputWidth = inputWidth
            lastInputHeight = inputHeight
            val safeInW = inputWidth.coerceAtLeast(1).toFloat()
            val safeInH = inputHeight.coerceAtLeast(1).toFloat()

            if (useBlurBackground) {
                val (cropX, cropY) = FastAmbientBlurEffect.computeCoverCropFactors(
                    inputWidth = inputWidth,
                    inputHeight = inputHeight,
                    outputWidth = outputWidth,
                    outputHeight = outputHeight
                )
                coverCropTexMatrix = FastAmbientBlurEffect.createTexCropMatrix(cropX, cropY)
                downsampleTexelOffset = floatArrayOf(1.0f / safeInW, 1.0f / safeInH)
            }

            val (scaleX, scaleY) = FastAmbientBlurEffect.computeSharpScaleFactors(
                inputWidth = inputWidth,
                inputHeight = inputHeight,
                innerBoxWidth = innerBoxWidth,
                innerBoxHeight = innerBoxHeight,
                outputWidth = outputWidth,
                outputHeight = outputHeight
            )
            sharpTransformMatrix = FastAmbientBlurEffect.createScaleMatrix(scaleX, scaleY)
            sharpTexelSize = floatArrayOf(0.85f / safeInW, 0.85f / safeInH)
        }
    }

    private fun ensureTextureSize(
        glObjectsProvider: GlObjectsProvider,
        existing: GlTextureInfo,
        width: Int,
        height: Int
    ): GlTextureInfo {
        if (existing != GlTextureInfo.UNSET && existing.width == width && existing.height == height) {
            return existing
        }
        existing.release()
        val texId = GlUtil.createTexture(width, height, useHdr)
        return glObjectsProvider.createBuffersForTexture(texId, width, height)
    }

    private companion object {
        const val VERTEX_SHADER_GLSL = """#version 100
attribute vec4 aFramePosition;
uniform mat4 uTransformationMatrix;
uniform mat4 uTexTransformationMatrix;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = uTransformationMatrix * aFramePosition;
  vec4 texturePosition = vec4(
    aFramePosition.x * 0.5 + 0.5,
    aFramePosition.y * 0.5 + 0.5,
    0.0,
    1.0
  );
  vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
}
"""

        const val FRAGMENT_DOWNSAMPLE_GLSL = """#version 100
precision mediump float;
uniform sampler2D uTexSampler;
uniform vec2 uTexelOffset;
varying vec2 vTexSamplingCoord;
void main() {
  vec4 sum = texture2D(uTexSampler, vTexSamplingCoord + vec2(-uTexelOffset.x, -uTexelOffset.y));
  sum += texture2D(uTexSampler, vTexSamplingCoord + vec2( uTexelOffset.x, -uTexelOffset.y));
  sum += texture2D(uTexSampler, vTexSamplingCoord + vec2(-uTexelOffset.x,  uTexelOffset.y));
  sum += texture2D(uTexSampler, vTexSamplingCoord + vec2( uTexelOffset.x,  uTexelOffset.y));
  gl_FragColor = sum * 0.25;
}
"""

        const val FRAGMENT_SEPARABLE_BLUR_GLSL = """#version 100
precision mediump float;
uniform sampler2D uTexSampler;
uniform vec2 uStep;
varying vec2 vTexSamplingCoord;
void main() {
  vec4 sum = texture2D(uTexSampler, vTexSamplingCoord) * 0.22702703;
  vec2 off1 = uStep * 1.3846154;
  vec2 off2 = uStep * 3.2307692;
  sum += texture2D(uTexSampler, vTexSamplingCoord + off1) * 0.31621622;
  sum += texture2D(uTexSampler, vTexSamplingCoord - off1) * 0.31621622;
  sum += texture2D(uTexSampler, vTexSamplingCoord + off2) * 0.07027027;
  sum += texture2D(uTexSampler, vTexSamplingCoord - off2) * 0.07027027;
  gl_FragColor = vec4(sum.rgb, 1.0);
}
"""

        const val FRAGMENT_COPY_GLSL = """#version 100
precision mediump float;
uniform sampler2D uTexSampler;
varying vec2 vTexSamplingCoord;
void main() {
  gl_FragColor = vec4(texture2D(uTexSampler, vTexSamplingCoord).rgb, 1.0);
}
"""

        const val FRAGMENT_SHARP_CAS_GLSL = """#version 100
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
uniform sampler2D uTexSampler;
uniform vec2 uTexelSize;
uniform float uSharpness;
varying vec2 vTexSamplingCoord;

float luma(vec3 c) {
  return dot(c, vec3(0.299, 0.587, 0.114));
}

void main() {
  vec3 c = texture2D(uTexSampler, vTexSamplingCoord).rgb;
  if (uSharpness <= 0.001) {
    gl_FragColor = vec4(c, 1.0);
    return;
  }
  vec3 n = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0, -uTexelSize.y)).rgb;
  vec3 s = texture2D(uTexSampler, vTexSamplingCoord + vec2(0.0,  uTexelSize.y)).rgb;
  vec3 w = texture2D(uTexSampler, vTexSamplingCoord + vec2(-uTexelSize.x, 0.0)).rgb;
  vec3 e = texture2D(uTexSampler, vTexSamplingCoord + vec2( uTexelSize.x, 0.0)).rgb;

  float lc = luma(c);
  float ln = luma(n);
  float ls = luma(s);
  float lw = luma(w);
  float le = luma(e);

  float avg = 0.25 * (ln + ls + lw + le);
  float detail = lc - avg;

  float minL = min(lc, min(min(ln, ls), min(lw, le)));
  float maxL = max(lc, max(max(ln, ls), max(lw, le)));
  float headroom = max(maxL, 1.0);
  float amp = sqrt(clamp(min(minL, headroom - maxL) / max(maxL, 0.0001), 0.0, 1.0));

  float delta = clamp(detail * uSharpness * (0.45 + 0.55 * amp), -0.09, 0.09);
  vec3 localMin = min(c, min(min(n, s), min(w, e)));
  vec3 localMax = max(c, max(max(n, s), max(w, e)));
  vec3 sharpened = clamp(c + vec3(delta), max(localMin - vec3(0.02), vec3(0.0)), localMax + vec3(0.02));
  gl_FragColor = vec4(sharpened, 1.0);
}
"""
    }
}
