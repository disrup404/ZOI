package com.chronodisrup.zoi

import android.Manifest
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.AlarmClock
import android.provider.OpenableColumns
import android.widget.Toast
import android.media.MediaPlayer
import android.media.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.Base64
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.android.gms.tasks.Tasks
import com.google.firebase.auth.FirebaseUser
import java.io.IOException
import java.io.InputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

private class PostBodyAudioDataSource(
    private val client: OkHttpClient,
    private val text: String
) : DataSource {
    @Volatile private var activeCall: Call? = null
    @Volatile private var response: okhttp3.Response? = null
    @Volatile private var inputStream: InputStream? = null
    @Volatile private var currentUri: Uri? = null

    override fun addTransferListener(transferListener: TransferListener) = Unit

    override fun open(dataSpec: DataSpec): Long {
        currentUri = dataSpec.uri
        val body = JSONObject().put("text", text).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url(dataSpec.uri.toString())
            .post(body)
            .build()
        val call = client.newCall(request)
        activeCall = call
        val opened = try {
            call.execute()
        } catch (error: IOException) {
            activeCall = null
            throw error
        }
        response = opened
        if (!opened.isSuccessful) {
            val statusCode = opened.code
            val detail = opened.body?.string().orEmpty().take(160)
            opened.close()
            response = null
            activeCall = null
            throw IOException("TTS request failed (HTTP $statusCode): $detail")
        }
        val audioBody = opened.body
        if (audioBody == null) {
            opened.close()
            response = null
            activeCall = null
            throw IOException("The TTS service returned an empty audio response.")
        }
        inputStream = audioBody.byteStream()
        return audioBody.contentLength()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        val count = inputStream?.read(buffer, offset, length) ?: return C.RESULT_END_OF_INPUT
        return if (count == -1) C.RESULT_END_OF_INPUT else count
    }

    override fun getUri(): Uri? = currentUri

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap() ?: emptyMap()

    override fun close() {
        // ExoPlayer may release this data source while OkHttp is still waiting
        // for response headers. Cancel the call itself so mic interruption is
        // not held hostage by the HTTP read timeout.
        activeCall?.cancel()
        activeCall = null
        try {
            inputStream?.close()
        } finally {
            inputStream = null
            response?.close()
            response = null
            currentUri = null
        }
    }
}

private class PostBodyAudioDataSourceFactory(
    private val client: OkHttpClient,
    private val text: String
) : DataSource.Factory {
    override fun createDataSource(): DataSource = PostBodyAudioDataSource(client, text)
}

private data class ChatMessage(val role: String, val content: String)
private data class ChatSession(val id: String, val title: String, val messages: List<ChatMessage>, val updatedAt: Long)

private fun parseSavedChatSessions(serialized: String): List<ChatSession> {
    val result = mutableListOf<ChatSession>()
    try {
        val array = JSONArray(serialized)
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val savedMessages = item.optJSONArray("messages") ?: JSONArray()
            val parsedMessages = mutableListOf<ChatMessage>()
            for (j in 0 until savedMessages.length()) {
                val saved = savedMessages.optJSONObject(j) ?: continue
                val role = saved.optString("role")
                val content = saved.optString("content")
                if (role in setOf("user", "assistant") && content.isNotBlank()) {
                    parsedMessages.add(ChatMessage(role, content))
                }
            }
            if (parsedMessages.isNotEmpty()) {
                result.add(
                    ChatSession(
                        item.optString("id", UUID.randomUUID().toString()),
                        item.optString("title", "Conversation"),
                        parsedMessages,
                        item.optLong("updatedAt", 0L)
                    )
                )
            }
        }
    } catch (_: Exception) {
        return emptyList()
    }
    return result.sortedByDescending { it.updatedAt }
}

private object AssistantLaunchEvents {
    val channel = Channel<Unit>(Channel.BUFFERED)
}

private fun extractFirstCompleteSentence(text: String): String? {
    val candidate = text.trimStart()
    val limit = minOf(candidate.length, 900)
    for (index in 17 until limit) {
        if (candidate[index] in charArrayOf('.', '!', '?')) {
            if (index == candidate.lastIndex || candidate[index + 1].isWhitespace()) {
                return candidate.substring(0, index + 1).trim()
            }
        }
    }
    return null
}

private fun friendlyBackendError(statusCode: Int?): String = when (statusCode) {
    400, 422 -> "I couldn't process that request. Check the details and try again."
    401, 403 -> "Jane couldn't verify this request. Reopen Jane and try again."
    408, 504 -> "That request took too long. Please try again."
    429 -> "Jane is handling too many requests right now. Wait a moment and try again."
    in 500..599 -> "Jane is temporarily unavailable. Please try again shortly."
    else -> "Something went wrong while processing your request. Please try again."
}

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_LAUNCHED_AS_ASSISTANT = "com.chronodisrup.zoi.LAUNCHED_AS_ASSISTANT"
    }

    private var speechRecognizer: SpeechRecognizer? = null
    private var speechRecognitionGeneration = 0
    private var mediaPlayer: MediaPlayer? = null
    private var streamPlayer: ExoPlayer? = null
    @Volatile private var bufferedSpeechCall: Call? = null
    @Volatile private var speechPrefetchCall: Call? = null
    @Volatile private var speechPrefetchRequestId: Int = -1
    @Volatile private var speechPrefetchText: String? = null
    @Volatile private var speechPrefetchFile: File? = null
    @Volatile private var speechPrefetchReady: Boolean = false
    private var prefetchedPlaybackText: String? = null
    private var prefetchedPlaybackFile: File? = null
    private var pendingSpeechChunks: MutableList<String> = mutableListOf()
    @Volatile private var speechGeneration = 0
    private var fallbackTextToSpeech: TextToSpeech? = null
    @Volatile private var fallbackTtsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        initializeSystemTtsFallback()
        // Wake the Render backend while the user is opening Jane, rather than
        // making the first chat message pay the cold-start cost.
        warmBackend()
        val launchedAsAssistant = intent.getBooleanExtra(EXTRA_LAUNCHED_AS_ASSISTANT, false) ||
            intent.action == Intent.ACTION_ASSIST
        setContent {
            MaterialTheme {
                JaneAppRoot(
                    startVoiceInput = launchedAsAssistant,
                    onSpeak = { text, stateChanged -> speak(text, stateChanged) },
                    onListen = { onText, onError -> startListening(onText, onError) },
                    onCancelListening = { cancelListening() },
                    onStopSpeaking = { stateChanged -> stopSpeaking(stateChanged) },
                    onPrefetchSpeech = { text, requestId -> prefetchSpeechChunk(text, requestId) }
                )
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun speak(text: String, onPlaybackStateChanged: (Boolean) -> Unit) {
        val cleanText = text.trim().take(5000)
        if (cleanText.isEmpty()) return
        val generation = ++speechGeneration
        fallbackTextToSpeech?.stop()
        bufferedSpeechCall?.cancel()
        bufferedSpeechCall = null
        releaseCurrentPlayer()
        prefetchedPlaybackFile?.delete()
        prefetchedPlaybackFile = null
        prefetchedPlaybackText = null

        val cachedText = speechPrefetchText
        val cachedFile = speechPrefetchFile
        val canUsePrefetch = speechPrefetchReady &&
            !cachedText.isNullOrBlank() &&
            cachedFile?.isFile == true &&
            cleanText.startsWith(cachedText)
        if (canUsePrefetch) {
            speechPrefetchCall?.cancel()
            speechPrefetchCall = null
            speechPrefetchRequestId = -1
            speechPrefetchText = null
            speechPrefetchFile = null
            speechPrefetchReady = false
            prefetchedPlaybackText = cachedText
            prefetchedPlaybackFile = cachedFile
            val remainder = cleanText.removePrefix(cachedText!!).trimStart()
            pendingSpeechChunks = (listOf(cachedText) + splitSpeechIntoChunks(remainder)).toMutableList()
            Log.i("JaneVoice", "using_prefetched_first_sentence chars=${cachedText.length}")
        } else {
            cancelSpeechPrefetch()
            pendingSpeechChunks = splitSpeechIntoChunks(cleanText).toMutableList()
        }
        onPlaybackStateChanged(false)
        playNextSpeechChunk(generation, onPlaybackStateChanged)
    }

    private fun prefetchSpeechChunk(text: String, requestId: Int) {
        val cleanText = text.trim()
        if (cleanText.length !in 18..900) return
        cancelSpeechPrefetch()
        val outputFile = File(cacheDir, "jane-tts-prefetch-$requestId-${UUID.randomUUID()}.mp3")
        val requestBody = JSONObject().put("text", cleanText).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("$API_BASE_URL/v1/tts/stream")
            .post(requestBody)
            .build()
        val call = httpClient.newCall(request)
        speechPrefetchRequestId = requestId
        speechPrefetchText = cleanText
        speechPrefetchFile = outputFile
        speechPrefetchReady = false
        speechPrefetchCall = call
        Thread({
            var completed = false
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("TTS prefetch failed with HTTP ${response.code}")
                    }
                    val audioBody = response.body ?: throw IOException("TTS prefetch returned no audio.")
                    audioBody.byteStream().use { input ->
                        outputFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    completed = outputFile.length() > 0
                }
            } catch (error: Exception) {
                Log.w("JaneVoice", "first_sentence_tts_prefetch_failed", error)
            }
            if (completed && speechPrefetchRequestId == requestId &&
                speechPrefetchCall === call && !isFinishing && !isDestroyed
            ) {
                speechPrefetchCall = null
                speechPrefetchReady = true
                Log.i("JaneVoice", "first_sentence_tts_prefetched chars=${cleanText.length}")
            } else {
                outputFile.delete()
                if (speechPrefetchRequestId == requestId) {
                    speechPrefetchCall = null
                    speechPrefetchRequestId = -1
                    speechPrefetchText = null
                    speechPrefetchFile = null
                    speechPrefetchReady = false
                }
            }
        }, "jane-tts-prefetch").start()
    }

    private fun cancelSpeechPrefetch() {
        speechPrefetchRequestId = -1
        speechPrefetchCall?.cancel()
        speechPrefetchCall = null
        speechPrefetchFile?.delete()
        speechPrefetchFile = null
        speechPrefetchText = null
        speechPrefetchReady = false
    }

    private fun initializeSystemTtsFallback() {
        val fallback = TextToSpeech(this) { status ->
            mainHandler.post {
                val readyTts = fallbackTextToSpeech
                if (status == TextToSpeech.SUCCESS && readyTts != null) {
                    val languageResult = readyTts.setLanguage(Locale.getDefault())
                    fallbackTtsReady = languageResult != TextToSpeech.LANG_MISSING_DATA &&
                        languageResult != TextToSpeech.LANG_NOT_SUPPORTED
                    readyTts.setAudioAttributes(
                        android.media.AudioAttributes.Builder()
                            .setUsage(android.media.AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                } else {
                    fallbackTtsReady = false
                    Log.w("JaneVoice", "system_tts_fallback_unavailable")
                }
            }
        }
        fallbackTextToSpeech = fallback
    }

    private fun speakWithSystemFallback(
        text: String,
        generation: Int,
        onPlaybackStateChanged: (Boolean) -> Unit
    ) {
        if (generation != speechGeneration || isFinishing || isDestroyed) return
        if (text.isBlank()) {
            onPlaybackStateChanged(false)
            return
        }
        val fallback = fallbackTextToSpeech
        if (!fallbackTtsReady || fallback == null) {
            onPlaybackStateChanged(false)
            if (!isFinishing && !isDestroyed) {
                Toast.makeText(
                    this,
                    "Jane's online voice failed and this phone has no ready offline voice. Check your connection.",
                    Toast.LENGTH_LONG
                ).show()
            }
            return
        }
        val fallbackChunks = splitSpeechIntoChunks(text)
        if (fallbackChunks.isEmpty()) {
            onPlaybackStateChanged(false)
            return
        }
        Log.i("JaneVoice", "using_system_tts_fallback chunks=${fallbackChunks.size}")
        val utterancePrefix = "jane-system-fallback-$generation"
        val finalUtteranceId = "$utterancePrefix-${fallbackChunks.lastIndex}"
        fallback.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    if (generation == speechGeneration) onPlaybackStateChanged(true)
                }
            }

            override fun onDone(utteranceId: String?) {
                if (utteranceId == finalUtteranceId) {
                    mainHandler.post {
                        if (generation == speechGeneration) onPlaybackStateChanged(false)
                    }
                }
            }

            override fun onError(utteranceId: String?) {
                mainHandler.post {
                    if (generation == speechGeneration) {
                        fallback.stop()
                        onPlaybackStateChanged(false)
                        if (!isFinishing && !isDestroyed) {
                            Toast.makeText(this@MainActivity, "Jane's offline voice could not play.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        })
        fallbackChunks.forEachIndexed { index, chunk ->
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = fallback.speak(
                chunk,
                queueMode,
                Bundle(),
                "$utterancePrefix-$index"
            )
            if (result == TextToSpeech.ERROR) {
                fallback.stop()
                onPlaybackStateChanged(false)
                if (!isFinishing && !isDestroyed) {
                    Toast.makeText(this, "Jane's offline voice could not start.", Toast.LENGTH_LONG).show()
                }
                return
            }
        }
    }

    private fun splitSpeechIntoChunks(text: String, maxChars: Int = 2600): List<String> {
        val chunks = mutableListOf<String>()
        var remaining = text.trim()
        while (remaining.length > maxChars) {
            val punctuationCut = remaining.lastIndexOfAny(charArrayOf('.', '!', '?', '\n'), maxChars)
            val spaceCut = remaining.lastIndexOf(' ', maxChars)
            val cut = when {
                punctuationCut >= maxChars / 2 -> punctuationCut + 1
                spaceCut >= maxChars / 2 -> spaceCut
                else -> maxChars
            }
            chunks.add(remaining.substring(0, cut).trim())
            remaining = remaining.substring(cut).trim()
        }
        if (remaining.isNotEmpty()) chunks.add(remaining)
        return chunks
    }

    @OptIn(UnstableApi::class)
    private fun playNextSpeechChunk(
        generation: Int,
        onPlaybackStateChanged: (Boolean) -> Unit
    ) {
        if (generation != speechGeneration || isFinishing || isDestroyed) return
        if (pendingSpeechChunks.isEmpty()) {
            onPlaybackStateChanged(false)
            return
        }

        val chunk = pendingSpeechChunks.removeAt(0)
        val prefetchedFile = if (prefetchedPlaybackText == chunk) {
            prefetchedPlaybackText = null
            prefetchedPlaybackFile.also { prefetchedPlaybackFile = null }
        } else null
        val streamStartedAt = SystemClock.elapsedRealtime()
        val streamUri = Uri.parse("$API_BASE_URL/v1/tts/stream")

        mainHandler.post {
            if (generation != speechGeneration || isFinishing || isDestroyed) {
                prefetchedFile?.delete()
                return@post
            }
            try {
                releaseCurrentPlayer()
                val lowLatencyLoadControl = DefaultLoadControl.Builder()
                    .setBufferDurationsMs(500, 10000, 150, 500)
                    .build()
                val mediaSourceFactory = if (prefetchedFile != null) {
                    DefaultMediaSourceFactory(DefaultDataSource.Factory(this@MainActivity))
                } else {
                    DefaultMediaSourceFactory(PostBodyAudioDataSourceFactory(httpClient, chunk))
                }
                val player = ExoPlayer.Builder(this@MainActivity)
                    .setMediaSourceFactory(mediaSourceFactory)
                    .setLoadControl(lowLatencyLoadControl)
                    .setAudioAttributes(
                        androidx.media3.common.AudioAttributes.Builder()
                            .setUsage(C.USAGE_MEDIA)
                            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                            .build(),
                        true
                    )
                    .setHandleAudioBecomingNoisy(true)
                    .build()
                streamPlayer = player
                player.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) {
                        if (isPlaying && generation == speechGeneration &&
                            !isFinishing && !isDestroyed
                        ) {
                            onPlaybackStateChanged(true)
                        }
                    }

                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (playbackState == Player.STATE_READY &&
                            generation == speechGeneration &&
                            !isFinishing && !isDestroyed
                        ) {
                            Log.i(
                                "JaneVoice",
                                "edge_tts_exoplayer_ready elapsed_ms=${SystemClock.elapsedRealtime() - streamStartedAt}"
                            )
                        }
                        if (playbackState == Player.STATE_ENDED) {
                            player.release()
                            prefetchedFile?.delete()
                            if (streamPlayer === player) streamPlayer = null
                            if (generation == speechGeneration) {
                                if (pendingSpeechChunks.isNotEmpty()) {
                                    playNextSpeechChunk(generation, onPlaybackStateChanged)
                                } else {
                                    onPlaybackStateChanged(false)
                                }
                            }
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        Log.w("JaneVoice", "edge_tts_exoplayer_failed", error)
                        val fallbackText = (listOf(chunk) + pendingSpeechChunks).joinToString(" ").trim()
                        pendingSpeechChunks.clear()
                        prefetchedFile?.delete()
                        player.release()
                        if (streamPlayer === player) streamPlayer = null
                        if (generation == speechGeneration) {
                            speakWithSystemFallback(fallbackText, generation, onPlaybackStateChanged)
                        }
                    }
                })
                val mediaItem = if (prefetchedFile != null) {
                    MediaItem.fromUri(Uri.fromFile(prefetchedFile))
                } else {
                    MediaItem.Builder()
                        .setUri(streamUri)
                        .setMimeType(MimeTypes.AUDIO_MPEG)
                        .build()
                }
                player.setMediaItem(mediaItem)
                player.prepare()
                player.playWhenReady = true
            } catch (e: Exception) {
                Log.w("JaneVoice", "edge_tts_stream_setup_failed", e)
                val fallbackText = (listOf(chunk) + pendingSpeechChunks).joinToString(" ").trim()
                pendingSpeechChunks.clear()
                prefetchedFile?.delete()
                releaseCurrentPlayer()
                if (generation == speechGeneration) {
                    speakWithSystemFallback(fallbackText, generation, onPlaybackStateChanged)
                }
            }
        }
    }

    private fun releaseCurrentPlayer() {
        streamPlayer?.let { player ->
            try {
                player.stop()
                player.release()
            } catch (_: Exception) {
            }
        }
        streamPlayer = null
        mediaPlayer?.let { player ->
            try {
                if (player.isPlaying) player.stop()
            } catch (_: Exception) {
            }
            try {
                player.reset()
                player.release()
            } catch (_: Exception) {
            }
        }
        mediaPlayer = null
    }

    private fun stopSpeaking(onPlaybackStateChanged: (Boolean) -> Unit) {
        speechGeneration++
        fallbackTextToSpeech?.stop()
        pendingSpeechChunks.clear()
        bufferedSpeechCall?.cancel()
        bufferedSpeechCall = null
        cancelSpeechPrefetch()
        onPlaybackStateChanged(false)
        releaseCurrentPlayer()
        prefetchedPlaybackFile?.delete()
        prefetchedPlaybackFile = null
        prefetchedPlaybackText = null
    }

    private fun cancelListening() {
        speechRecognitionGeneration += 1
        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null
    }

    private fun startListening(onText: (String) -> Unit, onError: (String) -> Unit) {
        // A user can leave Jane open long enough for Render's free instance to sleep.
        // Warm it as soon as voice input begins, while the user is speaking.
        warmBackend()
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            onError("Speech recognition isn't available on this phone. Check that a speech recognition service is installed.")
            return
        }
        speechRecognitionGeneration += 1
        val recognitionGeneration = speechRecognitionGeneration
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onError(error: Int) {
                    if (recognitionGeneration != speechRecognitionGeneration) return
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "The microphone audio failed. Check the microphone and try again."
                        SpeechRecognizer.ERROR_CLIENT -> "The phone's speech recognizer stopped unexpectedly. Try the microphone again."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Jane doesn't have microphone permission."
                        SpeechRecognizer.ERROR_NETWORK -> "Speech recognition couldn't reach its service. Check your connection."
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition timed out while connecting. Try again."
                        SpeechRecognizer.ERROR_NO_MATCH -> "I couldn't make out the words. Try speaking a little more clearly."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The phone's speech recognizer is busy. Wait a moment and try again."
                        SpeechRecognizer.ERROR_SERVER -> "The speech recognition service returned an error. Try again shortly."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything. Tap the microphone and speak."
                        SpeechRecognizer.ERROR_TOO_MANY_REQUESTS -> "The speech service is receiving too many requests. Wait a moment."
                        else -> "Speech recognition failed (code $error). Check your connection and speech service."
                    }
                    releaseSpeechRecognizer(recognitionGeneration, recognizer)
                    onError(message)
                }
                override fun onResults(results: Bundle?) {
                    if (recognitionGeneration != speechRecognitionGeneration) return
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val spoken = matches?.firstOrNull()
                    releaseSpeechRecognizer(recognitionGeneration, recognizer)
                    if (!spoken.isNullOrBlank()) onText(spoken)
                    else onError("I didn't catch that. Try again.")
                }
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
            }
            try {
                recognizer.startListening(intent)
            } catch (e: Exception) {
                releaseSpeechRecognizer(recognitionGeneration, recognizer)
                onError("I couldn't start speech recognition: " + (e.localizedMessage ?: "unknown error") + ".")
            }
        }
    }

    private fun releaseSpeechRecognizer(generation: Int, recognizer: SpeechRecognizer) {
        if (generation != speechRecognitionGeneration || speechRecognizer !== recognizer) return
        speechRecognizer = null
        try {
            recognizer.destroy()
        } catch (_: Exception) {
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (
            intent.getBooleanExtra(EXTRA_LAUNCHED_AS_ASSISTANT, false) ||
            intent.action == Intent.ACTION_ASSIST
        ) {
            AssistantLaunchEvents.channel.trySend(Unit)
        }
    }

    override fun onDestroy() {
        cancelListening()
        stopSpeaking { }
        fallbackTextToSpeech?.stop()
        fallbackTextToSpeech?.shutdown()
        fallbackTextToSpeech = null
        fallbackTtsReady = false
        super.onDestroy()
    }
}

