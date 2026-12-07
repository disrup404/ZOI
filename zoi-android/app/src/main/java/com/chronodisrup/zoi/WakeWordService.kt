package com.chronodisrup.zoi

import android.app.Notification
import android.app.ActivityManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import org.json.JSONArray
import org.json.JSONObject
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.android.gms.tasks.Tasks
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * User-enabled, on-device wake-word listener.
 *
 * Wake-word audio is processed locally by sherpa-onnx. Only after "Jane"
 * is detected does Android speech recognition capture the user's command and
 * send its transcript to Jane Core.
 */
class WakeWordService : Service() {
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var keywordSpotter: KeywordSpotter? = null
    @Volatile private var keywordStream: OnlineStream? = null
    @Volatile private var audioRecord: AudioRecord? = null
    @Volatile private var recordingThread: Thread? = null
    @Volatile private var listeningForWakeWord = false
    @Volatile private var serviceActive = false
    private var speechRecognizer: SpeechRecognizer? = null
    @Volatile private var activeChatCall: Call? = null
    private var textToSpeech: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate() {
        super.onCreate()
        isRunning = false
        serviceActive = true
        createNotificationChannel()
        startAsForegroundService()
        textToSpeech = TextToSpeech(this) { result ->
            ttsReady = result == TextToSpeech.SUCCESS
            if (ttsReady) {
                textToSpeech?.language = Locale.getDefault()
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        mainHandler.post {
                            if (serviceActive && !listeningForWakeWord) startWakeWordListening()
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post {
                            if (serviceActive && !listeningForWakeWord) startWakeWordListening()
                        }
                    }
                })
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!listeningForWakeWord && speechRecognizer == null) {
            startWakeWordListening()
        }
        return START_STICKY
    }

    private fun openJanePendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(MainActivity.EXTRA_LAUNCHED_AS_ASSISTANT, true)
        }
        return PendingIntent.getActivity(
            this,
            2404,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun startAsForegroundService() {
        val stopIntent = PendingIntent.getService(
            this,
            2403,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jane voice activation is on")
            .setContentText("Wake phrases are detected on this phone. Tap to open Jane or use Turn off to stop.")
            .setContentIntent(openJanePendingIntent())
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Turn off", stopIntent).build())
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Jane wake word",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Visible notification while Jane listens for its wake phrase."
                }
            )
        }
    }

    private fun updateNotification(message: String) {
        val stopIntent = PendingIntent.getService(
            this,
            2403,
            Intent(this, WakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Jane voice assistant")
            .setContentText(message)
            .setContentIntent(openJanePendingIntent())
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "Turn off", stopIntent).build())
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }

    private fun createKeywordSpotter(): KeywordSpotter {
        val modelDir = MODEL_DIR
        val config = KeywordSpotterConfig(
            featConfig = FeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = "$modelDir/encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
                    decoder = "$modelDir/decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    joiner = "$modelDir/joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx"
                ),
                tokens = "$modelDir/tokens.txt",
                numThreads = 2,
                provider = "cpu",
                modelType = "zipformer2"
            ),
            keywordsFile = "$modelDir/keywords.txt",
            keywordsScore = 1.0f,
            keywordsThreshold = 0.25f,
            numTrailingBlanks = 1
        )
        return KeywordSpotter(assetManager = assets, config = config)
    }

    private fun startWakeWordListening() {
        if (!serviceActive || listeningForWakeWord || recordingThread?.isAlive == true) return

        try {
            if (keywordSpotter == null) keywordSpotter = createKeywordSpotter()
            val spotter = keywordSpotter ?: return
            val stream = spotter.createStream()
            keywordStream = stream

            val minBuffer = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuffer <= 0) throw IllegalStateException("This device cannot initialize the microphone.")

            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer * 2, SAMPLE_RATE / 5 * 2)
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                throw IllegalStateException("The microphone could not be initialized.")
            }

            audioRecord = recorder
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                recorder.release()
                throw IllegalStateException("Microphone recording did not start.")
            }
            isRunning = true
            listeningForWakeWord = true
            updateNotification("Listening locally for the Jane wake keyword")
            val worker = Thread(
                { processWakeWordAudio(recorder, spotter, stream) },
                "JaneWakeWord"
            )
            recordingThread = worker
            worker.start()
        } catch (error: Exception) {
            listeningForWakeWord = false
            isRunning = false
            try {
                audioRecord?.stop()
            } catch (_: Exception) {
            }
            try {
                audioRecord?.release()
            } catch (_: Exception) {
            }
            audioRecord = null
            try {
                keywordStream?.release()
            } catch (_: Exception) {
            }
            keywordStream = null
            android.util.Log.e("JaneWakeWord", "Wake-word initialization failed", error)
            updateNotification("Voice activation couldn't start. Open Jane and try again.")
        }
    }

    private fun processWakeWordAudio(
        recorder: AudioRecord,
        spotter: KeywordSpotter,
        stream: OnlineStream
    ) {
        val samplesPerRead = SAMPLE_RATE / 10
        val shortBuffer = ShortArray(samplesPerRead)
        var detected = false
        var captureError: Exception? = null

        try {
            while (listeningForWakeWord && serviceActive) {
                val count = recorder.read(shortBuffer, 0, shortBuffer.size)
                if (count < 0) throw IllegalStateException("AudioRecord stopped with error code $count")
                if (count == 0) continue

                val samples = FloatArray(count) { shortBuffer[it] / 32768.0f }
                stream.acceptWaveform(samples, sampleRate = SAMPLE_RATE)

                while (spotter.isReady(stream)) {
                    spotter.decode(stream)
                    val keyword = spotter.getResult(stream).keyword
                    if (keyword.isNotBlank()) {
                        detected = true
                        listeningForWakeWord = false
                        break
                    }
                }
                if (detected) break
            }
        } catch (error: Exception) {
            // A stop request can interrupt AudioRecord.read(); only unexpected
            // failures are surfaced. Cleanup below always releases native audio.
            if (serviceActive && listeningForWakeWord) {
                captureError = error
                android.util.Log.e("JaneWakeWord", "Wake-word audio capture failed", error)
                listeningForWakeWord = false
                isRunning = false
            }
        } finally {
            try { stream.release() } catch (_: Exception) {}
            if (keywordStream === stream) keywordStream = null
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
            } catch (_: Exception) {}
            recorder.release()
            if (audioRecord === recorder) audioRecord = null
            if (!serviceActive && keywordSpotter === spotter) {
                try { spotter.release() } catch (_: Exception) {}
                keywordSpotter = null
            }
            if (recordingThread === Thread.currentThread()) recordingThread = null
        }

        if (captureError != null && serviceActive) {
            mainHandler.post {
                updateNotification("Voice activation stopped. Open Jane to restart it.")
            }
        } else if (detected && serviceActive) {
            mainHandler.post { beginCommandCapture() }
        } else if (serviceActive && listeningForWakeWord) {
            mainHandler.post { startWakeWordListening() }
        }
    }

    private fun beginCommandCapture() {
        if (!serviceActive) return
        updateNotification("Hi! Listening for your request…")

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            speakAndResume("I heard you, but speech recognition isn't available on this phone.")
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).also { recognizer ->
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: android.os.Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onEvent(eventType: Int, params: android.os.Bundle?) {}
                    override fun onPartialResults(partialResults: android.os.Bundle?) {}

                    override fun onError(error: Int) {
                        stopSpeechRecognizer()
                        speakAndResume("I didn't catch that. Say the word Jane and try again.")
                    }

                    override fun onResults(results: android.os.Bundle?) {
                        val phrase = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                        stopSpeechRecognizer()
                        if (phrase.isNullOrBlank()) {
                            speakAndResume("I didn't catch that. Say the word Jane and try again.")
                        } else {
                            askJaneCore(phrase)
                        }
                    }
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                }
                recognizer.startListening(intent)
            }
        } catch (_: Exception) {
            stopSpeechRecognizer()
            speakAndResume("I couldn't start listening. Say the word Jane and try again.")
        }
    }

    private fun stopSpeechRecognizer() {
        try { speechRecognizer?.cancel() } catch (_: Exception) {}
        try { speechRecognizer?.destroy() } catch (_: Exception) {}
        speechRecognizer = null
    }

    private fun askJaneCore(message: String) {
        updateNotification("Thinking about your request…")
        if (FirebaseAuth.getInstance().currentUser == null) {
            JaneFirebase.ensureGuest { user, error ->
                if (!serviceActive) return@ensureGuest
                if (user == null) {
                    mainHandler.post {
                        if (serviceActive) {
                            speakAndResume(
                                error?.localizedMessage
                                    ?: "I couldn't restore your Jane account. Open Jane and try again."
                            )
                        }
                    }
                } else {
                    askJaneCore(message)
                }
            }
            return
        }
        val payload = JSONObject()
            .put("message", message)
            .put("history", JSONArray())
            .put("mode", "chat")
            .put("device_local_datetime", java.time.ZonedDateTime.now().toString())
            .put("device_timezone", java.time.ZoneId.systemDefault().id)
        val body = payload.toString().toRequestBody(
            "application/json; charset=utf-8".toMediaType()
        )
        val request = Request.Builder()
            .url("$API_BASE_URL/v1/chat")
            .post(body)
            .build()

        val call = httpClient.newCall(request)
        activeChatCall = call
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (activeChatCall === call) activeChatCall = null
                mainHandler.post {
                    if (serviceActive) speakAndResume("I couldn't reach Jane Core. Check your internet connection and try again.")
                }
            }

            override fun onResponse(call: Call, response: Response) {
                val responseBody = try {
                    response.body?.string().orEmpty()
                } catch (_: IOException) {
                    ""
                } finally {
                    response.close()
                }
                if (activeChatCall === call) activeChatCall = null
                mainHandler.post {
                    if (!serviceActive) return@post
                    if (!response.isSuccessful) {
                        speakAndResume("I couldn't get a response just now. Say the word Jane to try again.")
                        return@post
                    }
                    val responseJson = try { JSONObject(responseBody) } catch (_: Exception) { null }
                    if (responseJson == null) {
                        speakAndResume("Jane returned an unreadable response. Open Jane and try again.")
                        return@post
                    }
                    val actions = responseJson.optJSONArray("actions")
                    val legacyAction = responseJson.optJSONObject("action")
                    val reply = when {
                        actions != null && actions.length() > 1 ->
                            "That needs a multi-step plan. Open Jane and ask me there so you can review and approve each step."
                        actions != null && actions.length() == 1 ->
                            executeWakeWordAction(actions.optJSONObject(0) ?: JSONObject())
                        legacyAction != null -> executeWakeWordAction(legacyAction)
                        else -> responseJson.optString("reply")
                    }
                    if (reply.isBlank()) {
                        speakAndResume("I couldn't get a response just now. Say the word Jane to try again.")
                    } else {
                        speakAndResume(reply)
                    }
                }
            }
        })
    }

    private fun canLaunchActivityFromBackground(): Boolean {
        val processInfo = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(processInfo)
        return processInfo.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND ||
            Settings.canDrawOverlays(this)
    }

    private fun launchWakeWordActivity(intent: Intent, successMessage: String): String {
        if (!canLaunchActivityFromBackground()) {
            return "Android is preventing Jane from opening another app in the background. Tap the Jane notification to open Voice mode, or enable its floating overlay, then try again."
        }
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            successMessage
        } catch (_: Exception) {
            "Android blocked that app launch. Open Jane and try the request there."
        }
    }

    private fun executeWakeWordAction(action: JSONObject): String {
        val args = action.optJSONObject("arguments") ?: JSONObject()
        return when (action.optString("name")) {
            "set_alarm" -> {
                val hour = args.optInt("hour", -1)
                val minute = args.optInt("minute", -1)
                if (hour !in 0..23 || minute !in 0..59) {
                    "I couldn't use that alarm time. Tell me the time again."
                } else {
                    launchWakeWordActivity(
                        Intent(AlarmClock.ACTION_SET_ALARM)
                            .putExtra(AlarmClock.EXTRA_HOUR, hour)
                            .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label", "Jane alarm"))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
                        "Opening Clock to set the alarm. Confirm it there; I won't claim it is saved yet."
                    )
                }
            }
            "set_timer" -> {
                val seconds = args.optInt("seconds", -1)
                if (seconds !in 1..86400) {
                    "That timer duration isn't valid. Try a duration between one second and 24 hours."
                } else {
                    launchWakeWordActivity(
                        Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, args.optString("label", ""))
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, false),
                        "Opening Clock to set a $seconds-second timer. Confirm it there."
                    )
                }
            }
            "open_app" -> {
                val appName = args.optString("app_name").trim()
                if (appName.isBlank()) {
                    "Tell me which app to open."
                } else {
                    when (val lookup = findLaunchableApp(packageManager, appName)) {
                        is AppLaunchLookup.Found -> {
                            val launchIntent = packageManager.getLaunchIntentForPackage(lookup.app.packageName)
                            if (launchIntent == null) {
                                "Android didn't provide a launch action for ${lookup.app.label}."
                            } else {
                                launchWakeWordActivity(launchIntent, "Opening ${lookup.app.label}.")
                            }
                        }
                        is AppLaunchLookup.Ambiguous ->
                            "I found several apps matching $appName. Open Jane and choose the one you meant."
                        AppLaunchLookup.NotFound ->
                            "I couldn't find an installed app called $appName."
                    }
                }
            }
            "open_contacts" -> launchWakeWordActivity(
                Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI),
                "Opening your contacts."
            )
            "compose_sms" -> {
                val number = args.optString("phone_number").trim()
                val message = args.optString("message").trim()
                if (number.length < 3 || message.isBlank()) {
                    "I need a valid number and message before opening the text composer."
                } else {
                    launchWakeWordActivity(
                        Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
                            .putExtra("sms_body", message),
                        "Opening a text draft. Review it before sending."
                    )
                }
            }
            "compose_whatsapp_to_contact" ->
                "Open Jane to choose the contact and prepare the WhatsApp draft."
            else -> "I can answer that here, but open Jane to complete this phone action safely."
        }
    }

    private fun speakAndResume(message: String) {
        updateNotification("Jane is responding…")
        if (ttsReady && textToSpeech != null) {
            textToSpeech?.speak(message, TextToSpeech.QUEUE_FLUSH, null, "zoi-wake-response")
        } else {
            updateNotification("Response ready. Listening again shortly.")
            mainHandler.postDelayedSafe { startWakeWordListening() }
        }
    }

    private fun Handler.postDelayedSafe(action: () -> Unit) {
        postDelayed({ if (serviceActive && !listeningForWakeWord) action() }, 1200)
    }

    private fun stopWakeWordCapture() {
        listeningForWakeWord = false
        val recorder = audioRecord
        try { recorder?.stop() } catch (_: Exception) {}
        val worker = recordingThread
        worker?.interrupt()
        if (worker != null && worker !== Thread.currentThread()) {
            try {
                worker.join(750)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    override fun onDestroy() {
        isRunning = false
        serviceActive = false
        activeChatCall?.cancel()
        activeChatCall = null
        stopWakeWordCapture()
        stopSpeechRecognizer()
        // If the worker outlives the bounded join, it releases its own native
        // stream and spotter from its finally block. Do not race that cleanup.
        if (recordingThread == null) {
            try { keywordStream?.release() } catch (_: Exception) {}
            keywordStream = null
            try { keywordSpotter?.release() } catch (_: Exception) {}
            keywordSpotter = null
        }
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null
        if (Build.VERSION.SDK_INT >= 24) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        @Volatile var isRunning: Boolean = false
        const val ACTION_STOP = "com.chronodisrup.zoi.action.STOP_WAKE_WORD"
        private const val CHANNEL_ID = "zoi_wake_word"
        private const val NOTIFICATION_ID = 2402
        private const val SAMPLE_RATE = 16000
        private const val MODEL_DIR = "sherpa-onnx-kws-zipformer-gigaspeech-3.3M-2024-01-01"
        private const val API_BASE_URL = "https://zoi-core.onrender.com"

        private val httpClient: OkHttpClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val original = chain.request()
                if (original.url.encodedPath != "/v1/chat") {
                    chain.proceed(original)
                } else {
                    val user = FirebaseAuth.getInstance().currentUser
                    val token = try {
                        user?.let { Tasks.await(it.getIdToken(false)).token }
                    } catch (error: Exception) {
                        throw IOException("Jane could not refresh the signed-in session.", error)
                    }
                    if (token.isNullOrBlank()) {
                        throw IOException("Open Jane once to restore the signed-in session before using wake-word commands.")
                    }
                    val appCheckToken = try {
                        Tasks.await(FirebaseAppCheck.getInstance().getAppCheckToken(false)).token
                    } catch (error: Exception) {
                        android.util.Log.w("JaneAppCheck", "wake_word_app_check_token_fetch_failed")
                        null
                    }
                    val authenticatedBuilder = original.newBuilder()
                        .header("Authorization", "Bearer $token")
                    if (!appCheckToken.isNullOrBlank()) {
                        authenticatedBuilder.header("X-Firebase-AppCheck", appCheckToken)
                    }
                    chain.proceed(authenticatedBuilder.build())
                }
            }
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
