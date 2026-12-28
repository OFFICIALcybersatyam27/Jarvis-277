package com.officialcybersatyam27.jarvis

import android.content.Context
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import java.io.BufferedInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.min

@Composable
fun CharacterViewer(modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(2)
                setRenderer(StlRenderer(context))
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
            }
        }
    )
}

private class StlRenderer(private val context: Context) : GLSurfaceView.Renderer {
    private var program = 0
    private var vertexBuffer: FloatBuffer? = null
    private var vertexCount = 0
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val model = FloatArray(16)
    private val mvp = FloatArray(16)
    private var positionHandle = 0
    private var normalHandle = 0
    private var matrixHandle = 0
    private var lightHandle = 0
    private var start = System.nanoTime()

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.008f, 0.018f, 0.045f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        val vertexShader = """
            attribute vec3 aPosition;
            attribute vec3 aNormal;
            uniform mat4 uMvp;
            uniform vec3 uLight;
            varying float vLight;
            void main() {
              vec3 n = normalize(aNormal);
              vLight = 0.28 + 0.72 * max(dot(n, normalize(uLight)), 0.0);
              gl_Position = uMvp * vec4(aPosition, 1.0);
            }
        """.trimIndent()
        val fragmentShader = """
            precision mediump float;
            varying float vLight;
            void main() {
              vec3 base = vec3(0.10, 0.72, 0.96);
              gl_FragColor = vec4(base * vLight + vec3(0.015,0.035,0.07), 1.0);
            }
        """.trimIndent()
        program = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, vertexShader))
            GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, fragmentShader))
            GLES20.glLinkProgram(it)
        }
        positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
        normalHandle = GLES20.glGetAttribLocation(program, "aNormal")
        matrixHandle = GLES20.glGetUniformLocation(program, "uMvp")
        lightHandle = GLES20.glGetUniformLocation(program, "uLight")
        loadStl()
        Matrix.setLookAtM(view, 0, 0f, 0f, 3.2f, 0f, 0f, 0f, 0f, 1f, 0f)
    }

    private fun shader(type: Int, source: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, source)
        GLES20.glCompileShader(s)
        return s
    }

    private fun loadStl() {
        context.assets.open("assistant_character.stl").use { raw ->
            val input = BufferedInputStream(raw)
            val header = ByteArray(80); input.read(header)
            val countBytes = ByteArray(4); input.read(countBytes)
            val count = ByteBuffer.wrap(countBytes).order(ByteOrder.LITTLE_ENDIAN).int.coerceIn(0, 800000)
            val records = ByteArray(50)
            val values = FloatArray(count * 18)
            var minX = Float.POSITIVE_INFINITY; var minY = minX; var minZ = minX
            var maxX = Float.NEGATIVE_INFINITY; var maxY = maxX; var maxZ = maxX
            var offset = 0
            repeat(count) {
                var got = 0
                while (got < 50) {
                    val n = input.read(records, got, 50 - got)
                    if (n <= 0) return@repeat
                    got += n
                }
                val b = ByteBuffer.wrap(records).order(ByteOrder.LITTLE_ENDIAN)
                val nx = b.getFloat(); val ny = b.getFloat(); val nz = b.getFloat()
                repeat(3) {
                    val x = b.getFloat(); val y = b.getFloat(); val z = b.getFloat()
                    values[offset++] = x; values[offset++] = y; values[offset++] = z
                    values[offset++] = nx; values[offset++] = ny; values[offset++] = nz
                    minX = minOf(minX, x); minY = minOf(minY, y); minZ = minOf(minZ, z)
                    maxX = maxOf(maxX, x); maxY = maxOf(maxY, y); maxZ = maxOf(maxZ, z)
                }
                b.short
            }
            val used = offset / 6
            val cx = (minX + maxX) / 2f; val cy = (minY + maxY) / 2f; val cz = (minZ + maxZ) / 2f
            val scale = 2.0f / maxOf(maxX-minX, maxY-minY, maxZ-minZ, 0.001f)
            for (i in 0 until used) {
                val j = i * 6
                values[j] = (values[j] - cx) * scale
                values[j+1] = (values[j+1] - cy) * scale
                values[j+2] = (values[j+2] - cz) * scale
            }
            vertexCount = used
            vertexBuffer = ByteBuffer.allocateDirect(used * 6 * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                    put(values, 0, used * 6); position(0)
                }
        }
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        val ratio = width.toFloat() / height.coerceAtLeast(1)
        Matrix.frustumM(projection, 0, -ratio, ratio, -1f, 1f, 1.5f, 10f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (vertexBuffer == null || program == 0) return
        val seconds = (System.nanoTime() - start) / 1_000_000_000f
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, seconds * 16f, 0f, 1f, 0f)
        Matrix.rotateM(model, 0, -8f, 1f, 0f, 0f)
        val mv = FloatArray(16)
        Matrix.multiplyMM(mv, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projection, 0, mv, 0)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(matrixHandle, 1, false, mvp, 0)
        GLES20.glUniform3f(lightHandle, -0.4f, 0.8f, 1f)
        val buffer = vertexBuffer!!
        buffer.position(0)
        GLES20.glEnableVertexAttribArray(positionHandle)
        GLES20.glVertexAttribPointer(positionHandle, 3, GLES20.GL_FLOAT, false, 24, buffer)
        buffer.position(3)
        GLES20.glEnableVertexAttribArray(normalHandle)
        GLES20.glVertexAttribPointer(normalHandle, 3, GLES20.GL_FLOAT, false, 24, buffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
        GLES20.glDisableVertexAttribArray(positionHandle)
        GLES20.glDisableVertexAttribArray(normalHandle)
    }
}