@Composable
private fun JaneAppRoot(
    startVoiceInput: Boolean,
    onSpeak: (String, (Boolean) -> Unit) -> Unit,
    onListen: ((String) -> Unit, (String) -> Unit) -> Unit,
    onCancelListening: () -> Unit,
    onStopSpeaking: ((Boolean) -> Unit) -> Unit,
    onPrefetchSpeech: (String, Int) -> Unit
) {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("jane_preferences", android.content.Context.MODE_PRIVATE)
    }
    val auth = remember { FirebaseAuth.getInstance() }
    var authUser by remember { mutableStateOf(auth.currentUser) }
    // A persisted anonymous session is retired at every cold app start.
    // Registered accounts remain signed in normally.
    var resettingGuestSession by remember { mutableStateOf(auth.currentUser?.isAnonymous == true) }
    var authReady by remember { mutableStateOf(auth.currentUser != null && auth.currentUser?.isAnonymous != true) }
    var authError by remember { mutableStateOf("") }
    // Consume the system-assistant launch once. A later account switch must
    // not reopen voice or unexpectedly request the microphone again.
    var assistantLaunchReady by remember { mutableStateOf(false) }
    var assistantLaunchConsumed by remember { mutableStateOf(false) }
    var introCompleted by remember {
        mutableStateOf(preferences.getBoolean("intro_completed", false))
    }

    DisposableEffect(auth) {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            val current = firebaseAuth.currentUser
            authUser = current
            if (current != null) {
                if (current.isAnonymous && resettingGuestSession) {
                    authReady = false
                } else {
                    authReady = true
                    authError = ""
                }
            } else {
                // Firebase briefly emits a null user during sign-out/sign-in
                // transitions. Treat that as a normal loading state, not an error.
                authReady = false
            }
        }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(authUser?.uid, introCompleted) {
        if (startVoiceInput && !assistantLaunchConsumed && authUser != null && introCompleted) {
            assistantLaunchReady = true
            withFrameNanos { }
            assistantLaunchConsumed = true
        }
    }

    LaunchedEffect(Unit) {
        val existingUser = auth.currentUser
        if (existingUser?.isAnonymous == true) {
            // Guest conversations are temporary. Clear this device's previous
            // guest cache and retire the previous anonymous Firebase identity.
            resettingGuestSession = true
            authReady = false
            preferences.edit()
                .remove("chat_sessions")
                .remove("chat_owner_uid")
                .remove("chat_owner_is_anonymous")
                .remove("chat_sessions_${existingUser.uid}")
                .remove("last_guest_chat_backup")
                .apply()

            JaneFirebase.deleteGuestAccount { deleted, deleteError ->
                fun startFreshGuest() {
                    JaneFirebase.ensureGuest { user, error ->
                        resettingGuestSession = false
                        if (error != null) {
                            authError = error.localizedMessage ?: "Jane couldn't start a fresh guest session."
                            authReady = false
                        } else if (user != null) {
                            authUser = user
                            authReady = true
                            authError = ""
                        }
                    }
                }
                if (!deleted) {
                    // Never hold the app hostage when cleanup is offline. Local
                    // guest data is already cleared; the old cloud identity is
                    // signed out and remote cleanup can be retried separately.
                    android.util.Log.w("JaneFirebase", "previous_guest_cleanup_incomplete", deleteError)
                    auth.signOut()
                }
                startFreshGuest()
            }
        } else if (existingUser == null) {
            JaneFirebase.ensureGuest { user, error ->
                resettingGuestSession = false
                if (error != null) {
                    authError = error.localizedMessage ?: "Jane couldn't start a guest session."
                    authReady = false
                } else if (user != null) {
                    authUser = user
                    authReady = true
                    authError = ""
                }
            }
        } else {
            authUser = existingUser
            authReady = true
            authError = ""
        }
    }

    if (!authReady || authUser == null) {
        Surface(
            modifier = Modifier.fillMaxSize().safeDrawingPadding(),
            color = Color(0xFF080D18)
        ) {
            Box(
                modifier = Modifier.fillMaxSize().padding(30.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    RobotCompanion(listening = false, thinking = authError.isBlank())
                    Text(
                        if (authError.isBlank()) "Getting Jane ready" else "We hit a small connection problem",
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (authError.isBlank())
                            "Securing your session. This should only take a moment."
                        else
                            "Jane couldn't finish setting up your session. Check your internet connection and try again.",
                        color = Color(0xFF9BAABD),
                        fontSize = 13.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        lineHeight = 20.sp
                    )
                    if (authError.isBlank()) {
                        androidx.compose.material3.CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Color(0xFF75C9FF),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Button(
                            onClick = {
                                authError = ""
                                authReady = false
                                JaneFirebase.ensureGuest { user, error ->
                                    if (error != null) {
                                        android.util.Log.w("JaneAuth", "guest_session_retry_failed", error)
                                        authError = "Jane couldn't reconnect just yet. Please check your connection and try again."
                                    } else if (user != null) {
                                        authUser = user
                                        authReady = true
                                        authError = ""
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF176A9A))
                        ) { Text("TRY AGAIN") }
                    }
                }
            }
        }
    } else if (introCompleted && authUser != null && !authUser!!.isAnonymous && !authUser!!.isEmailVerified) {
        JaneAccountScreen(
            user = authUser!!,
            onBack = { },
            onAccountChanged = {
                val verifiedUser = auth.currentUser
                verifiedUser?.reload()?.addOnCompleteListener { reloadTask ->
                    if (reloadTask.isSuccessful) {
                        // Firebase ID tokens cache email_verified. Force a fresh
                        // token after verification so the backend sees the new claim.
                        verifiedUser.getIdToken(true).addOnCompleteListener { tokenTask ->
                            if (tokenTask.isSuccessful) {
                                authUser = auth.currentUser
                            } else {
                                authError = tokenTask.exception?.localizedMessage
                                    ?: "Email verified, but Jane couldn't refresh your secure session. Reopen Jane and try again."
                            }
                        }
                    } else {
                        authError = reloadTask.exception?.localizedMessage
                            ?: "Jane couldn't refresh your verified account. Try again."
                    }
                }
            },
            onAccountDeleted = { authUser = auth.currentUser }
        )
    } else if (introCompleted) {
        androidx.compose.runtime.key(authUser!!.uid) {
            JaneChatScreen(
            startVoiceInput = startVoiceInput && assistantLaunchReady,
            onSpeak = onSpeak,
            onListen = onListen,
            onCancelListening = onCancelListening,
            onStopSpeaking = onStopSpeaking,
            onPrefetchSpeech = onPrefetchSpeech,
            authUser = authUser!!,
            onAccountDeleted = {
                // Deleting an account also stops the independent microphone service.
                context.stopService(Intent(context, WakeWordService::class.java))
                authReady = false
                authError = ""
                JaneFirebase.ensureGuest { user, error ->
                    if (error != null) {
                        authError = error.localizedMessage
                            ?: "Account deleted, but Jane couldn't start a new guest session."
                    } else if (user != null) {
                        authUser = user
                        authReady = true
                        authError = ""
                    }
                }
            }
            )
        }
    } else {
        JaneWelcomeScreen(
            onContinue = {
                preferences.edit().putBoolean("intro_completed", true).apply()
                introCompleted = true
            }
        )
    }
}

