package com.calcsuite.data

import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Zip container for [BackupSnapshot]: one small JSON file per section. */
object BackupIO {

    private const val MANIFEST = "manifest.json"
    private const val SETTINGS = "settings.json"
    private const val FAVOURITES = "favourites.json"
    private const val HISTORY = "history.json"
    private const val CIRCUITS = "circuits.json"

    private const val MAX_ENTRY_BYTES = 16 * 1024 * 1024
    private const val MAX_TOTAL_BYTES = 64 * 1024 * 1024

    fun writeZip(out: OutputStream, snapshot: BackupSnapshot) {
        ZipOutputStream(out).use { zip ->
            fun entry(name: String, content: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            entry(MANIFEST, BackupJson.manifestJson(snapshot))
            entry(SETTINGS, BackupJson.settingsJson(snapshot))
            entry(FAVOURITES, BackupJson.favouritesJson(snapshot))
            entry(HISTORY, BackupJson.historyJson(snapshot))
            entry(CIRCUITS, BackupJson.circuitsJson(snapshot))
        }
    }

    fun readZip(input: InputStream): BackupSnapshot {
        val entries = mutableMapOf<String, String>()
        var total = 0L
        ZipInputStream(input).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.substringAfterLast('/')
                if (name in listOf(MANIFEST, SETTINGS, FAVOURITES, HISTORY, CIRCUITS)) {
                    val bytes = zip.readBytes().also { total += it.size }
                    if (bytes.size > MAX_ENTRY_BYTES || total > MAX_TOTAL_BYTES) {
                        throw BackupException("This backup file is too large to import safely.")
                    }
                    entries[name] = bytes.toString(Charsets.UTF_8)
                } else {
                    zip.readBytes() // unknown files are skipped, sizes still count below
                }
                entry = zip.nextEntry
            }
        }
        val manifestText = entries[MANIFEST]
            ?: throw BackupException("This file is not a CalcSuite backup (missing manifest.json).")
        val (version, appVersion, exportedAt) = BackupJson.parseManifest(manifestText)
        val (favourites, recents) = BackupJson.parseFavourites(entries[FAVOURITES])
        val (presets, currentCircuit) = BackupJson.parseCircuits(entries[CIRCUITS])
        return BackupSnapshot(
            schemaVersion = version,
            appVersion = appVersion,
            exportedAt = exportedAt,
            settings = BackupJson.parseSettings(entries[SETTINGS]),
            favourites = favourites,
            recents = recents,
            history = BackupJson.parseHistory(entries[HISTORY]),
            presets = presets,
            currentCircuit = currentCircuit,
        )
    }
}
