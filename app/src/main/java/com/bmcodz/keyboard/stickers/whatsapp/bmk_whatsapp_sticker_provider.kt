/*
 * BMKeyboard - WhatsApp sticker pack provider
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.stickers.whatsapp

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import android.os.Bundle
import android.os.ParcelFileDescriptor
import com.bmcodz.keyboard.stickers.CustomSticker
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.stickers.StickerPackStore
import java.io.File

// What WhatsApp accepts. A pack that breaks one of these is not offered at all, because WhatsApp
// rejects the whole pack rather than the sticker that broke it.
private const val MIN_STICKERS = 3
private const val MAX_STICKERS = 30
private const val STICKER_PX = 512
private const val MAX_STATIC_BYTES = 100 * 1024
private const val MAX_ANIMATED_BYTES = 500 * 1024
private const val TRAY_FILE = "tray.png"
private const val TRAY_PX = 96

/**
 * The packs this app owns, handed to WhatsApp (v7.89).
 *
 * WhatsApp reads a sticker pack through a ContentProvider with four addresses: the list of packs,
 * one pack, the stickers of a pack, and the bytes of a sticker or its sound. Once a pack is added,
 * WhatsApp owns it: the stickers appear in its own picker, and a sticker with a sound plays that
 * sound when it is tapped, which is the one thing the keyboard cannot do by committing an image
 * into the chat.
 *
 * Only packs WhatsApp will accept are offered, because WhatsApp rejects a whole pack over a single
 * bad sticker: three to thirty stickers, every one of them 512×512, still stickers up to 100KB,
 * animated ones up to 500KB, and never a mix of the two in one pack. A pack that does not qualify
 * stays in the keyboard and simply does not appear in this list.
 */
class BMKStickerContentProvider : ContentProvider() {