@Composable
private fun JaneWelcomeScreen(onContinue: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize().safeDrawingPadding(),
        color = Color(0xFF080D14)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 30.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                "JANE",
                color = Color.White,
                fontSize = 31.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 8.sp
            )
            Text(
                "PERSONAL AI ASSISTANT",
                color = Color(0xFF8296AA),
                fontSize = 9.sp,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(30.dp))
            RobotCompanion(listening = false, thinking = false)
            Spacer(Modifier.height(22.dp))
            Text(
                "Hello there",
                color = Color(0xFFF3F6FA),
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "I'm Jane, your personal assistant.",
                color = Color(0xFF62C8FF),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "I'm here to help you find answers, think through ideas and get things done. Talk to me naturally or send a message whenever you need me.",
                color = Color(0xFF9BAABD),
                fontSize = 14.sp,
                lineHeight = 22.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(34.dp))
            Button(
                onClick = onContinue,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF168BFF),
                    contentColor = Color(0xFF17110D)
                )
            ) {
                Text(
                    "LET'S GET STARTED",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.2.sp
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "READY WHEN YOU ARE",
                color = Color(0xFF536579),
                fontSize = 9.sp,
                letterSpacing = 2.sp
            )
        }
    }
}

@Composable
private fun JaneChatScreen(
    startVoiceInput: Boolean,
    onSpeak: (String, (Boolean) -> Unit) -> Unit,
    onListen: ((String) -> Unit, (String) -> Unit) -> Unit,
    onCancelListening: () -> Unit,
    onStopSpeaking: ((Boolean) -> Unit) -> Unit,
    onPrefetchSpeech: (String, Int) -> Unit,
    authUser: FirebaseUser,
    onAccountDeleted: () -> Unit
) {
    val context = LocalContext.current
    val preferences = remember {
        context.getSharedPreferences("jane_preferences", android.content.Context.MODE_PRIVATE)
    }
    val assistantRoleManager = if (android.os.Build.VERSION.SDK_INT >= 29) {
        context.getSystemService(android.app.role.RoleManager::class.java)
    } else null
    var isDefaultAssistant by remember {
        mutableStateOf(
            assistantRoleManager?.isRoleHeld(android.app.role.RoleManager.ROLE_ASSISTANT) == true
        )
    }
    val assistantRoleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        isDefaultAssistant = assistantRoleManager?.isRoleHeld(
            android.app.role.RoleManager.ROLE_ASSISTANT
        ) == true
        if (isDefaultAssistant) {
            Toast.makeText(context, "Jane is now your default assistant.", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(context, "Android did not assign the assistant role. Opening Default apps settings instead.", Toast.LENGTH_LONG).show()
            openAssistantSettings(context)
        }
    }
    var notificationAccess by remember {
        mutableStateOf(JaneNotificationListener.hasNotificationAccess(context))
    }
    var notificationContextEnabled by remember {
        mutableStateOf(preferences.getBoolean("notification_context_enabled", false))
    }
    val notificationSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        notificationAccess = JaneNotificationListener.hasNotificationAccess(context)
        if (notificationAccess) {
            notificationContextEnabled = true
            preferences.edit().putBoolean("notification_context_enabled", true).apply()
            Toast.makeText(context, "Notification access granted. Sharing with Jane is now ON.", Toast.LENGTH_LONG).show()
        } else {
            notificationContextEnabled = false
            preferences.edit().putBoolean("notification_context_enabled", false).apply()
        }
    }

    var wakeWordActive by remember { mutableStateOf(WakeWordService.isRunning) }
    var wakeWordStarting by remember { mutableStateOf(false) }
    var overlayActive by remember { mutableStateOf(FloatingRobotService.isRunning) }

    // Some Android/OEM Settings screens do not reliably deliver a useful
    // activity result when the user changes notification-listener access.
    // Recheck both system permissions whenever Jane returns to the foreground.
    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val previouslyHadAccess = notificationAccess
                val hasAccess = JaneNotificationListener.hasNotificationAccess(context)
                notificationAccess = hasAccess
                if (!hasAccess) {
                    notificationContextEnabled = false
                    preferences.edit().putBoolean("notification_context_enabled", false).apply()
                } else if (!previouslyHadAccess) {
                    // The user has just granted access in Android Settings.
                    // Enable sharing on this first successful return to Jane.
                    notificationContextEnabled = true
                    preferences.edit().putBoolean("notification_context_enabled", true).apply()
                    Toast.makeText(context, "Notification access granted. Sharing with Jane is now ON.", Toast.LENGTH_LONG).show()
                } else {
                    notificationContextEnabled = preferences.getBoolean("notification_context_enabled", false)
                }
                isDefaultAssistant = assistantRoleManager?.isRoleHeld(
                    android.app.role.RoleManager.ROLE_ASSISTANT
                ) == true
                val serviceIsListening = WakeWordService.isRunning
                wakeWordActive = serviceIsListening
                if (serviceIsListening) wakeWordStarting = false
                overlayActive = FloatingRobotService.isRunning
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }
    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(context)) {
            context.startForegroundService(Intent(context, FloatingRobotService::class.java))
            overlayActive = true
        }
    }
    val chatSessions = remember(authUser.uid) {
        mutableStateListOf<ChatSession>().apply {
            val storedOwner = preferences.getString("chat_owner_uid", null)
            // Keep unowned legacy history only for the first anonymous guest.
            // A different registered or guest UID starts with an empty visible cache.
            val mayRestoreStoredHistory = storedOwner == authUser.uid ||
                (storedOwner == null && authUser.isAnonymous)
            val stored = if (mayRestoreStoredHistory) {
                preferences.getString("chat_sessions", "[]") ?: "[]"
            } else "[]"
            try {
                val array = JSONArray(stored)
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val savedMessages = item.optJSONArray("messages") ?: JSONArray()
                    val parsedMessages = mutableListOf<ChatMessage>()
                    for (j in 0 until savedMessages.length()) {
                        val saved = savedMessages.optJSONObject(j) ?: continue
                        val role = saved.optString("role")
                        val content = saved.optString("content")
                        if (role in setOf("user", "assistant") && content.isNotBlank()) {
                            parsedMessages.add(ChatMessage(role, content))
                        }
                    }
                    if (parsedMessages.isNotEmpty()) {
                        add(ChatSession(
                            item.optString("id", UUID.randomUUID().toString()),
                            item.optString("title", "Conversation"),
                            parsedMessages,
                            item.optLong("updatedAt", 0L)
                        ))
                    }
                }
                sortByDescending { it.updatedAt }
            } catch (_: Exception) {
                clear()
            }
        }
    }
    var activeChatId by remember(authUser.uid) { mutableStateOf(chatSessions.firstOrNull()?.id ?: UUID.randomUUID().toString()) }
    val messages = remember(authUser.uid) {
        mutableStateListOf<ChatMessage>().apply {
            chatSessions.firstOrNull()?.messages?.let { addAll(it) }
        }
    }
    var showHome by remember(authUser.uid) { mutableStateOf(messages.isEmpty()) }
    var showAccount by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    var pendingScreenImage by remember { mutableStateOf<String?>(null) }
    var pendingFileContext by remember { mutableStateOf<String?>(null) }
    val screenCaptureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val captureData = result.data
        if (result.resultCode == android.app.Activity.RESULT_OK && captureData != null) {
            ScreenCaptureStore.onCaptured = { bytes ->
                pendingScreenImage = Base64.encodeToString(bytes, Base64.NO_WRAP)
                messages.add(ChatMessage("assistant", "Captured one screen image. Ask me about it; it will be shared with your next message."))
            }
            ScreenCaptureStore.onFailed = {
                messages.add(ChatMessage("assistant", "I couldn't capture the screen. Nothing was shared."))
            }
            val serviceIntent = Intent(context, JaneScreenCaptureService::class.java)
                .putExtra(JaneScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                .putExtra(JaneScreenCaptureService.EXTRA_RESULT_DATA, captureData)
            try {
                if (android.os.Build.VERSION.SDK_INT >= 26) context.startForegroundService(serviceIntent)
                else context.startService(serviceIntent)
            } catch (_: Exception) {
                ScreenCaptureStore.onFailed?.invoke()
            }
        } else {
            messages.add(ChatMessage("assistant", "Screen sharing was cancelled. Nothing was captured."))
        }
    }
    var dialAfterContactPick by remember { mutableStateOf(false) }
    var smsAfterContactPickMessage by remember { mutableStateOf<String?>(null) }
    var whatsappAfterContactPickMessage by remember { mutableStateOf<String?>(null) }
    val contactPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val contactUri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && contactUri != null) {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selected = try {
                context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val name = cursor.getString(0).orEmpty()
                        val number = cursor.getString(1).orEmpty()
                        name to number
                    } else null
                }
            } catch (_: Exception) { null }
            if (selected != null) {
                val (name, number) = selected
                val whatsappMessage = whatsappAfterContactPickMessage
                val smsMessage = smsAfterContactPickMessage
                if (whatsappMessage != null && number.isNotBlank()) {
                    try {
                        var digits = number.filter { it.isDigit() }
                        if (digits.length == 11 && digits.startsWith("0")) digits = "234" + digits.drop(1)
                        if (digits.length < 7) throw IllegalArgumentException("Invalid WhatsApp number")
                        val whatsappPackage = listOf("com.whatsapp", "com.whatsapp.w4b")
                            .firstOrNull { packageName ->
                                context.packageManager.getLaunchIntentForPackage(packageName) != null
                            } ?: throw IllegalStateException("WhatsApp is not installed")

                        // Try WhatsApp's api.whatsapp.com deep link first, then
                        // the shorter wa.me form. Some Android builds resolve one
                        // host more reliably than the other.
                        val whatsappUris = listOf(
                            Uri.parse("https://api.whatsapp.com/send")
                                .buildUpon()
                                .appendQueryParameter("phone", digits)
                                .appendQueryParameter("text", whatsappMessage)
                                .build(),
                            Uri.parse("https://wa.me/$digits")
                                .buildUpon()
                                .appendQueryParameter("text", whatsappMessage)
                                .build()
                        )
                        var openedWhatsApp = false
                        for (whatsappUri in whatsappUris) {
                            try {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, whatsappUri).setPackage(whatsappPackage)
                                )
                                openedWhatsApp = true
                                break
                            } catch (_: Exception) {
                                // Try the alternate supported WhatsApp link format.
                            }
                        }
                        if (!openedWhatsApp) {
                            throw IllegalStateException("WhatsApp could not open the selected chat")
                        }
                        messages.add(ChatMessage("assistant", "I've prepared your WhatsApp message for $name. Check the chat and tap Send when you're ready."))
                    } catch (_: Exception) {
                        messages.add(ChatMessage("assistant", "I found $name, but couldn't open WhatsApp with the drafted message. Check that WhatsApp is installed and that the contact has a WhatsApp account."))
                    }
                } else if (smsMessage != null && number.isNotBlank()) {
                    try {
                        val smsIntent = Intent(
                            Intent.ACTION_SENDTO,
                            Uri.parse("smsto:${Uri.encode(number)}")
                        ).putExtra("sms_body", smsMessage)
                        context.startActivity(smsIntent)
                        messages.add(ChatMessage("assistant", "I've prepared the message for $name. Review it and tap Send."))
                    } catch (_: Exception) {
                        messages.add(ChatMessage("assistant", "I found $name, but couldn't open the SMS composer."))
                    }
                } else if (dialAfterContactPick && number.isNotBlank()) {
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(number)}")))
                        messages.add(ChatMessage("assistant", "Opening the dialler for $name. You decide whether to place the call."))
                    } catch (_: Exception) {
                        messages.add(ChatMessage("assistant", "I found $name, but couldn't open the dialler."))
                    }
                } else {
                    messages.add(ChatMessage("assistant", if (number.isBlank()) "Selected $name, but no phone number was available." else "Selected $name: $number"))
                }
            } else {
                messages.add(ChatMessage("assistant", "I couldn't read that contact. Try selecting it again."))
            }
        }
        dialAfterContactPick = false
        smsAfterContactPickMessage = null
        whatsappAfterContactPickMessage = null
    }
    var readSelectedTextFile by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val fileUri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && fileUri != null) {
            val displayName = try {
                context.contentResolver.query(fileUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            } catch (_: Exception) { null }
            val label = displayName ?: "unnamed file"
            if (readSelectedTextFile) {
                readSelectedTextFile = false
                val mimeType = context.contentResolver.getType(fileUri).orEmpty()
                val extension = label.substringAfterLast('.', "").lowercase(Locale.ROOT)
                val textLike = mimeType.startsWith("text/") ||
                    mimeType in setOf("application/json", "application/xml", "application/csv") ||
                    extension in setOf("txt", "md", "csv", "json", "xml", "log")
                if (!textLike) {
                    messages.add(ChatMessage("assistant", "I can read plain-text, Markdown, CSV, JSON, XML and log files for now. I can't extract this file type yet."))
                } else {
                    try {
                        val contents = context.contentResolver.openInputStream(fileUri)?.use { stream ->
                            val reader = java.io.BufferedReader(java.io.InputStreamReader(stream, Charsets.UTF_8))
                            val output = StringBuilder()
                            val buffer = CharArray(4096)
                            while (output.length < 50000) {
                                val count = reader.read(buffer, 0, minOf(buffer.size, 50000 - output.length))
                                if (count < 0) break
                                output.append(buffer, 0, count)
                            }
                            output.toString()
                        }.orEmpty()
                        if (contents.isBlank()) {
                            messages.add(ChatMessage("assistant", "$label appears to be empty or unreadable."))
                        } else {
                            pendingFileContext = contents
                            messages.add(ChatMessage("assistant", "I've read up to 50,000 characters from $label. Ask me to summarize or inspect it; the text will be shared with your next message."))
                        }
                    } catch (_: Exception) {
                        messages.add(ChatMessage("assistant", "I couldn't read $label. Check that it's a text file and try again."))
                    }
                }
            } else {
                try {
                    val mimeType = context.contentResolver.getType(fileUri) ?: "*/*"
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(fileUri, mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(viewIntent)
                    messages.add(ChatMessage("assistant", "Opening $label in a compatible app. Android only shared the file you selected."))
                } catch (_: Exception) {
                    messages.add(ChatMessage("assistant", "I selected $label, but no compatible app could open it."))
                }
            }
        } else {
            readSelectedTextFile = false
        }
    }
    var input by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf("chat") }
    var busy by remember { mutableStateOf(false) }
    var listening by remember { mutableStateOf(false) }
    var speaking by remember { mutableStateOf(false) }
    var activeChatCall by remember { mutableStateOf<Call?>(null) }
    var chatRequestGeneration by remember { mutableStateOf(0) }
    var streamingMessageIndex by remember { mutableStateOf(-1) }
    var cancelPendingChatAction: (() -> Unit)? = null
    val profileInitial = (authUser.displayName?.firstOrNull() ?: authUser.email?.firstOrNull() ?: if (authUser.isAnonymous) 'G' else '?').uppercaseChar()
    var voiceScreen by remember { mutableStateOf(false) }
    var lastVoiceUser by remember { mutableStateOf("") }
    var lastVoiceReply by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf("") }
    var pendingTaskActions by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var taskStepIndex by remember { mutableStateOf(0) }
    var taskExecutionStarted by remember { mutableStateOf(false) }
    var taskStepStatus by remember { mutableStateOf("") }

    fun persistCurrentChat() {
        if (messages.isEmpty()) return
        val firstUserMessage = messages.firstOrNull { it.role == "user" }?.content.orEmpty()
        val title = firstUserMessage.replace("\\s+".toRegex(), " ").take(52).ifBlank { "Conversation" }
        val session = ChatSession(activeChatId, title, messages.toList(), System.currentTimeMillis())
        val existingIndex = chatSessions.indexOfFirst { it.id == activeChatId }
        if (existingIndex >= 0) chatSessions[existingIndex] = session else chatSessions.add(0, session)
        chatSessions.sortByDescending { it.updatedAt }
        while (chatSessions.size > 30) chatSessions.removeAt(chatSessions.lastIndex)
        val stored = JSONArray()
        chatSessions.forEach { item ->
            val savedMessages = JSONArray()
            item.messages.forEach { message ->
                savedMessages.put(JSONObject().put("role", message.role).put("content", message.content))
            }
            stored.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("updatedAt", item.updatedAt)
                    .put("messages", savedMessages)
            )
        }
        // Guest conversations stay in memory only. Registered accounts keep
        // their local cache and cloud sync.
        if (!authUser.isAnonymous) {
            preferences.edit().putString("chat_sessions", stored.toString()).apply()
        }
        if (!authUser.isAnonymous && preferences.getString("chat_owner_uid", null) == authUser.uid) {
            JaneFirebase.saveConversation(
                authUser.uid,
                JaneCloudConversation(
                    id = session.id,
                    title = session.title,
                    messages = session.messages.map { JaneCloudMessage(it.role, it.content) },
                    updatedAt = session.updatedAt
                )
            )
        } else {
            Log.i("JaneFirebase", "conversation_save_skipped_until_account_ownership_is_ready")
        }
    }

    LaunchedEffect(authUser.uid) {
        val accountUid = authUser.uid
        val previousOwner = preferences.getString("chat_owner_uid", null)
        if (previousOwner == null && authUser.isAnonymous) {
            preferences.edit()
                .putString("chat_owner_uid", authUser.uid)
                .putBoolean("chat_owner_is_anonymous", true)
                .apply()
        } else if (previousOwner != authUser.uid) {
            // Keep the previous account's local cache separate; never expose it to another account.
            val previousChats = preferences.getString("chat_sessions", "[]") ?: "[]"
            val previousWasGuest = preferences.getBoolean("chat_owner_is_anonymous", false)
            val editor = preferences.edit()
            if (!previousOwner.isNullOrBlank()) {
                editor.putString("chat_sessions_$previousOwner", previousChats)
            }
            if (previousWasGuest) editor.remove("last_guest_chat_backup")
            val accountCache = preferences.getString("chat_sessions_${authUser.uid}", null)
            val restoredJson = if (authUser.isAnonymous) "[]" else (accountCache ?: "[]")
            chatSessions.clear()
            chatSessions.addAll(parseSavedChatSessions(restoredJson))
            messages.clear()
            activeChatId = chatSessions.firstOrNull()?.id ?: UUID.randomUUID().toString()
            showHome = true
            editor.putString("chat_owner_uid", authUser.uid)
                .putBoolean("chat_owner_is_anonymous", authUser.isAnonymous)
            if (authUser.isAnonymous) editor.remove("chat_sessions")
            else editor.putString("chat_sessions", restoredJson)
            editor.apply()
        } else if (previousOwner == null) {
            // A first-time registered login must not inherit unowned local guest data.
            chatSessions.clear()
            messages.clear()
            activeChatId = UUID.randomUUID().toString()
            showHome = true
            preferences.edit()
                .putString("chat_sessions", "[]")
                .putString("chat_owner_uid", authUser.uid)
                .putBoolean("chat_owner_is_anonymous", false)
                .apply()
        }

        if (!authUser.isAnonymous) JaneFirebase.loadConversations(accountUid) { cloudConversations, error ->
            // Firestore callbacks can finish after a fast account switch. Never merge
            // another account's late response into the currently visible chat list.
            if (FirebaseAuth.getInstance().currentUser?.uid != accountUid) return@loadConversations
            if (error != null) {
                Log.w("JaneFirebase", "conversation_load_failed", error)
            } else {
                cloudConversations.orEmpty().forEach { cloud ->
                    val restored = ChatSession(
                        cloud.id,
                        cloud.title,
                        cloud.messages.map { ChatMessage(it.role, it.content) },
                        cloud.updatedAt
                    )
                    val existingIndex = chatSessions.indexOfFirst { it.id == restored.id }
                    if (existingIndex < 0) chatSessions.add(restored)
                    else if (restored.updatedAt > chatSessions[existingIndex].updatedAt) {
                        chatSessions[existingIndex] = restored
                    }
                }
                chatSessions.sortByDescending { it.updatedAt }
                while (chatSessions.size > 30) chatSessions.removeAt(chatSessions.lastIndex)
                val storedCloud = JSONArray()
                chatSessions.forEach { item ->
                    val savedMessages = JSONArray()
                    item.messages.forEach { message ->
                        savedMessages.put(JSONObject().put("role", message.role).put("content", message.content))
                    }
                    storedCloud.put(
                        JSONObject().put("id", item.id)
                            .put("title", item.title)
                            .put("updatedAt", item.updatedAt)
                            .put("messages", savedMessages)
                    )
                }
                preferences.edit().putString("chat_sessions", storedCloud.toString()).apply()
            }
        }
    }

    fun startNewChat() {
        cancelPendingChatAction?.invoke()
        persistCurrentChat()
        activeChatId = UUID.randomUUID().toString()
        messages.clear()
        lastVoiceUser = ""
        lastVoiceReply = ""
        pendingScreenImage = null
        pendingFileContext = null
        showHome = true
        voiceScreen = false
        drawerScope.launch { drawerState.close() }
    }

    fun openSavedChat(session: ChatSession) {
        cancelPendingChatAction?.invoke()
        activeChatId = session.id
        messages.clear()
        messages.addAll(session.messages)
        showHome = false
        voiceScreen = false
        lastVoiceUser = ""
        lastVoiceReply = ""
        drawerScope.launch { drawerState.close() }
    }

    fun executeDeviceAction(action: JSONObject): String {
        val args = action.optJSONObject("arguments") ?: JSONObject()
        return when (action.optString("name")) {
            "open_app" -> {
                val appName = args.optString("app_name").trim()
                when (val lookup = findLaunchableApp(context.packageManager, appName)) {
                    is AppLaunchLookup.Found -> {
                        val app = lookup.app
                        try {
                            val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
                            if (launchIntent == null) "I found ${app.label}, but Android didn't provide a launch action for it."
                            else {
                                context.startActivity(launchIntent)
                                "Opening ${app.label}."
                            }
                        } catch (_: Exception) {
                            "I couldn't open ${app.label}. Android blocked the launch."
                        }
                    }
                    is AppLaunchLookup.Ambiguous -> "I found more than one match: ${lookup.apps.joinToString(", ") { it.label }}. Which one did you mean?"
                    AppLaunchLookup.NotFound -> "I couldn't find an installed app called \"$appName\"."
                }
            }
            "open_contacts" -> {
                dialAfterContactPick = false
                smsAfterContactPickMessage = null
                whatsappAfterContactPickMessage = null
                contactPicker.launch(Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE))
                "Choose a contact. I’ll only receive the details you select."
            }
            "dial_contact" -> {
                smsAfterContactPickMessage = null
                whatsappAfterContactPickMessage = null
                dialAfterContactPick = true
                contactPicker.launch(Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE))
                "Choose the contact. I’ll open the dialler with their number; you still place the call."
            }
            "open_file" -> {
                readSelectedTextFile = false
                filePicker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                })
                "Choose a file. Android will grant access only to the file you select."
            }
            "read_text_file" -> {
                pendingFileContext = null
                readSelectedTextFile = true
                filePicker.launch(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                })
                "Choose a text-based file. I'll read only the file you select, up to 50,000 characters."
            }
            "set_alarm" -> {
                val hour = args.optInt("hour", -1)
                val minute = args.optInt("minute", -1)
                if (hour !in 0..23 || minute !in 0..59) {
                    "I couldn't use that alarm time. Tell me the time again."
                } else {
                    try {
                        val intent = Intent(AlarmClock.ACTION_SET_ALARM)
                            .putExtra(AlarmClock.EXTRA_HOUR, hour)
                            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label", "Jane alarm"))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        context.startActivity(intent)
                        "Opening Clock to set the alarm. Confirm it there; I won't pretend it's saved before Android says so."
                    } catch (error: Exception) {
                        Log.e("JaneDeviceAction", "ACTION_SET_ALARM failed for $hour:$minute", error)
                        "Android couldn't pass the alarm request to a Clock app. Check that your Clock app is installed and updated, then try again."
                    }
                }
            }
            "set_timer" -> {
                val seconds = args.optInt("seconds", -1)
                if (seconds !in 1..86400) {
                    "That timer duration isn't valid. Try a duration between one second and 24 hours."
                } else {
                    try {
                        val intent = Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label", ""))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        context.startActivity(intent)
                        "Opening Clock to set a $seconds-second timer. Confirm it there."
                    } catch (_: Exception) {
                        "I couldn't find a Clock app that accepts timer requests."
                    }
                }
            }
            "compose_whatsapp_to_contact" -> {
                val message = args.optString("message").trim()
                if (message.isBlank()) {
                    "I need the message before I can prepare a WhatsApp draft."
                } else {
                    whatsappAfterContactPickMessage = message
                    smsAfterContactPickMessage = null
                    dialAfterContactPick = false
                    contactPicker.launch(Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE))
                    "Choose the contact. I'll open their WhatsApp chat with the message filled in. You decide whether to send it."
                }
            }
            "compose_sms_to_contact" -> {
                val message = args.optString("message").trim()
                if (message.isBlank()) {
                    "I need the message before I can prepare the text."
                } else {
                    smsAfterContactPickMessage = message
                    whatsappAfterContactPickMessage = null
                    dialAfterContactPick = false
                    contactPicker.launch(Intent(Intent.ACTION_PICK).setType(ContactsContract.CommonDataKinds.Phone.CONTENT_TYPE))
                    "Choose the recipient. I'll prepare the message in your SMS app; you decide whether to send it."
                }
            }
            "compose_sms" -> {
                val phoneNumber = args.optString("phone_number").trim()
                val message = args.optString("message").trim()
                if (phoneNumber.length < 3 || message.isBlank()) {
                    "I need a valid phone number and message before opening the SMS composer."
                } else {
                    try {
                        val intent = Intent(
                            Intent.ACTION_SENDTO,
                            Uri.parse("smsto:${Uri.encode(phoneNumber)}")
                        ).putExtra("sms_body", message)
                        context.startActivity(intent)
                        "I've prepared the text in your messaging app. Review it and tap Send when you're ready."
                    } catch (_: Exception) {
                        "I couldn't open an SMS app on this phone."
                    }
                }
            }
            "compose_email" -> {
                val email = args.optString("email").trim()
                val subject = args.optString("subject")
                val body = args.optString("body")
                if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() || body.isBlank()) {
                    "I need a valid email address and message before opening the email composer."
                } else {
                    try {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "message/rfc822"
                            putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                            putExtra(Intent.EXTRA_SUBJECT, subject)
                            putExtra(Intent.EXTRA_TEXT, body)
                        }
                        context.startActivity(Intent.createChooser(intent, "Send email with"))
                        "I've prepared the email with its recipient, subject and message. Review it in your email app and tap Send yourself."
                    } catch (_: Exception) {
                        "I couldn't open an email app on this phone."
                    }
                }
            }
            "create_calendar_event" -> {
                val title = args.optString("title").trim()
                if (title.isBlank()) {
                    "I need a title before I can open a calendar event."
                } else {
                    try {
                        val intent = Intent(Intent.ACTION_INSERT)
                            .setData(CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, title)
                        fun parseEventTime(raw: String): Long? {
                            val value = raw.trim()
                            if (value.isBlank()) return null
                            val zone = java.time.ZoneId.systemDefault()
                            return try {
                                java.time.OffsetDateTime.parse(value).toInstant().toEpochMilli()
                            } catch (_: Exception) {
                                try {
                                    java.time.Instant.parse(value).toEpochMilli()
                                } catch (_: Exception) {
                                    try {
                                        java.time.LocalDateTime.parse(value).atZone(zone).toInstant().toEpochMilli()
                                    } catch (_: Exception) {
                                        try {
                                            java.time.LocalDate.parse(value).atStartOfDay(zone).toInstant().toEpochMilli()
                                        } catch (_: Exception) { null }
                                    }
                                }
                            }
                        }
                        val startAt = args.optString("start_at").trim()
                        val endAt = args.optString("end_at").trim()
                        if (startAt.isBlank()) {
                            return "I need the event date and start time before I can prepare it."
                        }
                        val startMillis = parseEventTime(startAt)
                            ?: return "I couldn't understand the event start date or time. Please give me a clear date and time."
                        val parsedEndMillis = if (endAt.isBlank()) null else parseEventTime(endAt)
                        if (endAt.isNotBlank() && parsedEndMillis == null) {
                            return "I couldn't understand the event end time. Please give me a valid end date and time."
                        }
                        val endMillis = parsedEndMillis ?: (startMillis + 60L * 60L * 1000L)
                        if (endMillis <= startMillis) {
                            return "The event end time must be later than its start time."
                        }
                        intent.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
                        intent.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
                        val location = args.optString("location").trim()
                        val description = args.optString("description").trim()
                        if (location.isNotBlank()) intent.putExtra(CalendarContract.Events.EVENT_LOCATION, location)
                        if (description.isNotBlank()) intent.putExtra(CalendarContract.Events.DESCRIPTION, description)
                        intent.putExtra(CalendarContract.Events.AVAILABILITY, CalendarContract.Events.AVAILABILITY_BUSY)
                        context.startActivity(intent)
                        "Opening your calendar event editor with the details I could prepare. Review them and save the event there."
                    } catch (_: Exception) {
                        "I couldn't open the calendar event editor. Check the date and time and try again."
                    }
                }
            }
            else -> "I understood the request, but that device action isn't supported yet."
        }
    }

    fun describeDeviceAction(action: JSONObject): String {
        val args = action.optJSONObject("arguments") ?: JSONObject()
        return when (action.optString("name")) {
            "open_app" -> "Open ${args.optString("app_name")}"
            "open_contacts" -> "Choose a contact"
            "dial_contact" -> "Choose a contact and open the dialler"
            "open_file" -> "Choose and open a file"
            "read_text_file" -> "Choose a text file for Jane to read"
            "set_alarm" -> "Set alarm for %02d:%02d".format(
                Locale.getDefault(), args.optInt("hour"), args.optInt("minute")
            )
            "set_timer" -> "Start a ${args.optInt("seconds")} second timer"
            "create_calendar_event" -> "Create calendar event: ${args.optString("title")}"
            "compose_sms_to_contact" -> "Prepare text for a contact: ${args.optString("message").take(65)}"
            "compose_whatsapp_to_contact" -> "Prepare WhatsApp message for a contact: ${args.optString("message").take(65)}"
            "compose_sms" -> "Prepare SMS to ${args.optString("phone_number")}: ${args.optString("message").take(65)}"
            "compose_email" -> "Prepare email to ${args.optString("email")}: ${args.optString("subject")}"
            else -> "Unsupported action"
        }
    }

    fun sendText(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || busy) return
        if (preferences.getString("chat_owner_uid", null) != authUser.uid) {
            errorText = "Jane is still securing this account's conversation history. Try again in a moment."
            return
        }
        if (pendingTaskActions.isNotEmpty()) {
            errorText = "Finish the current task plan or stop it before starting another."
            return
        }

        errorText = ""
        showHome = false
        messages.add(ChatMessage("user", text))
        persistCurrentChat()
        input = ""


        busy = true
        status = "THINKING"

        val history = JSONArray()
        messages.dropLast(1).takeLast(12).forEach { item ->
            history.put(JSONObject().put("role", item.role).put("content", item.content))
        }
        val screenImageForRequest = pendingScreenImage
        val fileContextForRequest = pendingFileContext
        val payload = JSONObject()
            .put("message", text)
            .put("history", history)
            .put("mode", selectedMode)
            .put("device_local_datetime", java.time.ZonedDateTime.now().toString())
            .put("device_timezone", java.time.ZoneId.systemDefault().id)
            .put("stream", true)
        if (screenImageForRequest != null) {
            payload.put("screen_image_base64", screenImageForRequest)
        }

        if (fileContextForRequest != null) {
            payload.put("file_context", fileContextForRequest)
        }

        val canShareNotifications = notificationContextEnabled &&
            JaneNotificationListener.hasNotificationAccess(context)
        payload.put("notification_sharing_enabled", canShareNotifications)
        if (canShareNotifications) {
            val notificationContext = JSONArray()
            JaneNotificationListener.recentNotifications().forEach { item ->
                notificationContext.put(
                    JSONObject()
                        .put("app", item.app)
                        .put("package", item.packageName)
                        .put("title", item.title)
                        .put("text", item.text)
                        .put("posted_at", item.postedAt)
                )
            }
            payload.put("notification_context", notificationContext)
        }
        val requestBody = payload.toString().toRequestBody(
            "application/json; charset=utf-8".toMediaType()
        )
        val request = Request.Builder()
            .url("$API_BASE_URL/v1/chat")
            .post(requestBody)
            .build()

        streamingMessageIndex = -1
        val requestStartedAt = SystemClock.elapsedRealtime()
        val requestGeneration = ++chatRequestGeneration
        val chatCall = httpClient.newCall(request)
        activeChatCall = chatCall
        chatCall.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                Log.w("JaneNetwork", "chat_failed elapsed_ms=${SystemClock.elapsedRealtime() - requestStartedAt}", e)
                mainHandler.post {
                    if (requestGeneration != chatRequestGeneration) return@post
                    if (activeChatCall === call) activeChatCall = null
                    if (streamingMessageIndex in messages.indices) messages.removeAt(streamingMessageIndex)
                    streamingMessageIndex = -1
                    if (voiceScreen) lastVoiceReply = ""
                    busy = false
                    status = ""
                    errorText = "I couldn't reach Jane Core. Check your connection and try again."
                }
            }

            override fun onResponse(call: Call, response: Response) {
                var responseJson: JSONObject? = null
                var responseError = ""
                val responseBody = response.body
                if (!response.isSuccessful) {
                    responseBody?.close()
                    Log.w("JaneNetwork", "chat_http_error status=${response.code}")
                    responseError = friendlyBackendError(response.code)
                } else if (response.header("Content-Type").orEmpty().contains("text/event-stream")) {
                    val source = responseBody?.source()
                    val streamedText = StringBuilder()
                    var firstTokenLogged = false
                    var speechPrefetchStarted = false
                    var currentEvent = ""
                    if (source == null) {
                        responseError = "Jane returned an empty response stream."
                    } else {
                        try {
                            while (!source.exhausted()) {
                                val line = source.readUtf8Line() ?: break
                                when {
                                    line.startsWith("event:") -> currentEvent = line.substringAfter("event:").trim()
                                    line.startsWith("data:") -> {
                                        val dataLine = line.substringAfter("data:").trim()
                                        if (dataLine.isNotEmpty()) {
                                            val eventData = try { JSONObject(dataLine) } catch (_: Exception) { null }
                                            when (currentEvent) {
                                                "delta" -> {
                                                    val delta = eventData?.optString("text").orEmpty()
                                                    if (delta.isNotEmpty()) {
                                                        if (!firstTokenLogged) {
                                                            firstTokenLogged = true
                                                            Log.i(
                                                                "JaneNetwork",
                                                                "chat_first_token elapsed_ms=${SystemClock.elapsedRealtime() - requestStartedAt}"
                                                            )
                                                        }
                                                        streamedText.append(delta)
                                                        if (voiceScreen && !speechPrefetchStarted) {
                                                            val firstSentence = extractFirstCompleteSentence(streamedText.toString())
                                                            if (firstSentence != null) {
                                                                speechPrefetchStarted = true
                                                                onPrefetchSpeech(firstSentence, requestGeneration)
                                                            }
                                                        }
                                                        val preview = streamedText.toString()
                                                        mainHandler.post {
                                                            if (requestGeneration != chatRequestGeneration) return@post
                                                            if (streamingMessageIndex < 0) {
                                                                messages.add(ChatMessage("assistant", preview))
                                                                streamingMessageIndex = messages.lastIndex
                                                            } else if (streamingMessageIndex in messages.indices) {
                                                                messages[streamingMessageIndex] = ChatMessage("assistant", preview)
                                                            }
                                                            if (voiceScreen) lastVoiceReply = preview
                                                        }
                                                    }
                                                }
                                                "final" -> responseJson = eventData
                                                "error" -> responseError =
                                                    "Jane couldn't finish that response. Please try again shortly."
                                            }
                                            currentEvent = ""
                                            if (responseError.isNotEmpty()) break
                                        }
                                    }
                                }
                            }
                        } catch (error: Exception) {
                            Log.w("JaneNetwork", "chat_stream_read_failed", error)
                            if (responseError.isEmpty()) {
                                responseError = "Jane's response stream was interrupted. Please try again."
                            }
                        }
                    }
                    if (responseJson == null && responseError.isEmpty()) {
                        responseError = "Jane's response stream ended before the final response arrived."
                    }
                } else {
                    val responseText = responseBody?.string().orEmpty()
                    responseJson = try { JSONObject(responseText) } catch (_: Exception) { null }
                    if (responseJson == null) responseError = "Jane returned an unreadable response."
                }

                Log.i("JaneNetwork", "chat_completed elapsed_ms=${SystemClock.elapsedRealtime() - requestStartedAt} http=${response.code}")
                mainHandler.post {
                    if (requestGeneration != chatRequestGeneration) return@post
                    if (activeChatCall === call) activeChatCall = null
                    busy = false
                    status = ""
                    if (streamingMessageIndex in messages.indices) messages.removeAt(streamingMessageIndex)
                    streamingMessageIndex = -1
                    if (responseError.isNotEmpty()) {
                        if (voiceScreen) lastVoiceReply = ""
                        errorText = responseError
                    } else {
                        try {
                            val finalResponse = responseJson
                                ?: throw IllegalStateException("Missing final response.")
                            val responseActions = finalResponse.optJSONArray("actions")
                            val plannedActions = mutableListOf<JSONObject>()
                            if (responseActions != null) {
                                for (index in 0 until responseActions.length()) {
                                    responseActions.optJSONObject(index)?.let(plannedActions::add)
                                }
                            }
                            val legacyAction = finalResponse.optJSONObject("action")
                            val modelReply = finalResponse.optString("reply")
                            val reply = when {
                                plannedActions.size > 1 -> {
                                    pendingTaskActions = plannedActions
                                    taskStepIndex = 0
                                    taskExecutionStarted = false
                                    taskStepStatus = "Review the steps. Jane will wait for your approval before starting."
                                    modelReply.ifBlank { "I've organised this into ${plannedActions.size} steps. Review the plan before I start." }
                                }
                                plannedActions.size == 1 -> executeDeviceAction(plannedActions.first())
                                legacyAction != null -> executeDeviceAction(legacyAction)
                                else -> modelReply
                            }
                            messages.add(ChatMessage("assistant", reply))
                            persistCurrentChat()
                            if (voiceScreen) {
                                lastVoiceReply = reply
                                var firstAudioLogged = false
                                onSpeak(reply) { isSpeaking ->
                                    speaking = isSpeaking
                                    if (isSpeaking && !firstAudioLogged) {
                                        firstAudioLogged = true
                                        Log.i(
                                            "JaneVoice",
                                            "first_audio_after_chat_ms=${SystemClock.elapsedRealtime() - requestStartedAt}"
                                        )
                                    }
                                }
                            }
                            if (screenImageForRequest != null && pendingScreenImage == screenImageForRequest) {
                                pendingScreenImage = null
                            }
                            if (fileContextForRequest != null && pendingFileContext == fileContextForRequest) {
                                pendingFileContext = null
                            }
                        } catch (error: Exception) {
                            Log.e("JaneNetwork", "chat_response_processing_failed", error)
                            errorText = "Jane returned an unreadable response. Please try again."
                        }
                    }
                }
                response.close()
            }
        })
    }

    fun cancelPendingChat() {
        chatRequestGeneration += 1
        onStopSpeaking { }
        activeChatCall?.cancel()
        activeChatCall = null
        if (streamingMessageIndex in messages.indices) messages.removeAt(streamingMessageIndex)
        streamingMessageIndex = -1
        if (voiceScreen) lastVoiceReply = ""
        if (busy) {
            busy = false
            status = ""
        }
    }

    cancelPendingChatAction = { cancelPendingChat() }

    val wakeWordPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            try {
                wakeWordStarting = true
                wakeWordActive = false
                context.startForegroundService(Intent(context, WakeWordService::class.java))
                errorText = ""

                fun verifyWakeWordStarted(attemptsRemaining: Int) {
                    if (!wakeWordStarting) return
                    if (WakeWordService.isRunning) {
                        wakeWordStarting = false
                        wakeWordActive = true
                    } else if (attemptsRemaining > 0) {
                        Handler(Looper.getMainLooper()).postDelayed(
                            { verifyWakeWordStarted(attemptsRemaining - 1) },
                            500L
                        )
                    } else {
                        wakeWordStarting = false
                        wakeWordActive = false
                        errorText = "Voice activation couldn't start. Open Jane and try again."
                    }
                }
                Handler(Looper.getMainLooper()).postDelayed(
                    { verifyWakeWordStarted(10) },
                    500L
                )
            } catch (_: Exception) {
                wakeWordStarting = false
                wakeWordActive = false
                errorText = "I couldn't start wake-word listening. Open Jane and try again."
            }
        } else {
            wakeWordStarting = false
            wakeWordActive = false
            errorText = "Microphone permission is required for Jane wake-word listening."
        }
    }

    fun beginAssistantVoiceInput() {
        showAccount = false
        drawerScope.launch { drawerState.close() }
        voiceScreen = true
        listening = true
        status = "LISTENING"
        errorText = ""
        onListen(
            { spoken ->
                listening = false
                lastVoiceUser = spoken
                status = "THINKING"
                sendText(spoken)
            },
            { error ->
                listening = false
                status = "SYSTEM ONLINE"
                errorText = error
            }
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            beginAssistantVoiceInput()
        } else {
            errorText = "Microphone permission is needed for voice input."
        }
    }

    fun requestAssistantVoiceInput() {
        if (listening) onCancelListening()
        listening = false
        if (busy) cancelPendingChat()
        onStopSpeaking { speaking = it }
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            beginAssistantVoiceInput()
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(startVoiceInput) {
        if (startVoiceInput) requestAssistantVoiceInput()
    }

    LaunchedEffect(Unit) {
        AssistantLaunchEvents.channel.receiveAsFlow().collect {
            requestAssistantVoiceInput()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            onCancelListening()
            cancelPendingChat()
            onStopSpeaking { }
            ScreenCaptureStore.onCaptured = null
            ScreenCaptureStore.onFailed = null
        }
    }

    BackHandler(enabled = showAccount) {
        showAccount = false
    }

    BackHandler(enabled = voiceScreen) {
        cancelPendingChat()
        if (listening) onCancelListening()
        onStopSpeaking { speaking = it }
        listening = false
        voiceScreen = false
        status = "SYSTEM ONLINE"
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                modifier = Modifier.fillMaxHeight(),
                drawerContainerColor = Color(0xFF0D1624),
                drawerContentColor = Color(0xFFE7EDF5)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)
                            .clickable {
                                showAccount = true
                                voiceScreen = false
                                drawerScope.launch { drawerState.close() }
                            },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp).clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFFB56BFF), Color(0xFF168BFF)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(profileInitial.toString(), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                authUser.displayName?.takeIf { it.isNotBlank() } ?: if (authUser.isAnonymous) "Guest profile" else "Your profile",
                                color = Color(0xFFF2F6FC), fontSize = 16.sp, fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                authUser.email ?: if (authUser.isAnonymous) "Tap to create an account" else "Personal Jane workspace",
                                color = Color(0xFF8294AA), fontSize = 11.sp
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF26374B))
                    NavigationDrawerItem(
                        label = { Text("New chat") },
                        selected = false,
                        onClick = { startNewChat() },
                        colors = androidx.compose.material3.NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent,
                            unselectedTextColor = Color(0xFFE7EDF5)
                        )
                    )
                    Text("CHAT HISTORY", modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 3.dp), color = Color(0xFF71859D), fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    if (chatSessions.isEmpty()) {
                        Text("Your conversations will appear here.", modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), color = Color(0xFF8294AA), fontSize = 11.sp)
                    } else {
                        chatSessions.forEach { session ->
                            NavigationDrawerItem(
                                label = { Text(session.title, maxLines = 1) },
                                selected = activeChatId == session.id && !showHome,
                                onClick = { openSavedChat(session) },
                                colors = androidx.compose.material3.NavigationDrawerItemDefaults.colors(
                                    selectedContainerColor = Color(0xFF173451),
                                    selectedTextColor = Color(0xFF75C9FF),
                                    unselectedTextColor = Color(0xFFCFD9E6)
                                )
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF26374B), modifier = Modifier.padding(vertical = 8.dp))
                    Text("ASSISTANT MODE", modifier = Modifier.padding(start = 14.dp, bottom = 3.dp), color = Color(0xFF71859D), fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    listOf(
                        "chat" to "Chat",
                        "write" to "Writing",
                        "code" to "Coding",
                        "research" to "Research",
                        "think" to "Deep thinking"
                    ).forEach { (mode, label) ->
                        NavigationDrawerItem(
                            label = { Text(label) },
                            selected = selectedMode == mode,
                            onClick = {
                                selectedMode = mode
                                drawerScope.launch { drawerState.close() }
                            },
                            colors = androidx.compose.material3.NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = Color(0xFF173451),
                                selectedTextColor = Color(0xFF75C9FF),
                                unselectedTextColor = Color(0xFFE7EDF5)
                            )
                        )
                    }
                    HorizontalDivider(color = Color(0xFF26374B), modifier = Modifier.padding(vertical = 8.dp))
                    Text("SETTINGS & CONNECTIONS", modifier = Modifier.padding(start = 14.dp, bottom = 3.dp), color = Color(0xFF71859D), fontSize = 9.sp, letterSpacing = 1.3.sp, fontWeight = FontWeight.Bold)
                    NavigationDrawerItem(
                        label = {
                            Text(
                                when {
                                    wakeWordStarting -> "Voice activation: Starting…"
                                    wakeWordActive -> "Voice activation: On"
                                    else -> "Voice activation: Off"
                                }
                            )
                        },
                        selected = wakeWordActive || wakeWordStarting,
                        onClick = {
                            if (wakeWordActive || wakeWordStarting) {
                                wakeWordStarting = false
                                context.stopService(Intent(context, WakeWordService::class.java))
                                wakeWordActive = false
                            } else wakeWordPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            drawerScope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (notificationContextEnabled && notificationAccess) "Notification sharing: On" else "Notification sharing: Off") },
                        selected = notificationContextEnabled && notificationAccess,
                        onClick = {
                            if (!JaneNotificationListener.hasNotificationAccess(context)) {
                                notificationSettingsLauncher.launch(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } else {
                                notificationContextEnabled = !notificationContextEnabled
                                preferences.edit().putBoolean("notification_context_enabled", notificationContextEnabled).apply()
                            }
                            drawerScope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (isDefaultAssistant) "Default assistant: Jane" else "Set Jane as default assistant") },
                        selected = isDefaultAssistant,
                        onClick = {
                            val manager = assistantRoleManager
                            if (manager != null && manager.isRoleAvailable(android.app.role.RoleManager.ROLE_ASSISTANT)) {
                                assistantRoleLauncher.launch(manager.createRequestRoleIntent(android.app.role.RoleManager.ROLE_ASSISTANT))
                            } else openAssistantSettings(context)
                            drawerScope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (pendingScreenImage != null) "Screen context: Ready" else "Share current screen") },
                        selected = pendingScreenImage != null,
                        onClick = {
                            try {
                                Toast.makeText(context, "The screenshot will be shared with Jane's AI provider with your next message.", Toast.LENGTH_LONG).show()
                                val manager = context.getSystemService(android.content.Context.MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
                                screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
                            } catch (_: Exception) {
                                errorText = "This Android version couldn't start screen sharing."
                            }
                            drawerScope.launch { drawerState.close() }
                        }
                    )
                    NavigationDrawerItem(
                        label = { Text(if (overlayActive) "Floating companion: On" else "Floating companion: Off") },
                        selected = overlayActive,
                        onClick = {
                            if (overlayActive) {
                                context.stopService(Intent(context, FloatingRobotService::class.java))
                                overlayActive = false
                            } else if (Settings.canDrawOverlays(context)) {
                                context.startForegroundService(Intent(context, FloatingRobotService::class.java))
                                overlayActive = true
                            } else {
                                overlayPermissionLauncher.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                            }
                            drawerScope.launch { drawerState.close() }
                        }
                    )
                    Text("JANE · CHRONODISRUP", modifier = Modifier.padding(14.dp), color = Color(0xFF52677F), fontSize = 9.sp, letterSpacing = 1.sp)
                }
            }
        }
    ) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF080D18)) {
        if (showAccount) {
            JaneAccountScreen(
                user = authUser,
                onBack = { showAccount = false },
                onAccountChanged = { showAccount = false },
                onAccountDeleted = {
                    // Clear local history before a new guest identity can observe it.
                    chatSessions.clear()
                    messages.clear()
                    activeChatId = UUID.randomUUID().toString()
                    showHome = true
                    lastVoiceUser = ""
                    lastVoiceReply = ""
                    preferences.edit()
                        .putString("chat_sessions", "[]")
                        .remove("last_guest_chat_backup")
                        .remove("chat_owner_uid")
                        .remove("chat_owner_is_anonymous")
                        .remove("chat_sessions_${authUser.uid}")
                        .apply()
                    showAccount = false
                    onAccountDeleted()
                }
            )
        } else if (voiceScreen) {
            JaneVoiceScreen(
                listening = listening,
                thinking = busy,
                speaking = speaking,
                lastUser = lastVoiceUser,
                lastReply = lastVoiceReply,
                errorMessage = errorText,
                onSwitchToText = {
                    cancelPendingChat()
                    if (listening) onCancelListening()
                    onStopSpeaking { speaking = it }
                    listening = false
                    voiceScreen = false
                    status = ""
                },
                onClose = {
                    cancelPendingChat()
                    if (listening) onCancelListening()
                    onStopSpeaking { speaking = it }
                    listening = false
                    voiceScreen = false
                    status = "SYSTEM ONLINE"
                },
                onMicClick = {
                    if (listening) {
                        onCancelListening()
                        listening = false
                        status = ""
                    } else {
                        if (busy) cancelPendingChat()
                        onStopSpeaking { speaking = it }
                        context.stopService(Intent(context, WakeWordService::class.java))
                        wakeWordActive = false
                        permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            )
        } else {
        Column(
            modifier = Modifier.fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .imePadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { drawerScope.launch { drawerState.open() } },
                    modifier = Modifier.semantics { contentDescription = "Open navigation menu" },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    Text("☰", color = Color(0xFFDCE8F7), fontSize = 21.sp)
                }
                Text("JANE", color = Color(0xFFF4F6FA), fontSize = 18.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                        .background(Brush.linearGradient(listOf(Color(0xFFB56BFF), Color(0xFF168BFF))))
                        .clickable { showAccount = true }
                        .semantics { contentDescription = "Open profile" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(profileInitial.toString(), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
            }
            if (pendingTaskActions.isNotEmpty()) {
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    color = Color(0xFF172331),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(Modifier.padding(13.dp)) {
                        Text(
                            if (taskExecutionStarted) "TASK IN PROGRESS" else "TASK PLAN",
                            color = Color(0xFF62C8FF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp
                        )
                        Spacer(Modifier.height(7.dp))
                        pendingTaskActions.forEachIndexed { index, action ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Text(
                                    "${index + 1}.",
                                    color = Color(0xFF91A4B8),
                                    fontSize = 12.sp,
                                    modifier = Modifier.width(22.dp)
                                )
                                Text(
                                    describeDeviceAction(action),
                                    color = if (taskExecutionStarted && index < taskStepIndex) Color(0xFF7B8B9B) else Color(0xFFE5ECF4),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(
                            taskStepStatus,
                            color = Color(0xFF9AABBD),
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!taskExecutionStarted) {
                                Button(
                                    onClick = {
                                        val firstResult = executeDeviceAction(pendingTaskActions.first())
                                        messages.add(ChatMessage("assistant", "Step 1 of ${pendingTaskActions.size}: $firstResult"))
                                        onSpeak(firstResult) { speaking = it }
                                        taskStepIndex = 1
                                        taskExecutionStarted = true
                                        taskStepStatus = if (pendingTaskActions.size > 1) {
                                            "Finish this step in the app that opened, return to Jane, then continue."
                                        } else {
                                            "The first step has been launched. Complete any confirmation in Android."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168BFF), contentColor = Color(0xFF17110D)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("START PLAN", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            } else if (taskStepIndex < pendingTaskActions.size) {
                                Button(
                                    onClick = {
                                        val index = taskStepIndex
                                        val result = executeDeviceAction(pendingTaskActions[index])
                                        messages.add(ChatMessage("assistant", "Step ${index + 1} of ${pendingTaskActions.size}: $result"))
                                        onSpeak(result) { speaking = it }
                                        taskStepIndex = index + 1
                                        if (taskStepIndex >= pendingTaskActions.size) {
                                            pendingTaskActions = emptyList()
                                            taskStepIndex = 0
                                            taskExecutionStarted = false
                                            taskStepStatus = ""
                                            messages.add(ChatMessage("assistant", "All planned steps have been launched. Complete any final confirmations in the apps Android opened."))
                                        } else {
                                            taskStepStatus = "Finish this step, return to Jane, then continue."
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF168BFF), contentColor = Color(0xFF17110D)),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("CONTINUE", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            } else {
                                Text(
                                    "PLAN LAUNCHED",
                                    color = Color(0xFF69DDBD),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 12.dp)
                                )
                            }
                            TextButton(
                                onClick = {
                                    pendingTaskActions = emptyList()
                                    taskStepIndex = 0
                                    taskExecutionStarted = false
                                    taskStepStatus = ""
                                    messages.add(ChatMessage("assistant", "Stopped the remaining steps. Anything already opened is unaffected."))
                                },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("STOP", color = Color(0xFFFF9B91), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Text(
                            "Each step needs your tap. Sending, saving and placing calls still require your confirmation.",
                            color = Color(0xFF718397),
                            fontSize = 10.sp,
                            lineHeight = 14.sp
                        )
                    }
                }
            }

            val chatListState = rememberLazyListState()
            LaunchedEffect(messages.size, busy, messages.lastOrNull()?.content?.length?.div(120)) {
                withFrameNanos { }
                val lastItem = chatListState.layoutInfo.totalItemsCount - 1
                if (lastItem >= 0) chatListState.animateScrollToItem(lastItem)
            }
            LazyColumn(
                state = chatListState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (showHome) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text("Hello there", color = Color(0xFF9AA9BC), fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "How can I help you?",
                                    color = Color(0xFFF5F7FC),
                                    fontSize = 25.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Ask me anything, or choose a place to start.",
                                    color = Color(0xFF8493A7),
                                    fontSize = 12.sp
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "Rewrite" to "write",
                                    "Make a plan" to "plan",
                                    "Explain" to "explain",
                                    "Help me code" to "code"
                                ).forEach { (label, action) ->
                                    TextButton(
                                        onClick = {
                                            when (action) {
                                                "write" -> { selectedMode = "write"; input = "Help me rewrite this clearly: " }
                                                "plan" -> { selectedMode = "chat"; input = "Help me create a practical plan for " }
                                                "explain" -> { selectedMode = "chat"; input = "Explain this to me: " }
                                                "code" -> { selectedMode = "code"; input = "Help me with this code: " }
                                            }
                                            showHome = false
                                        },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 3.dp, vertical = 8.dp)
                                    ) {
                                        Text(label, color = Color(0xFFDAE6F7), fontSize = 10.sp, maxLines = 1)
                                    }
                                }
                            }

                            Text("POPULAR TOPICS", color = Color(0xFF8C9CB1), fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf(
                                    Triple("Boost productivity", "Build a realistic daily routine and help me stay organised.", "✦"),
                                    Triple("Creative helper", "Help me brainstorm an original creative idea.", "✧")
                                ).forEach { (title, prompt, symbol) ->
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        color = Color(0xFF151F2D),
                                        shape = RoundedCornerShape(18.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF26384C))
                                    ) {
                                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                                            Text(symbol, color = Color(0xFF56B9FF), fontSize = 23.sp)
                                            Text(title, color = Color(0xFFF0F4FA), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                            TextButton(
                                                onClick = { input = prompt; showHome = false },
                                                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)
                                            ) {
                                                Text("Get started  →", color = Color(0xFF69BFFF), fontSize = 10.sp)
                                            }
                                        }
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("RECENT CONVERSATIONS", color = Color(0xFF8C9CB1), fontSize = 10.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    if (chatSessions.isEmpty()) "NO CHATS YET" else "${chatSessions.size} SAVED",
                                    color = Color(0xFF59B8FF), fontSize = 9.sp, letterSpacing = 0.8.sp
                                )
                            }
                            if (chatSessions.isEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    color = Color(0xFF121B27),
                                    shape = RoundedCornerShape(15.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF202F41))
                                ) {
                                    Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                        Text("Nothing here yet", color = Color(0xFFE6EDF7), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text("Your saved conversations will appear here.", color = Color(0xFF8494A8), fontSize = 11.sp)
                                    }
                                }
                            } else {
                                chatSessions.take(3).forEach { session ->
                                    Surface(
                                        modifier = Modifier.fillMaxWidth().clickable { openSavedChat(session) }.semantics {
                                            contentDescription = "Open conversation: ${session.title}"
                                        },
                                        color = Color(0xFF121B27),
                                        shape = RoundedCornerShape(15.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF202F41))
                                    ) {
                                        Row(
                                            Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(session.title, color = Color(0xFFE6EDF7), fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                                Text(
                                                    session.messages.lastOrNull()?.content.orEmpty().replace("\\s+".toRegex(), " ").take(92),
                                                    color = Color(0xFF8494A8), fontSize = 11.sp, maxLines = 2, lineHeight = 15.sp
                                                )
                                            }
                                            Text("›", color = Color(0xFF59B8FF), fontSize = 23.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    items(messages) { message ->
                    val isUser = message.role == "user"
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
                    ) {
                        if (!isUser) {
                            Text("JANE", color = Color(0xFF62C8FF), fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(5.dp))
                        }
                        Surface(
                            modifier = Modifier.widthIn(max = 328.dp),
                            color = if (isUser) Color(0xFF172D49) else Color(0xFF151E29),
                            shape = RoundedCornerShape(
                                topStart = 17.dp, topEnd = 17.dp,
                                bottomStart = if (isUser) 17.dp else 5.dp,
                                bottomEnd = if (isUser) 5.dp else 17.dp
                            )
                        ) {
                            Text(
                                text = formatMessage(message.content),
                                modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                                color = Color(0xFFE7EDF5), fontSize = 14.sp, lineHeight = 22.sp
                            )
                        }
                        if (!isUser) {
                            Row(modifier = Modifier.padding(start = 2.dp, top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        clipboard.setPrimaryClip(ClipData.newPlainText("Jane's reply", message.content))
                                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                    },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text("COPY", color = Color(0xFF8B9BAE), fontSize = 9.sp, letterSpacing = 0.8.sp) }
                                TextButton(
                                    onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, message.content)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Jane's reply"))
                                    },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) { Text("SHARE", color = Color(0xFF8B9BAE), fontSize = 9.sp, letterSpacing = 0.8.sp) }
                            }
                        }
                    }
                    }
                }
                if (busy) {
                    item {
                        Text("Jane is thinking…", color = Color(0xFF62C8FF), fontSize = 12.sp)
                    }
                }
                item(key = "chat-bottom-anchor") {
                    Spacer(Modifier.height(1.dp))
                }
            }

            if (errorText.isNotBlank()) {
                Text(errorText, color = Color(0xFFFF8989), fontSize = 12.sp)
                Spacer(Modifier.height(7.dp))
            }


            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(12.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF151E2A))
                    .padding(7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BasicTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f).heightIn(min = 42.dp, max = 112.dp)
                        .padding(start = 10.dp, top = 7.dp, bottom = 7.dp)
                        .semantics { contentDescription = "Message Jane" },
                    enabled = !busy && !listening,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        color = Color(0xFFF4F7FB),
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    ),
                    cursorBrush = Brush.verticalGradient(
                        listOf(Color(0xFF62C8FF), Color(0xFF5A7DFF))
                    ),
                    decorationBox = { innerTextField ->
                        Box {
                            if (input.isEmpty()) {
                                Text("Message Jane…", color = Color(0xFF8292A5), fontSize = 14.sp)
                            }
                            innerTextField()
                        }
                    },
                    singleLine = false,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                    keyboardActions = KeyboardActions()
                )

                Button(
                    onClick = {
                        onStopSpeaking { speaking = it }
                        if (listening) {
                            onCancelListening()
                            listening = false
                            status = "SYSTEM ONLINE"
                        } else {
                            // Avoid microphone contention with the background wake-word listener.
                            context.stopService(Intent(context, WakeWordService::class.java))
                            wakeWordActive = false
                            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.size(48.dp).semantics {
                        contentDescription = "Open Jane voice input"
                    },
                    shape = CircleShape,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (listening) Color(0xFF9B493A) else Color(0xFF183A5C)
                    )
                ) {
                    MicrophoneIcon(active = listening)
                }

                Button(
                    onClick = { sendText(input) },
                    enabled = !busy && input.isNotBlank() && !listening,
                    modifier = Modifier.height(44.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF168BFF),
                        contentColor = Color(0xFF17110D),
                        disabledContainerColor = Color(0xFF35404D),
                        disabledContentColor = Color(0xFF8290A0)
                    )
                ) {
                    Text("SEND", fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                if (listening) "TAP THE MIC AGAIN TO CANCEL" else "VOICE IS SENT AUTOMATICALLY WHEN YOU FINISH SPEAKING",
                modifier = Modifier.fillMaxWidth(),
                color = Color(0xFF59697B),
                fontSize = 8.sp,
                letterSpacing = 0.8.sp
            )
        }
        }
    }
    }
}

@Composable
private fun JaneVoiceScreen(
    listening: Boolean,
    thinking: Boolean,
    speaking: Boolean,
    lastUser: String,
    lastReply: String,
    errorMessage: String,
    onSwitchToText: () -> Unit,
    onClose: () -> Unit,
    onMicClick: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "jane-voice-orb")
    val pulse by transition.animateFloat(
        initialValue = 0.94f,
        targetValue = if (speaking || listening) 1.07f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (speaking) 650 else if (listening) 850 else 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "jane-voice-pulse"
    )
    val stateLabel = when {
        thinking -> "THINKING"
        listening -> "I'M LISTENING"
        speaking -> "JANE IS SPEAKING"
        else -> "TAP THE MICROPHONE"
    }
    Column(
        modifier = Modifier.fillMaxSize().safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "Close voice screen" }) { Text("×", color = Color(0xFFB8C7DA), fontSize = 27.sp) }
            Spacer(Modifier.weight(1f))
            Text("JANE VOICE", color = Color(0xFF8D9DB4), fontSize = 10.sp, letterSpacing = 2.sp)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(48.dp))
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Spacer(Modifier.height(10.dp))
            Text(
                when {
                    thinking -> "One moment"
                    listening -> "I'm listening"
                    speaking -> "Let me tell you"
                    else -> "Ready when you are"
                },
                color = Color(0xFFF3F6FC), fontSize = 23.sp, fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                when {
                    thinking -> "Putting your request together…"
                    listening -> "Speak naturally. I'll respond when you finish."
                    speaking -> "Tap the microphone to interrupt me."
                    else -> "Speak naturally. You don't need special commands."
                },
                color = Color(0xFF8F9EB2), fontSize = 12.sp
            )
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.size((180f * pulse).dp).clip(CircleShape)
                    .semantics { contentDescription = "Jane voice activity indicator: $stateLabel" }
                    .background(Brush.sweepGradient(listOf(
                        Color(0xFFFC3D72), Color(0xFFFF8B42), Color(0xFFB43EFF),
                        Color(0xFF3D7BFF), Color(0xFF16D6D0), Color(0xFFFC3D72)
                    ))).shadow(28.dp, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier.size(118.dp).clip(CircleShape)
                        .background(Brush.radialGradient(listOf(
                            Color(0xFF15213B), Color(0xFF111629), Color(0xFF080D18)
                        )))
                )
            }
            Spacer(Modifier.height(20.dp))
            if (errorMessage.isNotBlank()) {
                Text(errorMessage, Modifier.fillMaxWidth(), color = Color(0xFFFF9292),
                    fontSize = 11.sp, lineHeight = 16.sp)
                Spacer(Modifier.height(12.dp))
            }
            if (lastUser.isNotBlank() || lastReply.isNotBlank()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (lastUser.isNotBlank()) {
                        Text("YOU", color = Color(0xFF8296B2), fontSize = 9.sp,
                            letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                        Text(lastUser, color = Color(0xFFDAE6F7), fontSize = 14.sp, lineHeight = 20.sp)
                    }
                    if (lastReply.isNotBlank()) {
                        Text("JANE", color = Color(0xFF75C9FF), fontSize = 9.sp,
                            letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                        Surface(
                            Modifier.fillMaxWidth().heightIn(max = 220.dp),
                            color = Color(0xFF151F2D), shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                                Text(lastReply, color = Color(0xFFF0F4FA),
                                    fontSize = 14.sp, lineHeight = 21.sp)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(stateLabel,
                modifier = Modifier.semantics { contentDescription = "Voice status: $stateLabel" },
                color = if (listening) Color(0xFF75C9FF) else Color(0xFF93A4BB),
                fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
        }
        Button(
            onClick = onMicClick,
            modifier = Modifier.size(68.dp).shadow(18.dp, CircleShape)
                .semantics {
                    contentDescription = when {
                        listening -> "Stop listening"
                        speaking -> "Interrupt Jane and start speaking"
                        else -> "Start voice input"
                    }
                },
            shape = CircleShape,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF087BFF))
        ) { MicrophoneIcon(active = listening) }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onSwitchToText, modifier = Modifier.semantics { contentDescription = "Switch to text chat" }) {
            Text("SWITCH TO TEXT", color = Color(0xFF75C9FF), fontSize = 10.sp, letterSpacing = 1.2.sp)
        }
        Text("CLOSE VOICE TO RETURN TO CHAT", color = Color(0xFF56677F),
            fontSize = 8.sp, letterSpacing = 1.2.sp)
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun RobotCompanion(listening: Boolean, thinking: Boolean) {
    val transition = rememberInfiniteTransition(label = "zoi-robot")
    val floatY by transition.animateFloat(
        initialValue = -3f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robot-float"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.82f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (listening) 450 else 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "robot-pulse"
    )

    Canvas(
        modifier = Modifier.size(width = 190.dp, height = 198.dp).semantics {
            contentDescription = when {
                thinking -> "Jane robot companion, thinking"
                listening -> "Jane robot companion, listening"
                else -> "Jane robot companion"
            }
        }
    ) {
        val sx = size.width / 190f
        val sy = size.height / 198f
        fun p(x: Float, y: Float) = Offset(x * sx, (y + floatY) * sy)

        // Soft floor glow
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x4446BFEA), Color.Transparent),
                center = p(95f, 174f),
                radius = 75f * sx
            ),
            topLeft = p(30f, 146f),
            size = Size(130f * sx, 42f * sy)
        )

        // Small antenna and glowing tip
        drawLine(Color(0xFF566879), p(95f, 20f), p(95f, 34f), strokeWidth = 5f * sx, cap = StrokeCap.Round)
        drawCircle(Color(0xFF168BFF), 7f * sx * pulse, p(95f, 16f))
        drawCircle(Color(0x66FF9A4E), 12f * sx * pulse, p(95f, 16f), style = Stroke(2f * sx))

        // Side fins / ears
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFB66C), Color(0xFFB84E39))),
            topLeft = p(25f, 69f),
            size = Size(23f * sx, 48f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(9f * sx, 9f * sy)
        )
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFB66C), Color(0xFFB84E39))),
            topLeft = p(142f, 69f),
            size = Size(23f * sx, 48f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(9f * sx, 9f * sy)
        )
        drawCircle(Color(0xFF263747), 4f * sx, p(36f, 93f))
        drawCircle(Color(0xFF263747), 4f * sx, p(154f, 93f))

        // Compact armored head
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFFFC27A), Color(0xFFE77C4C), Color(0xFF9F3F35)),
                start = p(48f, 32f),
                end = p(142f, 140f)
            ),
            topLeft = p(39f, 34f),
            size = Size(112f * sx, 106f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(30f * sx, 30f * sy)
        )
        // Dark face plate
        drawRoundRect(
            color = Color(0xFF14212D),
            topLeft = p(49f, 57f),
            size = Size(92f * sx, 61f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(19f * sx, 19f * sy)
        )
        // Face glass highlight
        drawRoundRect(
            color = Color(0x223FBBE8),
            topLeft = p(55f, 62f),
            size = Size(80f * sx, 8f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f * sx, 5f * sy)
        )

        // Animated eyes
        val eyeScale = if (listening) pulse else 1f
        drawRoundRect(
            color = Color(0xFF69E4FF),
            topLeft = p(66f, 77f),
            size = Size(17f * sx, 19f * sy * eyeScale),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f * sx, 7f * sy)
        )
        drawRoundRect(
            color = Color(0xFF69E4FF),
            topLeft = p(107f, 77f),
            size = Size(17f * sx, 19f * sy * eyeScale),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(7f * sx, 7f * sy)
        )
        drawCircle(Color(0x8874E8FF), 15f * sx, p(74f, 86f), style = Stroke(1.5f * sx))
        drawCircle(Color(0x8874E8FF), 15f * sx, p(115f, 86f), style = Stroke(1.5f * sx))

        // Mouth / voice indicator
        if (thinking) {
            rotate(degrees = (pulse - 1f) * 55f, pivot = p(95f, 105f)) {
                drawLine(Color(0xFFFFB66C), p(88f, 105f), p(102f, 105f), strokeWidth = 3f * sy, cap = StrokeCap.Round)
            }
        } else {
            drawRoundRect(
                color = Color(0xFFFFB66C),
                topLeft = p(88f, 104f),
                size = Size(14f * sx, (if (listening) 8f * pulse else 4f) * sy),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f * sx, 4f * sy)
            )
        }

        // Chin plate
        drawRoundRect(
            color = Color(0xFF8E3E35),
            topLeft = p(72f, 126f),
            size = Size(46f * sx, 10f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(5f * sx, 5f * sy)
        )
        drawCircle(Color(0xFFFFC27A), 2.5f * sx, p(95f, 131f))

        // Tiny torso and shoulders
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF394D5E), Color(0xFF182633))),
            topLeft = p(59f, 143f),
            size = Size(72f * sx, 42f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(17f * sx, 17f * sy)
        )
        drawRoundRect(
            color = Color(0xFF168BFF),
            topLeft = p(81f, 149f),
            size = Size(28f * sx, 5f * sy),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f * sx, 3f * sy)
        )
        drawCircle(Color(0xFF67DDF4), 5f * sx, p(95f, 165f))
        drawCircle(Color(0x5567DDF4), 9f * sx, p(95f, 165f), style = Stroke(1.5f * sx))
    }
}

