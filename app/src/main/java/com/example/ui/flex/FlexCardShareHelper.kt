package com.example.ui.flex

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class StoryShareOutcome {
    LAUNCHED_INSTAGRAM_STORY,
    FALLBACK_SYSTEM_SHEET,
    FAILED
}

/**
 * Handles zero-permission Android 10+ MediaStore Gallery downloads (`Pictures/Morgan`),
 * direct Instagram Stories (`com.instagram.share.ADD_TO_STORY`) via FileProvider, and
 * universal Android share sheet fallback (WhatsApp Status, Telegram, Snapchat, X).
 */
object FlexCardShareHelper {
    private const val INSTAGRAM_PACKAGE = "com.instagram.android"
    private const val ACTION_INSTAGRAM_STORY = "com.instagram.share.ADD_TO_STORY"
    private const val FLEX_CACHE_DIR = "flex_cards"

    /**
     * Saves the 1080x1920 PNG directly into `Pictures/Morgan` via MediaStore.
     * Requires ZERO runtime storage permissions on Android 10+ (API 29+).
     */
    suspend fun saveToGallery(context: Context, bitmap: Bitmap): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val resolver = appCtx.contentResolver
                val fileName = "Morgan_Flex_${System.currentTimeMillis()}.png"

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                        put(
                            MediaStore.Images.Media.RELATIVE_PATH,
                            "${Environment.DIRECTORY_PICTURES}/Morgan"
                        )
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Could not create MediaStore entry")

                    try {
                        resolver.openOutputStream(uri)?.use { out ->
                            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                                error("PNG compression failed")
                            }
                        } ?: error("Could not open MediaStore output stream")

                        val publishValues = ContentValues().apply {
                            put(MediaStore.Images.Media.IS_PENDING, 0)
                        }
                        resolver.update(uri, publishValues, null, null)
                        uri
                    } catch (e: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        throw e
                    }
                } else {
                    val dir = File(
                        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                        "Morgan"
                    ).apply { mkdirs() }
                    val outFile = File(dir, fileName)
                    FileOutputStream(outFile).use { out ->
                        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                            error("PNG compression failed")
                        }
                    }
                    FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", outFile)
                }
            }
        }

    /**
     * Launches Instagram Stories directly with the rendered 1080x1920 PNG background via FileProvider.
     * Automatically falls back to [shareViaSystemSheet] if Instagram is not installed.
     */
    suspend fun shareToInstagramStory(context: Context, bitmap: Bitmap): StoryShareOutcome {
        val uri = writeTempStoryPng(context, bitmap).getOrNull() ?: return StoryShareOutcome.FAILED

        return withContext(Dispatchers.Main) {
            val igIntent = Intent(ACTION_INSTAGRAM_STORY).apply {
                setDataAndType(uri, "image/png")
                putExtra("source_application", context.packageName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }

            val resolved = runCatching {
                igIntent.resolveActivity(context.packageManager)
            }.getOrNull()

            if (resolved != null) {
                runCatching {
                    context.grantUriPermission(
                        INSTAGRAM_PACKAGE,
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    context.startActivity(igIntent)
                    StoryShareOutcome.LAUNCHED_INSTAGRAM_STORY
                }.getOrElse {
                    launchSystemChooser(context, uri)
                    StoryShareOutcome.FALLBACK_SYSTEM_SHEET
                }
            } else {
                val ok = launchSystemChooser(context, uri)
                if (ok) StoryShareOutcome.FALLBACK_SYSTEM_SHEET else StoryShareOutcome.FAILED
            }
        }
    }

    /**
     * Opens the Android system share sheet (WhatsApp Status, Telegram, Snapchat, X, etc.).
     */
    suspend fun shareViaSystemSheet(context: Context, bitmap: Bitmap): Boolean {
        val uri = writeTempStoryPng(context, bitmap).getOrNull() ?: return false
        return withContext(Dispatchers.Main) {
            launchSystemChooser(context, uri)
        }
    }

    private fun launchSystemChooser(context: Context, uri: Uri): Boolean {
        return runCatching {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("Morgan Flex Card", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(sendIntent, "Share Morgan Flex Card").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private suspend fun writeTempStoryPng(context: Context, bitmap: Bitmap): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appCtx = context.applicationContext
                val cacheFolder = File(appCtx.cacheDir, FLEX_CACHE_DIR).apply { mkdirs() }
                // Prune older temp PNGs so cache stays lightweight
                cacheFolder.listFiles()
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(4)
                    ?.forEach { runCatching { it.delete() } }

                val outFile = File(cacheFolder, "morgan_story_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                        error("Failed to compress story PNG")
                    }
                }
                FileProvider.getUriForFile(appCtx, "${appCtx.packageName}.fileprovider", outFile)
            }
        }
}
