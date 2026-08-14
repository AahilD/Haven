package com.haven.app.llm

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.haven.app.util.ApiConstants
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface GhostModelState {
    data object NotDownloaded : GhostModelState
    data class Downloading(val downloadedBytes: Long, val totalBytes: Long) : GhostModelState
    data class Downloaded(val sizeBytes: Long) : GhostModelState
    data class Failed(val message: String) : GhostModelState
}

/** Downloads the Gemma 4 E2B `.litertlm` model directly on-device, no laptop/adb needed. */
@Singleton
class GhostModelDownloader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val modelFile: File get() = File(context.filesDir, "ghost/model.litertlm")
    private val partialFile: File get() = File(context.filesDir, "ghost/model.litertlm.part")

    private val _state = MutableStateFlow<GhostModelState>(
        if (modelFile.exists()) GhostModelState.Downloaded(modelFile.length()) else GhostModelState.NotDownloaded
    )
    val state: StateFlow<GhostModelState> = _state

    private var activeCall: Call? = null

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    suspend fun download() = withContext(Dispatchers.IO) {
        if (_state.value is GhostModelState.Downloading) return@withContext

        partialFile.parentFile?.mkdirs()
        _state.update { GhostModelState.Downloading(0L, 0L) }

        val request = Request.Builder().url(ApiConstants.GHOST_MODEL_URL).build()
        val call = okHttpClient.newCall(request)
        activeCall = call

        try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    _state.update { GhostModelState.Failed("Download failed: HTTP ${response.code}") }
                    return@withContext
                }
                val body = response.body ?: run {
                    _state.update { GhostModelState.Failed("Download failed: empty response") }
                    return@withContext
                }
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L

                body.byteStream().use { input ->
                    partialFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            _state.update { GhostModelState.Downloading(downloadedBytes, totalBytes) }
                        }
                    }
                }

                partialFile.renameTo(modelFile)
                _state.update { GhostModelState.Downloaded(modelFile.length()) }
            }
        } catch (e: IOException) {
            partialFile.delete()
            _state.update { GhostModelState.Failed(e.message ?: "Download interrupted") }
        } finally {
            activeCall = null
        }
    }

    fun cancelDownload() {
        activeCall?.cancel()
        activeCall = null
        partialFile.delete()
        _state.update { GhostModelState.NotDownloaded }
    }

    fun deleteModel() {
        modelFile.delete()
        partialFile.delete()
        _state.update { GhostModelState.NotDownloaded }
    }

    suspend fun currentState(): GhostModelState = state.first()
}