@Composable
private fun MicrophoneIcon(active: Boolean) {
    Canvas(modifier = Modifier.size(22.dp)) {
        val c = if (active) Color.White else Color(0xFFEAF2FA)
        val cx = size.width / 2f
        drawRoundRect(
            color = c,
            topLeft = Offset(cx - size.width * 0.17f, size.height * 0.08f),
            size = Size(size.width * 0.34f, size.height * 0.52f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width * 0.18f)
        )
        drawArc(
            color = c,
            startAngle = 0f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(size.width * 0.22f, size.height * 0.28f),
            size = Size(size.width * 0.56f, size.height * 0.52f),
            style = Stroke(width = size.width * 0.09f, cap = StrokeCap.Round)
        )
        drawLine(
            color = c,
            start = Offset(cx, size.height * 0.79f),
            end = Offset(cx, size.height * 0.94f),
            strokeWidth = size.width * 0.09f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = c,
            start = Offset(size.width * 0.34f, size.height * 0.94f),
            end = Offset(size.width * 0.66f, size.height * 0.94f),
            strokeWidth = size.width * 0.09f,
            cap = StrokeCap.Round
        )
    }
}

private fun formatMessage(message: String): AnnotatedString {
    return buildAnnotatedString {
        val lines = message.split("\n")
        lines.forEachIndexed { index, rawLine ->
            val line = rawLine.trimEnd()
            val headingLevel = when {
                line.startsWith("### ") -> 3
                line.startsWith("## ") -> 2
                line.startsWith("# ") -> 1
                else -> 0
            }
            val cleanLine = when (headingLevel) {
                3 -> line.removePrefix("### ")
                2 -> line.removePrefix("## ")
                1 -> line.removePrefix("# ")
                else -> line
            }
            val bullet = cleanLine.startsWith("- ") || cleanLine.startsWith("* ")
            val numbered = cleanLine.matches(Regex("^\\d+[.)]\\s+.*"))
            val displayLine = when {
                bullet -> "• " + cleanLine.drop(2)
                else -> cleanLine
            }

            if (headingLevel > 0) {
                withStyle(
                    SpanStyle(
                        color = Color(0xFFFFC080),
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                ) {
                    append(displayLine)
                }
            } else if (numbered) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = Color(0xFFEAF2FA))) {
                    append(displayLine)
                }
            } else {
                appendInlineMarkdown(displayLine)
            }
            if (index != lines.lastIndex) append("\n")
        }
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(line: String) {
    val pattern = Regex("(\\*\\*.+?\\*\\*|`[^`]+`)")
    var cursor = 0
    pattern.findAll(line).forEach { match ->
        append(line.substring(cursor, match.range.first))
        val token = match.value
        if (token.startsWith("**")) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color(0xFFFFD09B))) {
                append(token.removePrefix("**").removeSuffix("**"))
            }
        } else {
            withStyle(
                SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF8FE3F4),
                    background = Color(0xFF253443)
                )
            ) {
                append(token.removeSurrounding("`"))
            }
        }
        cursor = match.range.last + 1
    }
    append(line.substring(cursor))
}


