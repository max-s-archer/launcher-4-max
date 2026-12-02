package com.maxarcher.launcher

import android.content.ComponentName
import android.content.Context
import android.util.AtomicFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The saved weather master switch and selected weather application. */
internal data class WeatherSettings(
    val enabled: Boolean = false,
    val application: LaunchableIdentity? = null,
)

/**
 * Session-scoped weather state that must survive Activity recreation but must reset when
 * the process dies. It is not persisted and contains no location or credentials.
 */
internal class WeatherRuntimeState {
    /** When the last failed round finished. Returning within 30 minutes does not retry. */
    var failureRoundAtMillis: Long = 0L

    /** Whether the last attempt found the system location service or a fix unavailable. */
    var locationUnavailable: Boolean = false
}

internal sealed interface WeatherSettingsReadState {
    data object Loading : WeatherSettingsReadState

    data class Readable(
        val settings: WeatherSettings,
    ) : WeatherSettingsReadState

    data object ReadFailure : WeatherSettingsReadState
}

/** Read and restore access to the saved weather settings for the backup journey. */
internal interface BackupWeatherAccess {
    fun currentWeatherSettings(): WeatherSettings?

    suspend fun restoreWeatherSettings(settings: WeatherSettings): Boolean
}

internal class WeatherSettingsStore internal constructor(
    private val atomicFile: AtomicFile,
) : BackupWeatherAccess {
    constructor(context: Context) : this(
        atomicFile = AtomicFile(context.filesDir.resolve(FILE_NAME)),
    )

    internal constructor(file: File) : this(
        atomicFile = AtomicFile(file),
    )

    private val mutationMutex = fileMutexes.getOrPut(
        atomicFile.baseFile.absoluteFile.normalize().path,
    ) {
        Mutex()
    }
    private val mutableState = MutableStateFlow<WeatherSettingsReadState>(
        WeatherSettingsReadState.Loading,
    )

    val state: StateFlow<WeatherSettingsReadState> = mutableState

    @Volatile
    var lastSuccessfulSettings: WeatherSettings = WeatherSettings()
        private set

    suspend fun load(): Unit = mutationMutex.withLock {
        mutableState.value = WeatherSettingsReadState.Loading
        val result = withContext(Dispatchers.IO) {
            if (!atomicFile.hasReadableSource()) {
                WeatherSettingsReadState.Readable(WeatherSettings())
            } else {
                try {
                    WeatherSettingsReadState.Readable(readDocument())
                } catch (cancellation: CancellationException) {
                    throw cancellation
                } catch (_: Exception) {
                    WeatherSettingsReadState.ReadFailure
                }
            }
        }
        // A read failure keeps the previous successful value so the durable file is
        // never treated as an empty default state.
        if (result is WeatherSettingsReadState.Readable) {
            lastSuccessfulSettings = result.settings
        }
        mutableState.value = result
    }

    fun loadBlocking(): Unit = runBlocking { load() }

    override fun currentWeatherSettings(): WeatherSettings? =
        (mutableState.value as? WeatherSettingsReadState.Readable)?.settings

    override suspend fun restoreWeatherSettings(settings: WeatherSettings): Boolean =
        replace(settings)

    suspend fun replace(settings: WeatherSettings): Boolean = mutationMutex.withLock {
        val current = (mutableState.value as? WeatherSettingsReadState.Readable)?.settings
            ?: return false
        if (current == settings) return true

        try {
            withContext(Dispatchers.IO) {
                writeDocument(settings)
                lastSuccessfulSettings = settings
                mutableState.value = WeatherSettingsReadState.Readable(settings)
            }
            true
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (_: Exception) {
            false
        }
    }

    private fun readDocument(): WeatherSettings =
        DataInputStream(BufferedInputStream(atomicFile.openRead())).use { input ->
            require(input.readInt() == MAGIC) {
                "Unrecognized weather-settings document"
            }
            require(input.readInt() in MIN_READABLE_SCHEMA_VERSION..SCHEMA_VERSION) {
                "Unsupported weather-settings schema"
            }
            val fieldCount = input.readInt()
            require(fieldCount in 0..MAX_FIELD_COUNT) {
                "Invalid weather-settings field count"
            }
            val fields = buildMap {
                repeat(fieldCount) {
                    val key = input.readUTF()
                    val value = input.readUTF()
                    require(put(key, value) == null) {
                        "Duplicate weather-settings field"
                    }
                }
            }
            require(input.read() == -1) {
                "Unexpected weather-settings data"
            }
            require(fields.keys.all { it in KNOWN_FIELDS }) {
                "Unknown weather-settings field"
            }

            WeatherSettings(
                enabled = fields[FIELD_ENABLED] == ENABLED_VALUE,
                application = fields[FIELD_APPLICATION_SERIAL]?.toLongOrNull()?.let { serial ->
                    fields[FIELD_APPLICATION_COMPONENT]
                        ?.let { ComponentName.unflattenFromString(it) }
                        ?.let { component ->
                            LaunchableIdentity(
                                profileSerialNumber = serial,
                                componentName = component,
                            )
                        }
                },
            )
        }

    private fun writeDocument(settings: WeatherSettings) {
        val fields = buildMap {
            put(FIELD_ENABLED, if (settings.enabled) ENABLED_VALUE else DISABLED_VALUE)
            settings.application?.let { application ->
                put(
                    FIELD_APPLICATION_SERIAL,
                    application.profileSerialNumber.toString(),
                )
                put(
                    FIELD_APPLICATION_COMPONENT,
                    application.componentName.flattenToString(),
                )
            }
        }
        var outputStream: FileOutputStream? = atomicFile.startWrite()
        try {
            val output = DataOutputStream(BufferedOutputStream(checkNotNull(outputStream)))
            output.writeInt(MAGIC)
            output.writeInt(SCHEMA_VERSION)
            output.writeInt(fields.size)
            fields.forEach { (key, value) -> output.writeField(key, value) }
            output.flush()
            atomicFile.finishWrite(outputStream)
            outputStream = null
        } catch (exception: Exception) {
            outputStream?.let(atomicFile::failWrite)
            throw exception
        }
    }

    private fun DataOutputStream.writeField(key: String, value: String) {
        writeUTF(key)
        writeUTF(value)
    }

    private fun AtomicFile.hasReadableSource(): Boolean =
        baseFile.exists() || File(baseFile.path + BACKUP_SUFFIX).exists()

    private companion object {
        val fileMutexes = ConcurrentHashMap<String, Mutex>()
        const val FILE_NAME = "weather-settings.bin"
        const val BACKUP_SUFFIX = ".bak"
        const val MAGIC = 0x57535431
        const val MIN_READABLE_SCHEMA_VERSION = 1
        const val SCHEMA_VERSION = 1
        const val MAX_FIELD_COUNT = 16
        const val FIELD_ENABLED = "enabled"
        const val FIELD_APPLICATION_SERIAL = "application_serial"
        const val FIELD_APPLICATION_COMPONENT = "application_component"
        const val ENABLED_VALUE = "true"
        const val DISABLED_VALUE = "false"
        val KNOWN_FIELDS = setOf(
            FIELD_ENABLED,
            FIELD_APPLICATION_SERIAL,
            FIELD_APPLICATION_COMPONENT,
        )
    }
}
