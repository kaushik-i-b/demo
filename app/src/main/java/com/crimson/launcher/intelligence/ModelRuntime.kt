package com.crimson.launcher.intelligence

/**
 * Extension point for an optional on-device language model. A runtime is loaded only on demand,
 * never during standby, and released after inactivity or under memory pressure.
 *
 * This build ships NO model and NO inference runtime (keeps the APK small, nothing runs in the
 * background). Ordinary search and the commands above are deterministic and do not need one.
 */
interface LanguageModelRuntime {
    val name: String
    val available: Boolean
    suspend fun complete(prompt: String, maxTokens: Int = 128): String
    fun cancel()
    fun release()
}

object NoModelRuntime : LanguageModelRuntime {
    override val name = "NONE"
    override val available = false
    override suspend fun complete(prompt: String, maxTokens: Int): String = throw UnsupportedOperationException("No on-device model installed")
    override fun cancel() = Unit
    override fun release() = Unit
}