private fun openAssistantSettings(context: Context): Boolean {
    val actions = listOf(
        Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,
        Settings.ACTION_VOICE_INPUT_SETTINGS
    )
    for (action in actions) {
        try {
            context.startActivity(Intent(action))
            return true
        } catch (_: Exception) {
        }
    }
    return false
}

private const val API_BASE_URL = "https://zoi-core.onrender.com"

@Volatile private var lastBackendWarmAt = 0L

private fun warmBackend() {
    val now = SystemClock.elapsedRealtime()
    if (lastBackendWarmAt != 0L && now - lastBackendWarmAt < 5 * 60 * 1000L) return
    lastBackendWarmAt = now
    val startedAt = now
    val request = Request.Builder()
        .url("$API_BASE_URL/health")
        .get()
        .build()

    httpClient.newCall(request).enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (lastBackendWarmAt == startedAt) lastBackendWarmAt = 0L
            Log.w(
                "JaneNetwork",
                "backend_warmup_failed elapsed_ms=${SystemClock.elapsedRealtime() - startedAt}",
                e
            )
        }

        override fun onResponse(call: Call, response: Response) {
            if (!response.isSuccessful && lastBackendWarmAt == startedAt) lastBackendWarmAt = 0L
            val body = response.body?.string().orEmpty()
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            val uptimeSeconds = try {
                JSONObject(body).optDouble("uptime_seconds", -1.0)
            } catch (_: Exception) {
                -1.0
            }
            Log.i(
                "JaneNetwork",
                "backend_warmup_completed elapsed_ms=$elapsedMs server_uptime_seconds=$uptimeSeconds http=${response.code}"
            )
            response.close()
        }
    })
}

