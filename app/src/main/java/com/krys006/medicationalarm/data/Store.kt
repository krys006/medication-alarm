package com.krys006.medicationalarm.data

import android.content.Context
import android.util.AtomicFile
import com.krys006.medicationalarm.domain.AppData
import com.krys006.medicationalarm.domain.Codec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Keeps [AppData] in one file. It lives in device-protected storage, so alarms can be read
 * after a restart even before the phone is unlocked.
 */
class Store(context: Context) {
    private val dir = context.createDeviceProtectedStorageContext().filesDir
    private val file = AtomicFile(File(dir, "medicines.json"))
    private val state: MutableStateFlow<AppData>

    /** True when a saved file exists but could not be read. The unreadable file is kept. */
    val damaged = MutableStateFlow(false)
    val data: StateFlow<AppData> get() = state

    init {
        val loaded = if (!file.baseFile.exists() && !File(dir, "medicines.json.bak").exists()) AppData() else try {
            Codec.decode(file.readFully().decodeToString())
        } catch (_: Exception) {
            damaged.value = true
            runCatching { file.baseFile.copyTo(File(dir, "unreadable-${System.currentTimeMillis()}.json")) }
            AppData()
        }
        state = MutableStateFlow(loaded)
    }

    @Synchronized
    fun edit(change: (AppData) -> AppData) {
        val old = state.value
        val new = change(old)
        if (new == old) return
        val out = file.startWrite()
        try {
            out.write(Codec.encode(new).encodeToByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        state.value = new
    }
}
