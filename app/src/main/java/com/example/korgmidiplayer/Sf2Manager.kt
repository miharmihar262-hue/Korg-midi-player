package com.miharmusik.midiplayer

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object Sf2Manager {
    private const val PREF_NAME = "midi_sf2_prefs"
    private const val KEY_ACTIVE_PATH = "active_sf2_path"
    private const val KEY_CUSTOM_LIST = "custom_sf2_list"

    @Throws(IOException::class)
    fun importSf2(context: Context, uri: Uri, displayName: String?): File {
        val dir = File(context.filesDir, "soundfonts").apply {
            if (!exists() && !mkdirs()) {
                throw IOException("Gagal membuat folder soundfonts")
            }
        }

        val safeName = if (displayName.isNullOrBlank()) {
            "custom_${System.currentTimeMillis()}.sf2"
        } else {
            displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        }

        val dest = File(dir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(dest).use { output ->
                input.copyTo(output, bufferSize = 8192)
            }
        } ?: throw IOException("Tidak bisa membuka file SF2")

        addCustomSf2(context, dest.absolutePath)
        saveActiveSf2(context, dest.absolutePath)
        return dest
    }

    fun addCustomSf2(context: Context, path: String) {
        val prefs = prefs(context)
        val updated = HashSet(prefs.getStringSet(KEY_CUSTOM_LIST, emptySet()).orEmpty()).apply {
            add(path)
        }
        prefs.edit().putStringSet(KEY_CUSTOM_LIST, updated).apply()
    }

    fun removeCustomSf2(context: Context, path: String) {
        val prefs = prefs(context)
        val updated = HashSet(prefs.getStringSet(KEY_CUSTOM_LIST, emptySet()).orEmpty()).apply {
            remove(path)
        }
        prefs.edit().putStringSet(KEY_CUSTOM_LIST, updated).apply()

        val active = prefs.getString(KEY_ACTIVE_PATH, null)
        if (active == path) {
            prefs.edit().putString(KEY_ACTIVE_PATH, updated.firstOrNull()).apply()
        }
    }

    fun clearAllCustomSf2(context: Context) {
        prefs(context).edit()
            .remove(KEY_CUSTOM_LIST)
            .remove(KEY_ACTIVE_PATH)
            .apply()
    }

    fun getCustomSf2List(context: Context): List<File> {
        val paths = prefs(context).getStringSet(KEY_CUSTOM_LIST, emptySet()).orEmpty()
        return paths.map { File(it) }
            .filter { it.exists() && it.isFile }
            .sortedBy { it.name.lowercase() }
    }

    fun saveActiveSf2(context: Context, path: String) {
        prefs(context).edit().putString(KEY_ACTIVE_PATH, path).apply()
    }

    fun getActiveSf2(context: Context): File? {
        val path = prefs(context).getString(KEY_ACTIVE_PATH, null) ?: return null
        val file = File(path)
        return if (file.exists() && file.isFile) file else null
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
