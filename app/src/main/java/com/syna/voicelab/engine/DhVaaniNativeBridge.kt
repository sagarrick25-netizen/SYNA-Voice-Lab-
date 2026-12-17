package com.syna.voicelab.engine

import android.os.Build
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

/** Kotlin-facing progress listener passed through JNI; return false to abort. */
internal fun interface DhvaaniProgressListener {
    fun onProgress(stage: String, current: Int, total: Int): Boolean
}

/** Testable seam around the JNI bridge; no raw pointer ever leaves the bridge. */
internal interface DhVaaniNativeApi : Closeable {
    /** Opens the native engine or throws with a readable reason. */
    fun open(
        modelDir: String,
        threads: Int,
        precision: Int,
        useGpu: Boolean,
        lowMemory: Boolean,
    )

    fun isReady(): Boolean
    fun lastError(): String
    fun setPrompt(pcm: FloatArray, sampleRate: Int, text: String): Boolean
    fun configure(numStep: Int, guidance: Float, speed: Float, seed: Int)
    fun synthesize(text: String, listener: DhvaaniProgressListener?): FloatArray?
    override fun close()
}

internal interface DhVaaniNativeFactory {
    fun initialize()
    fun create(): DhVaaniNativeApi
}

internal object DhvaaniPrecision {
    const val NORMAL = 0
    const val HIGH = 1
    const val LOW = 2
}

internal class DhVaaniNativeBridge : DhVaaniNativeApi {
    private var handle: Long = 0L

    override fun open(
        modelDir: String,
        threads: Int,
        precision: Int,
        useGpu: Boolean,
        lowMemory: Boolean,
    ) {
        close()
        ensureNativeLibraries()
        val created = nativeCreate(modelDir, threads, precision, useGpu, lowMemory)
        handle = created
        if (created == 0L || !nativeIsReady(created)) {
            val reason = if (created == 0L) "native engine allocation failed" else nativeLastError(created)
            close()
            throw IllegalStateException(reason.ifBlank { "native DhVaani engine failed to initialize" })
        }
    }

    override fun isReady(): Boolean = handle != 0L && nativeIsReady(handle)

    override fun lastError(): String = if (handle == 0L) "engine not loaded" else nativeLastError(handle)

    override fun setPrompt(pcm: FloatArray, sampleRate: Int, text: String): Boolean =
        handle != 0L && nativeSetPrompt(handle, pcm, sampleRate, text)

    override fun configure(numStep: Int, guidance: Float, speed: Float, seed: Int) {
        if (handle != 0L) nativeConfigure(handle, numStep, guidance, speed, seed)
    }

    override fun synthesize(text: String, listener: DhvaaniProgressListener?): FloatArray? =
        if (handle == 0L) null else nativeSynthesize(handle, text, listener)

    override fun close() {
        if (handle != 0L) {
            nativeDestroy(handle)
            handle = 0L
        }
    }

    private external fun nativeCreate(
        modelDir: String,
        numThread: Int,
        precision: Int,
        useGpu: Boolean,
        lowMemory: Boolean,
    ): Long

    private external fun nativeDestroy(handle: Long)
    private external fun nativeIsReady(handle: Long): Boolean
    private external fun nativeLastError(handle: Long): String
    private external fun nativeSetPrompt(handle: Long, pcm: FloatArray, sampleRate: Int, text: String): Boolean
    private external fun nativeConfigure(handle: Long, numStep: Int, guidance: Float, speed: Float, seed: Int)
    private external fun nativeSynthesize(
        handle: Long,
        text: String,
        listener: DhvaaniProgressListener?,
    ): FloatArray?

    companion object {
        private val librariesLoaded = AtomicBoolean(false)

        @Synchronized
        fun ensureNativeLibraries() {
            if (librariesLoaded.get()) return
            try {
                // libMNN_Express is required for MNN Module graphs containing subgraphs.
                System.loadLibrary("MNN")
                System.loadLibrary("MNN_Express")
                System.loadLibrary("dhvaani")
                librariesLoaded.set(true)
            } catch (error: UnsatisfiedLinkError) {
                val abis = Build.SUPPORTED_ABIS.joinToString()
                throw IllegalStateException(
                    "DhVaani native runtime is unavailable for this device ABI ($abis). " +
                        "This build packages the arm64-v8a backend only.",
                    error,
                )
            }
        }
    }
}

internal fun defaultDhvaaniNativeFactory(): DhVaaniNativeFactory = object : DhVaaniNativeFactory {
    override fun initialize() {
        DhVaaniNativeBridge.ensureNativeLibraries()
    }

    override fun create(): DhVaaniNativeApi = DhVaaniNativeBridge()
}
