package com.quran.chroma

import android.content.Context
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.Size
import androidx.media3.effect.GlEffect
import androidx.media3.effect.BaseGlShaderProgram

@UnstableApi
class ChromaKeyEffect(private val threshold: Float = 0.18f, private val softness: Float = 0.12f) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): BaseGlShaderProgram =
        object : BaseGlShaderProgram(useHdr, 1) {
            private val program = GlProgram(VERTEX, FRAGMENT)
            init {
                program.setBufferAttribute("aPosition", floatArrayOf(-1f,-1f,0f,1f, 1f,-1f,0f,1f, -1f,1f,0f,1f, 1f,1f,0f,1f), 4)
                program.setFloatUniform("uThreshold", threshold)
                program.setFloatUniform("uSoftness", softness)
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
        private const val FRAGMENT = "precision mediump float; uniform sampler2D uTexture; uniform float uThreshold; uniform float uSoftness; varying vec2 vUv; void main(){ vec4 c=texture2D(uTexture,vUv); float green=c.g-max(c.r,c.b); float a=1.0-smoothstep(uThreshold,uThreshold+uSoftness,green); c.g=mix(min(c.g,max(c.r,c.b)),c.g,a); gl_FragColor=vec4(c.rgb,c.a*a); }"
    }
}
