package com.montajpro.ai

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.montajpro.core.tracking.Detection
import com.montajpro.core.tracking.Picture
import com.montajpro.core.tracking.PlayerDetector
import com.montajpro.core.tracking.Region
import com.montajpro.core.tracking.Yolox
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Finds people with the YOLOX-tiny model, run on the phone's processor by ONNX Runtime.
 * Not to be used by two threads at once.
 */
class OnnxPlayerDetector(model: ByteArray, threads: Int) : PlayerDetector, AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(threads)
        environment.createSession(model, options)
    }
    private val input = session.inputNames.first()
    private val pixels = FloatArray(3 * Yolox.SIZE * Yolox.SIZE)
    private val buffer = ByteBuffer.allocateDirect(pixels.size * Float.SIZE_BYTES)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
    private val shape = longArrayOf(1, 3, Yolox.SIZE.toLong(), Yolox.SIZE.toLong())

    private fun run(picture: Picture, region: Region): FloatArray {
        Yolox.fill(picture, region, pixels)
        buffer.rewind()
        buffer.put(pixels)
        buffer.rewind()
        OnnxTensor.createTensor(environment, buffer, shape).use { tensor ->
            session.run(mapOf(input to tensor)).use { result ->
                val answer = (result.get(0) as OnnxTensor).floatBuffer
                val values = FloatArray(answer.remaining())
                answer.get(values)
                return values
            }
        }
    }

    override fun detect(picture: Picture, region: Region): List<Detection> = Yolox.people(run(picture, region), region)

    override fun balls(picture: Picture, region: Region): List<Detection> =
        Yolox.things(run(picture, region), region, Yolox.SPORTS_BALL, BALL_THRESHOLD, smallest = 2f)

    override fun close() = session.close()

    private companion object {
        const val BALL_THRESHOLD = 0.1f
    }
}
