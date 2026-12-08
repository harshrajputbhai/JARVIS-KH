package com.jarvis.kh.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import java.io.File

class CloudDriveSyncEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_kh_cloud_sync", Context.MODE_PRIVATE)
    val rootDir = File(Environment.getExternalStorageDirectory(), "JARVIS_KH")

    fun getSavedDriveTreeUri(): String = prefs.getString("drive_tree_uri", "") ?: ""

    fun saveDriveTreeUri(uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: Exception) {}
        prefs.edit().putString("drive_tree_uri", uri.toString()).apply()
    }

    fun syncAllToConnectedDrive(): String {
        val uriStr = getSavedDriveTreeUri()
        if (uriStr.isBlank()) return "Pehle 'CONNECT GOOGLE DRIVE' par tap karke Drive folder chunein, Sir."
        return try {
            val treeUri = Uri.parse(uriStr)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            var count = 0
            rootDir.walkTopDown().filter { it.isFile }.forEach { localFile ->
                val targetName = "JARVIS_KH_" + localFile.relativeTo(rootDir).path.replace("/", "_")
                val createdUri = DocumentsContract.createDocument(
                    context.contentResolver,
                    parentDocUri,
                    "application/octet-stream",
                    targetName
                )
                if (createdUri != null) {
                    context.contentResolver.openOutputStream(createdUri)?.use { out ->
                        localFile.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    count++
                }
            }
            "Synced $count files (DNA Themes, Voice Packs, Notes & Modules) to Google Drive / Cloud, Sir!"
        } catch (e: Exception) {
            "Cloud Sync error: ${e.message}"
        }
    }
}