private val httpClient: OkHttpClient = OkHttpClient.Builder()
    .addInterceptor { chain ->
        val original = chain.request()
        if (original.url.encodedPath !in setOf("/v1/chat", "/v1/tts/stream", "/v1/tts")) {
            chain.proceed(original)
        } else {
            val user = FirebaseAuth.getInstance().currentUser
            val token = try {
                user?.let { Tasks.await(it.getIdToken(false)).token }
            } catch (error: Exception) {
                Log.w("JaneAuth", "firebase_id_token_fetch_failed", error)
                null
            }
            val appCheckToken = try {
                Tasks.await(FirebaseAppCheck.getInstance().getAppCheckToken(false)).token
            } catch (error: Exception) {
                Log.w("JaneAppCheck", "app_check_token_fetch_failed")
                null
            }
            val authenticatedBuilder = original.newBuilder()
            if (!token.isNullOrBlank()) authenticatedBuilder.header("Authorization", "Bearer $token")
            if (!appCheckToken.isNullOrBlank()) authenticatedBuilder.header("X-Firebase-AppCheck", appCheckToken)
            chain.proceed(authenticatedBuilder.build())
        }
    }
    .connectTimeout(20, TimeUnit.SECONDS)
    .readTimeout(90, TimeUnit.SECONDS)
    .writeTimeout(20, TimeUnit.SECONDS)
    .build()

private val mainHandler = Handler(Looper.getMainLooper())
