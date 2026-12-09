@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package com.coffeedial

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeViewport
import com.coffeedial.auth.WasmAuthRepository
import com.coffeedial.backup.BackupFiles
import com.coffeedial.data.SnapshotRepository
import com.coffeedial.data.SnapshotStore
import com.coffeedial.ui.App
import kotlin.js.JsString
import kotlin.js.Promise
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.await
import kotlinx.coroutines.launch

private external object CoffeeBrowser {
    fun read(): Promise<JsString>
    fun write(expected: String, next: String): Promise<JsString>
    fun download(text: String)
    fun pick(done: (String, String) -> Unit)
    fun pickPhoto(done: (String, String) -> Unit)
    fun ready()
    fun failed()
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() {
    MainScope().launch {
        try {
            val repository = SnapshotRepository.open(object : SnapshotStore {
                override suspend fun read(): String? =
                    CoffeeBrowser.read().await().toString().ifEmpty {
                        null
                    }
                override suspend fun compareAndSet(expected: String?, next: String): Boolean =
                    CoffeeBrowser.write(expected ?: "", next).await().toString() == "ok"
            })
            val files = BackupFiles()
            files.exportAction = {
                try {
                    CoffeeBrowser.download(requireNotNull(files.pendingExport))
                    files.finish("i18n.backup_download_ready")
                } catch (_: Exception) {
                    files.finish("i18n.could_not_download")
                }
            }
            files.importAction = {
                CoffeeBrowser.pick { text, error ->
                    when {
                        error.isNotEmpty() -> files.finish(error)
                        text.isEmpty() -> files.finish(null)
                        else -> files.receiveImport(text)
                    }
                }
            }
            files.photos.action =
                {
                    CoffeeBrowser.pickPhoto { jpeg, error ->
                        files.photos.finish(jpeg, error.ifEmpty { null })
                    }
                }
            val authRepository = WasmAuthRepository()
            ComposeViewport("app") {
                LaunchedEffect(Unit) {
                    // Keep the shell loading line until the first frame is composed.
                    CoffeeBrowser.ready()
                }
                App(repository, files, authRepository, localWeb = false)
            }
        } catch (error: Exception) {
            println("Coffee Dial startup: ${error.stackTraceToString()}")
            CoffeeBrowser.failed()
        }
    }
}