    companion object {
        /** The authority suffix; the application id is prepended in the manifest. */
        const val AUTHORITY_SUFFIX = ".stickercontentprovider"

        const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"
        const val STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY = "sticker_accessibility_text"
        const val STICKER_SOUND_FILE_NAME_IN_QUERY = "sticker_sound_file_name"

        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"

        private const val METADATA_CODE = 1
        private const val METADATA_CODE_FOR_SINGLE_PACK = 2
        private const val STICKERS_CODE = 3
        private const val STICKERS_ASSET_CODE = 4

        /** Logcat tag for the provider trace (v7.94): what WhatsApp asks for and what it gets. */
        const val LOG_TAG = "BMKStickerProvider"

        private const val PUBLISHER = "BMCodz"
        private const val PUBLISHER_MAIL = "bmcodz@gmail.com"

        fun authority(context: Context): String = context.packageName + AUTHORITY_SUFFIX

        /** WhatsApp's action for "add this pack". */
        const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"

        /**
         * The three extras WhatsApp reads. The id key is `sticker_pack_id` and nothing else: the
         * wrong key is not an error, it is a silent no-op, because WhatsApp opens, finds no id and
         * closes again.
         */
        const val EXTRA_PACK_ID = "sticker_pack_id"
        const val EXTRA_PACK_AUTHORITY = "sticker_pack_authority"
        const val EXTRA_PACK_NAME = "sticker_pack_name"

        /** Set on the result when WhatsApp refused the pack, with its own reason. */
        const val EXTRA_VALIDATION_ERROR = "validation_error"

        /** Consumer WhatsApp first, then Business. */
        private val WHATSAPP_PACKAGES = listOf("com.whatsapp", "com.whatsapp.w4b")

        /**
         * The intent that asks WhatsApp to add [pack], aimed at whichever WhatsApp is installed,
         * or null when neither is.
         *
         * v7.92: the pack id used to go out as `sticker_pack_identifier`, which WhatsApp does not
         * read, so it opened and closed with nothing added.
         */
        fun addIntent(context: Context, pack: StickerPack): Intent? {
            val base = Intent(ACTION_ENABLE_STICKER_PACK).apply {
                putExtra(EXTRA_PACK_ID, pack.id)
                putExtra(EXTRA_PACK_AUTHORITY, authority(context))
                putExtra(EXTRA_PACK_NAME, pack.name)
            }
            for (pkg in WHATSAPP_PACKAGES) {
                val targeted = Intent(base).setPackage(pkg)
                val resolves = runCatching {
                    context.packageManager.resolveActivity(targeted, 0) != null
                }.getOrDefault(false)
                if (resolves) return targeted
            }
            return null
        }

        /** The intent aimed at one named WhatsApp, or null when that app is not on the phone. */
        fun addIntent(context: Context, pack: StickerPack, target: String): Intent? {
            val intent = Intent(ACTION_ENABLE_STICKER_PACK).apply {
                putExtra(EXTRA_PACK_ID, pack.id)
                putExtra(EXTRA_PACK_AUTHORITY, authority(context))
                putExtra(EXTRA_PACK_NAME, pack.name)
                setPackage(target)
            }
            val resolves = runCatching {
                context.packageManager.resolveActivity(intent, 0) != null
            }.getOrDefault(false)
            return if (resolves) intent else null
        }

        /**
         * Asks WhatsApp to add [pack] without waiting for the answer. WhatsApp shows its own
         * confirmation, and from then on the pack is in its sticker picker with its sounds.
         */
        fun addToWhatsApp(context: Context, pack: StickerPack): Boolean {
            val intent = addIntent(context, pack) ?: return false
            return runCatching {
                context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
        }

        /** WhatsApp's own reason for refusing a pack, when it gave one. */
        fun validationError(data: Intent?): String? =
            data?.getStringExtra(EXTRA_VALIDATION_ERROR)?.takeIf { it.isNotBlank() }

        /** Every pack WhatsApp will take, with its tray icon made if it has none yet. */
        fun offerable(context: Context): List<StickerPack> {
            val store = StickerPackStore.get(context)
            return store.packs().mapNotNull { pack -> if (trayFile(context, store, pack) != null) pack else null }
        }
    }

    private var matcher: UriMatcher? = null

    override fun onCreate(): Boolean {
        val context = context ?: return false
        val m = UriMatcher(UriMatcher.NO_MATCH)
        val authority = authority(context)
        m.addURI(authority, METADATA, METADATA_CODE)
        m.addURI(authority, "$METADATA/*", METADATA_CODE_FOR_SINGLE_PACK)
        m.addURI(authority, "$STICKERS/*", STICKERS_CODE)
        m.addURI(authority, "$STICKERS_ASSET/*/*", STICKERS_ASSET_CODE)
        matcher = m
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? {
        val context = context ?: return null
        val store = StickerPackStore.get(context)
        val m = matcher ?: return null
        Log.i(LOG_TAG, "query ${uri}")
        return when (m.match(uri)) {
            METADATA_CODE -> {
                val cursor = MatrixCursor(arrayOf(STICKER_PACK_IDENTIFIER_IN_QUERY, STICKER_PACK_NAME_IN_QUERY, STICKER_PACK_PUBLISHER_IN_QUERY, STICKER_PACK_ICON_IN_QUERY, ANDROID_APP_DOWNLOAD_LINK_IN_QUERY, IOS_APP_DOWNLOAD_LINK_IN_QUERY, PUBLISHER_EMAIL, PUBLISHER_WEBSITE, PRIVACY_POLICY_WEBSITE, LICENSE_AGREEMENT_WEBSITE, IMAGE_DATA_VERSION, AVOID_CACHE, ANIMATED_STICKER_PACK))
                for (pack in offerable(context)) {
                    cursor.newRow()
                        .add(STICKER_PACK_IDENTIFIER_IN_QUERY, pack.id)
                        .add(STICKER_PACK_NAME_IN_QUERY, pack.name)
                        .add(STICKER_PACK_PUBLISHER_IN_QUERY, PUBLISHER)
                        .add(STICKER_PACK_ICON_IN_QUERY, TRAY_FILE)
                        .add(ANDROID_APP_DOWNLOAD_LINK_IN_QUERY, "")
                        .add(IOS_APP_DOWNLOAD_LINK_IN_QUERY, "")
                        .add(PUBLISHER_EMAIL, PUBLISHER_MAIL)
                        .add(PUBLISHER_WEBSITE, "")
                        .add(PRIVACY_POLICY_WEBSITE, "")
                        .add(LICENSE_AGREEMENT_WEBSITE, "")
                        .add(IMAGE_DATA_VERSION, pack.createdAt.toString())
                        .add(AVOID_CACHE, 0)
                        .add(ANIMATED_STICKER_PACK, if (pack.stickers.firstOrNull()?.animated == true) 1 else 0)
                }
                cursor
            }
            METADATA_CODE_FOR_SINGLE_PACK -> {
                val id = uri.lastPathSegment
                val pack = offerable(context).firstOrNull { it.id == id } ?: return null
                val cursor = MatrixCursor(arrayOf(STICKER_PACK_IDENTIFIER_IN_QUERY, STICKER_PACK_NAME_IN_QUERY, STICKER_PACK_PUBLISHER_IN_QUERY, STICKER_PACK_ICON_IN_QUERY, ANDROID_APP_DOWNLOAD_LINK_IN_QUERY, IOS_APP_DOWNLOAD_LINK_IN_QUERY, PUBLISHER_EMAIL, PUBLISHER_WEBSITE, PRIVACY_POLICY_WEBSITE, LICENSE_AGREEMENT_WEBSITE, IMAGE_DATA_VERSION, AVOID_CACHE, ANIMATED_STICKER_PACK))
                cursor.newRow()
                    .add(STICKER_PACK_IDENTIFIER_IN_QUERY, pack.id)
                    .add(STICKER_PACK_NAME_IN_QUERY, pack.name)
                    .add(STICKER_PACK_PUBLISHER_IN_QUERY, PUBLISHER)
                    .add(STICKER_PACK_ICON_IN_QUERY, TRAY_FILE)
                    .add(ANDROID_APP_DOWNLOAD_LINK_IN_QUERY, "")
                    .add(IOS_APP_DOWNLOAD_LINK_IN_QUERY, "")
                    .add(PUBLISHER_EMAIL, PUBLISHER_MAIL)
                    .add(PUBLISHER_WEBSITE, "")
                    .add(PRIVACY_POLICY_WEBSITE, "")
                    .add(LICENSE_AGREEMENT_WEBSITE, "")
                    .add(IMAGE_DATA_VERSION, pack.createdAt.toString())
                    .add(AVOID_CACHE, 0)
                    .add(ANIMATED_STICKER_PACK, if (pack.stickers.firstOrNull()?.animated == true) 1 else 0)
                cursor
            }
            STICKERS_CODE -> {
                val id = uri.lastPathSegment
                val pack = offerable(context).firstOrNull { it.id == id } ?: return null
                val store = StickerPackStore.get(context)
                val cursor = MatrixCursor(arrayOf(STICKER_FILE_NAME_IN_QUERY, STICKER_FILE_EMOJI_IN_QUERY, STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY, STICKER_SOUND_FILE_NAME_IN_QUERY))
                for (sticker in pack.stickers) {
                    // v7.94: only declare a sound WhatsApp can actually read. One sound that fails
                    // to open rejects the whole pack, and a declared-but-missing file looks exactly
                    // like that from WhatsApp's side.
                    val sound = sticker.soundFile.takeIf { name ->
                        name.isNotBlank() && store.soundFileFor(pack.id, sticker)?.isFile == true
                    }
                    val shownSound = sound ?: "none"
                    Log.i(LOG_TAG, "  row ${sticker.fileName} animated=${sticker.animated} sound=$shownSound")
                    cursor.newRow()
                        .add(STICKER_FILE_NAME_IN_QUERY, sticker.fileName)
                        .add(STICKER_FILE_EMOJI_IN_QUERY, sticker.keywords.joinToString(","))
                        .add(STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY, sticker.name)
                        .add(STICKER_SOUND_FILE_NAME_IN_QUERY, sound)
                }
                cursor
            }
            else -> null
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        Log.i(LOG_TAG, "openAssetFile $uri")
        val context = context ?: return null
        val store = StickerPackStore.get(context)
        val segments = uri.pathSegments
        if (segments.size < 3) return null
        val packId = segments[1]
        val fileName = segments[2]
        val pack = store.pack(packId) ?: return null
        val file = when {
            fileName == TRAY_FILE -> trayFile(context, store, pack)
            else -> {
                val sticker = pack.stickers.firstOrNull { it.fileName == fileName }
                if (sticker != null) store.fileFor(packId, sticker)
                else pack.stickers.firstOrNull { it.soundFile == fileName }?.let { store.soundFileFor(packId, it) }
            }
        } ?: run {
            Log.w(LOG_TAG, "  -> NOT FOUND for $uri")
            return null
        }
        Log.i(LOG_TAG, "  -> ${file.name} ${file.length()} bytes")
        val pfd = runCatching { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY) }.getOrNull()
            ?: run {
                Log.w(LOG_TAG, "  -> could not open ${file.absolutePath}")
                return null
            }
        return AssetFileDescriptor(pfd, 0, file.length())
    }

    override fun getType(uri: Uri): String? {
        val context = context ?: return null
        return when (matcher?.match(uri)) {
            METADATA_CODE -> "vnd.android.cursor.dir/vnd.${authority(context)}.$METADATA"
            METADATA_CODE_FOR_SINGLE_PACK -> "vnd.android.cursor.item/vnd.${authority(context)}.$METADATA"
            STICKERS_CODE -> "vnd.android.cursor.dir/vnd.${authority(context)}.$STICKERS"
            STICKERS_ASSET_CODE -> assetMimeType(uri.lastPathSegment)
            else -> null
        }
    }

    /**
     * The type of one asset (v7.93). Everything used to answer `image/webp`, sound files included,
     * and WhatsApp asks for a sound as an audio type: a provider that answers with the wrong type
     * refuses the read, and WhatsApp then rejects the whole pack with a bare "there's a problem
     * with this sticker pack". Mirrors `getSoundMimeType` in WhatsApp's own sample provider.
     */
    private fun assetMimeType(name: String?): String = when {
        name == null -> "image/webp"
        name == TRAY_FILE -> "image/png"
        name.endsWith(".m4a", ignoreCase = true) -> "audio/mp4"
        name.endsWith(".opus", ignoreCase = true) || name.endsWith(".ogg", ignoreCase = true) -> "audio/ogg"
        name.endsWith(".mp3", ignoreCase = true) -> "audio/mpeg"
        else -> "image/webp"
    }

    /**
     * Answers a typed read with the bytes (v7.93).
     *
     * The default implementation refuses the read when [mimeTypeFilter] does not match [getType],
     * and WhatsApp asks for a sound under an audio type. A refusal here is what turns into
     * "there's a problem with this sticker pack" for the whole pack, so the read is answered
     * whatever type was asked for.
     */
    override fun openTypedAssetFile(uri: Uri, mimeTypeFilter: String, opts: Bundle?): AssetFileDescriptor? =
        openAssetFile(uri, "r")

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

}

// ---- validity ------------------------------------------------------

/**
 * The pack's tray icon, or null when the pack is not one WhatsApp will take.
 *
 * A tray is 96×96 PNG; packs imported from elsewhere do not carry one, so the first sticker is
 * scaled down into `tray.png` inside the pack folder the first time it is asked for.
 */
private fun trayFile(context: Context, store: StickerPackStore, pack: StickerPack): File? {
    val dir = store.packDir(pack.id) ?: return null
    val stickers = pack.stickers
    if (stickers.size !in MIN_STICKERS..MAX_STICKERS) return null
    val animated = stickers.firstOrNull()?.animated ?: return null
    if (stickers.any { it.animated != animated }) return null
    val limit = if (animated) MAX_ANIMATED_BYTES else MAX_STATIC_BYTES
    for (sticker in stickers) {
        val file = store.fileFor(pack.id, sticker) ?: return null
        if (!file.isFile) return null
        if (file.length() > limit) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth != STICKER_PX || bounds.outHeight != STICKER_PX) return null
    }
    val tray = File(dir, TRAY_FILE)
    if (tray.isFile && tray.length() > 0) return tray
    val first = store.fileFor(pack.id, stickers.first()) ?: return null
    val bitmap = runCatching { BitmapFactory.decodeFile(first.path) }.getOrNull() ?: return null
    val scaled = Bitmap.createScaledBitmap(bitmap, TRAY_PX, TRAY_PX, true)
    val written = runCatching {
        tray.outputStream().use { out -> scaled.compress(Bitmap.CompressFormat.PNG, 100, out) }
    }.isSuccess
    if (scaled !== bitmap) scaled.recycle()
    bitmap.recycle()
    return if (written) tray else null
}
