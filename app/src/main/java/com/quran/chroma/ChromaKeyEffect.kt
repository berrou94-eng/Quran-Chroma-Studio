package com.quran.chroma

import android.content.Context
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.Size
import androidx.media3.effect.GlEffect
import androidx.media3.effect.BaseGlShaderProgram

@UnstableApi
class ChromaKeyEffect(private val threshold: Float = 0.18f, private val softness: Float = 0.12f, private val keyColor: Int = android.graphics.Color.GREEN, private val opacity: Float = 1f) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram =
        object : BaseGlShaderProgram(useHdr, 1) {
            private val program = GlProgram(VERTEX, FRAGMENT)
            init {
                program.setBufferAttribute("aPosition", floatArrayOf(-1f,-1f,0f,1f, 1f,-1f,0f,1f, -1f,1f,0f,1f, 1f,1f,0f,1f), 4)
                program.setFloatUniform("uThreshold", threshold)
                program.setFloatUniform("uSoftness", softness)
                program.setFloatUniform("uOpacity", opacity)
                program.setFloatsUniform("uKey", floatArrayOf(
                    android.graphics.Color.red(keyColor)/255f, android.graphics.Color.green(keyColor)/255f,
                    android.graphics.Color.blue(keyColor)/255f))
            }
            override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)
            override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
                try {
                    program.use()
                    program.setSamplerTexIdUniform("uTexture", inputTexId, 0)
                    program.bindAttributesAndUniforms()
                    android.opengl.GLES20.glDrawArrays(android.opengl.GLES20.GL_TRIANGLE_STRIP, 0, 4)
                } catch (e: Exception) {
                    throw VideoFrameProcessingException(e)
                }
            }
            override fun release() { super.release(); program.delete() }
        }
    companion object {
        private const val VERTEX = "attribute vec4 aPosition; varying vec2 vUv; void main(){ gl_Position=aPosition; vUv=aPosition.xy*0.5+0.5; }"
        private const val FRAGMENT = """
            precision mediump float;
            uniform sampler2D uTexture;
            uniform float uThreshold, uSoftness, uOpacity;
            uniform vec3 uKey;
            varying vec2 vUv;
            vec2 chroma(vec3 rgb) {
                float y = dot(rgb, vec3(0.299,0.587,0.114));
                return vec2(rgb.b-y, rgb.r-y);
            }
            void main() {
                vec4 c = texture2D(uTexture, vUv);
                vec2 key = chroma(uKey);
                float d = length(chroma(c.rgb)-key);
                if (length(key)<0.03) d = distance(c.rgb,uKey);
                float keep = smoothstep(uThreshold, uThreshold+uSoftness, d);
                vec3 spill = max(uKey-vec3(min(uKey.r,min(uKey.g,uKey.b))),vec3(0.0));
                c.rgb = max(vec3(0.0),c.rgb - spill * (1.0-keep));
                gl_FragColor = vec4(c.rgb,c.a*keep*uOpacity);
            }
        """
    }
}
