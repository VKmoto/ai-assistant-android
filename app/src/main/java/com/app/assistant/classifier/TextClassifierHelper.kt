package com.app.assistant.classifier

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.text.textclassifier.TextClassifier
import com.google.mediapipe.tasks.text.textclassifier.TextClassifierResult
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

class TextClassifierHelper(
    var currentModel: String = MOBILEBERT,
    val context: Context,
    val listener: TextResultsListener,
) {
    private lateinit var textClassifier: TextClassifier
    private val executor = ScheduledThreadPoolExecutor(1)

    /**
     * Модель грузится ОТЛОЖЕННО, а не на старте приложения.
     *
     * `model.tflite` весит 26 МБ и на первом запуске читается из APK: эта работа
     * конкурировала за диск и CPU с первой отрисовкой экрана (жалоба владельца
     * 2026-12-03: холодный старт до 7 секунд). Классификация нужна только когда
     * пользователь уже пишет агенту, поэтому загрузку откладываем на 4 секунды —
     * к первому сообщению модель обычно готова, а старт остаётся лёгким.
     */
    init {
        executor.schedule({ runCatching { initClassifier() } }, 4, TimeUnit.SECONDS)
    }

    fun initClassifier() {
        val baseOptionsBuilder =
            BaseOptions
                .builder()
                .setModelAssetPath(currentModel)

        try {
            val baseOptions = baseOptionsBuilder.build()
            val optionsBuilder =
                TextClassifier.TextClassifierOptions
                    .builder()
                    .setBaseOptions(baseOptions)
            val options = optionsBuilder.build()
            textClassifier = TextClassifier.createFromOptions(context, options)
        } catch (e: Exception) {
            listener.onError(
                "Text classifier failed to initialize. See error logs for details"
            )
            Log.e(
                TAG,
                "Text classifier failed to load the task with error: " + e.message,
                e
            )
        }
    }

    // Run text classification using MediaPipe Text Classifier API
    fun classify(
        text: String,
        itemId: Long,
        loadingItemId: Long,
        speak: Boolean,
    ) {
        executor.execute {
            if (!::textClassifier.isInitialized) {
                listener.onError("Text classifier not initialized", itemId, loadingItemId, speak)
                return@execute
            }

            // inferenceTime is the amount of time, in milliseconds, that it takes to
            // classify the input text.
            var inferenceTime = SystemClock.uptimeMillis()

            // Remove all punctuation before classifying
            val cleanedText = text.replace(Regex("[.,?!]"), "")
            try {
                val results = textClassifier.classify(cleanedText)

                inferenceTime = SystemClock.uptimeMillis() - inferenceTime

                listener.onResult(results, inferenceTime, text, itemId, loadingItemId, speak)
            } catch (e: Exception) {
                Log.e(TAG, "Error running classification: ${e.message}", e)
                listener.onError("Classification failed: ${e.message}", itemId, loadingItemId, speak)
            }
        }
    }

    fun shutDown() {
        try {
            executor.shutdown()
        } catch (e: Exception) {
            Log.e(TAG, "Error shutting down executor", e)
        }
    }

    interface TextResultsListener {
        fun onError(error: String)

        fun onError(
            error: String,
            itemId: Long,
            loadingItemId: Long,
            speak: Boolean
        ) {
            onError(error)
        }

        fun onResult(
            results: TextClassifierResult,
            inferenceTime: Long,
            inputText: String,
            itemId: Long,
            loadingItemId: Long,
            speak: Boolean,
        )
    }

    companion object {
        const val TAG = "TextClassifierHelper"
        const val MOBILEBERT = "model.tflite"
    }
}
