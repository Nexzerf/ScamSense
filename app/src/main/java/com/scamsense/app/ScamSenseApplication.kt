package com.scamsense.app

import android.app.Application
import android.content.Context
import com.scamsense.app.data.AssistantClient
import com.scamsense.app.data.BlobStore
import com.scamsense.app.data.HistoryRepository
import com.scamsense.app.data.InMemoryBlobStore
import com.scamsense.app.data.SecureFileStore
import com.scamsense.app.data.SettingsRepository
import com.scamsense.core.engine.ScamAnalyzer

class ScamSenseApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

/**
 * Manual dependency injection: the object graph is tiny, so a DI framework would only
 * add startup time and APK size.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val settingsRepository = SettingsRepository(secureStore(context, "settings.bin"))
    /** Rules, plus the AI message model once it is downloaded (and not switched off). */
    val analyzer: ScamAnalyzer by lazy {
        ScamAnalyzer(messageModel = {
            com.scamsense.app.ai.MessageAi.current(appContext, settingsRepository.settings.value.messageAi)
        })
    }
    val historyRepository = HistoryRepository(secureStore(context, "history.bin"))
    val blockedCallLog = com.scamsense.app.data.BlockedCallLog(secureStore(context, "blocked_calls.bin"))
    val assistantClient = AssistantClient()

    private fun secureStore(context: Context, name: String): BlobStore =
        runCatching { SecureFileStore(context.applicationContext, name) }
            .getOrElse { InMemoryBlobStore() }
}
