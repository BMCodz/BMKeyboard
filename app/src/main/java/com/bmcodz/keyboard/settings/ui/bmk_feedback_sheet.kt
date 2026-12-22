/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmcodz.keyboard.R
import com.bmcodz.keyboard.i18n.I18n
import com.bmcodz.keyboard.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private const val TELEGRAM_BOT_TOKEN = "9181718711:AAHWISDkiPNDZ913gd42EfSG7ZkFs1tDDgE"
private const val TELEGRAM_CHAT_ID = "6792624462"

/** How many files one report can carry. Telegram's own limits are larger; this is plenty. */
private const val MAX_FILES = 6

/** One attached file: where it is, what it is called, and what kind it is. */
internal data class FeedbackFile(val uri: Uri, val name: String, val mime: String)

/**
 * Send Feedback: one field, one Attach, one Send.
 *
 * The report goes straight from the phone to Telegram, so there is no account, no server of ours
 * and no second step: the moment Send is tapped the message is on its way, and the sheet says
 * thank you and closes itself. Every report carries the app version, the device and the language
 * on its own, so nobody has to be asked what phone they are on.
 */
@Composable
fun FeedbackSheet(onClose: () -> Unit) = CompactDialogText {
    BMKBackClosesOverlay(onClose)
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val text = if (dark) BMKDarkText else BMKLightText
    val sub = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary
    val red = if (dark) Color(0xFFFF453A) else Color(0xFFFF3B30)

    val configured = TELEGRAM_BOT_TOKEN.isNotBlank() && TELEGRAM_CHAT_ID.isNotBlank()
    var message by remember { mutableStateOf("") }
    var files by remember { mutableStateOf<List<FeedbackFile>>(emptyList()) }
    var sending by remember { mutableStateOf(false) }
    var sent by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        val added = uris.mapNotNull { uri ->
            runCatching {
                val mime = context.contentResolver.getType(uri) ?: "application/octet-stream"
                val name = (uri.lastPathSegment ?: "file").substringAfterLast('/').ifBlank { "file" }
                FeedbackFile(uri, name, mime)
            }.getOrNull()
        }
        files = (files + added).take(MAX_FILES)
        error = null
    }

    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val appear by animateFloatAsState(if (shown) 1f else 0f, tween(220), label = "feedback")

    Box(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f * appear))
            .tapOutsideToClose { if (!sending) onClose() }
    ) {
        Column(
            Modifier.align(Alignment.BottomCenter).systemBarsPadding()
                .padding(12.dp).widthIn(max = 440.dp).fillMaxWidth()
                .alpha(appear)
                .clip(RoundedCornerShape(28.dp))
                .background(glassCard(dark).copy(alpha = if (dark) 0.98f else 0.985f))
                .border(0.8.dp, glassEdge(dark), RoundedCornerShape(28.dp))
                .keepTapsInside()
                .padding(20.dp)
                .animateContentSize()
        ) {
            // The drag handle every sheet in the app has.
            Box(
                Modifier.align(Alignment.CenterHorizontally).width(36.dp).height(4.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (dark) Color(0x33FFFFFF) else Color(0x22000000))
            )
            Spacer(Modifier.height(14.dp))
            Text(tr("Send Feedback"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = text)
            Spacer(Modifier.height(4.dp))
            Text(
                tr("Tell me what is wrong or what you would like. A photo or a video helps."),
                fontSize = 14.sp, color = sub
            )
            Spacer(Modifier.height(14.dp))

            // ---- the message. The same field the app's own alerts use: a rounded well with the
            // placeholder drawn behind the caret, so the sheet feels like the rest of Settings.
            BasicTextField(
                value = message,
                onValueChange = { if (it.length <= 4000) { message = it; error = null; copied = false } },
                textStyle = TextStyle(fontSize = 15.sp, color = text),
                cursorBrush = SolidColor(text),
                modifier = Modifier.fillMaxWidth()
                    .heightIn(min = 92.dp, max = 170.dp)
                    .verticalScroll(rememberScrollState()),
                decorationBox = { inner ->
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .background(glassCapsule(dark))
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        if (message.isEmpty()) {
                            Text(tr("What happened?"), fontSize = 15.sp, color = sub)
                        }
                        inner()
                    }
                },
            )

            // ---- attachments: a row of tiles, the add tile at the end, as iOS does it.
            Spacer(Modifier.height(14.dp))
            FeedbackAttachments(
                files = files,
                dark = dark,
                enabled = !sending,
                onPick = { picker.launch(arrayOf("image/*", "video/*")) },
                onRemove = { index -> files = files.filterIndexed { i, _ -> i != index } },
            )

            Spacer(Modifier.height(18.dp))

            // ---- the action. One rounded square, always in the same place: the arrow sends, the
            // wheel says it is going, the tick says it went, the retry arrow says it did not. The
            // shape never changes and never becomes a capsule (v7.33).
            if (!configured) {
                Text(
                    tr("Feedback is not set up in this build yet. You can copy what you wrote and send it to me directly."),
                    fontSize = 12.5.sp, color = sub
                )
                Spacer(Modifier.height(12.dp))
                GlassCapsuleButton(
                    if (copied) tr("Copied") else tr("Copy text"),
                    {
                        copyToClipboard(context, if (message.isBlank()) reportMetadata(context) else message + "\n\n" + reportMetadata(context))
                        copied = true
                    },
                    Modifier.fillMaxWidth().height(50.dp), prominent = true,
                )
            } else {
                error?.let {
                    Text(it, fontSize = 12.5.sp, color = red)
                    Spacer(Modifier.height(8.dp))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    FeedbackActionButton(
                        state = when {
                            sent -> FeedbackActionState.Done
                            sending -> FeedbackActionState.Sending
                            failed -> FeedbackActionState.Retry
                            else -> FeedbackActionState.Send
                        },
                        enabled = !sending && !sent,
                        onClick = {
                            if (sending) return@FeedbackActionButton
                            sending = true
                            failed = false
                            error = null
                            scope.launch {
                                var prepared: List<FeedbackUpload> = emptyList()
                                val result = withContext(Dispatchers.IO) {
                                    runCatching {
                                        // Photos are cut down here, off the main thread, before a
                                        // single byte goes out.
                                        prepared = prepareUploads(context, files)
                                        FeedbackSender.send(context, message, prepared) { _, _ -> }
                                    }
                                }
                                // The copies in the cache have done their job.
                                withContext(Dispatchers.IO) {
                                    prepared.forEach { runCatching { it.file?.delete() } }
                                }
                                sending = false
                                if (result.isSuccess) {
                                    sent = true
                                    delay(900)
                                    onClose()
                                } else {
                                    failed = true
                                    error = tr("Could not send it. Check the connection and try again.")
                                }
                            }
                        },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** One attachment: its picture when it is one, a mark when it is not. A 72 dp tile, 14 dp corners. */
@Composable
private fun FeedbackThumb(file: FeedbackFile, dark: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(file.uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(file.uri) {
        if (file.mime.startsWith("image/")) {
            bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(file.uri)?.use { stream ->
                        // 72 dp: sample 8 is plenty, and a 12 MP photo no longer costs 12 MB to
                        // show as a thumbnail (v7.30).
                        val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                        android.graphics.BitmapFactory.decodeStream(stream, null, options)
                    }
                }.getOrNull()
            }
        }
    }
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(glassCapsule(dark)),
        contentAlignment = Alignment.Center,
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                if (file.mime.startsWith("video/")) "▶" else "📎",
                fontSize = 22.sp,
                color = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary,
            )
        }
    }
}

/** The tile size iOS uses for an attachment strip. */
private val FeedbackTile = 72.dp

/**
 * Attachments the way iOS shows them: a strip of square tiles with a "+" tile at the end, each one
 * removable through a badge inset into its corner. No pill beside grey text, no count line (v7.31).
 */
@Composable
private fun FeedbackAttachments(
    files: List<FeedbackFile>,
    dark: Boolean,
    enabled: Boolean,
    onPick: () -> Unit,
    onRemove: (Int) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        files.forEachIndexed { index, file ->
            Box(Modifier.size(FeedbackTile)) {
                FeedbackThumb(file, dark, Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp).clip(CircleShape)
                        .background(Color(0xE6000000))
                        .clickable(enabled = enabled) { onRemove(index) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("✕", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
        if (files.size < MAX_FILES) {
            Box(
                Modifier.size(FeedbackTile).clip(RoundedCornerShape(14.dp))
                    .background(glassCapsule(dark))
                    .border(
                        0.8.dp,
                        glassEdge(dark).copy(alpha = if (dark) 0.18f else 0.9f),
                        RoundedCornerShape(14.dp),
                    )
                    .clickable(enabled = enabled, onClick = onPick),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Light,
                    color = if (dark) BMKDarkTextSecondary else BMKLightTextSecondary,
                )
            }
        }
    }
}

/** What the square is saying right now. */
private enum class FeedbackActionState { Send, Sending, Done, Retry }

/**
 * The sheet's action: one 50 × 50 dp rounded square, 14 dp corners (the same as the attachment
 * tiles above it), right-aligned at the end of the sheet. It never changes shape and never becomes a
 * capsule; only what sits inside it changes — an arrow to send, the iOS wheel while it goes, a tick
 * when it went, a retry arrow when it did not (v7.33).
 *
 * The arrow and the retry mark are the app's own vector drawables (`ic_arrow_up`, `ic_retry`) — the
 * same marks the keyboard's own send and retry keys use — and the tick is Material's `Check`, which
 * Settings already draws. All three are tinted with the button's label colour, so they carry the
 * same weight as every other filled button in the app. There is no text, so the words for a screen
 * reader live in `contentDescription`.
 */
@Composable
private fun FeedbackActionButton(
    state: FeedbackActionState,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = isSystemInDarkTheme()
    val fill = if (dark) Color(0xFFF2F2F7) else Color(0xFF1C1C1E)
    val glyph = if (dark) Color(0xFF1C1C1E) else Color.White
    val description = when (state) {
        FeedbackActionState.Sending -> tr("Sending…")
        FeedbackActionState.Done -> tr("Sent")
        FeedbackActionState.Retry -> tr("Try Again")
        FeedbackActionState.Send -> tr("Send")
    }
    Box(
        modifier
            .size(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(fill)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        when (state) {
            FeedbackActionState.Sending ->
                BMKActivityIndicator(color = glyph, modifier = Modifier.size(22.dp))
            FeedbackActionState.Done ->
                Icon(Icons.Filled.Check, null, tint = glyph, modifier = Modifier.size(24.dp))
            FeedbackActionState.Retry ->
                Icon(painterResource(R.drawable.ic_retry), null, tint = glyph, modifier = Modifier.size(22.dp))
            FeedbackActionState.Send ->
                Icon(painterResource(R.drawable.ic_arrow_up), null, tint = glyph, modifier = Modifier.size(22.dp))
        }
    }
}

// ------------------------------------------------------------------ what actually leaves the phone

internal fun reportMetadata(context: Context): String {
    val version = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        val name = info.versionName ?: "?"
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()
        "$name ($code)"
    }.getOrDefault("?")
    val device = listOf(Build.MANUFACTURER.orEmpty(), Build.MODEL.orEmpty())
        .filter { it.isNotBlank() }
        .joinToString(" ")
    return "BM Keyboard $version · $device · Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) · ${I18n.current}"
}

private fun copyToClipboard(context: Context, text: String) {
    runCatching {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        manager.setPrimaryClip(android.content.ClipData.newPlainText("BM Keyboard feedback", text))
    }
}

/**
 * The Telegram Bot API, by hand: no library, two calls.
 *
 * Text goes as sendMessage. Each file goes as sendPhoto, sendVideo or sendDocument depending on
 * what it is, and the text rides along as the caption when it fits in 1024 characters; when it
 * does not, the text is sent first as its own message. That is one request for a text-only report,
 * and one per file otherwise — as few as the API allows.
 */
private object FeedbackSender {

    /**
     * Sends one report. [onProgress] is called with the bytes written so far and the total, from
     * the IO thread, on every chunk.
     */
    suspend fun send(
        context: Context,
        message: String,
        uploads: List<FeedbackUpload>,
        onProgress: (sent: Long, total: Long) -> Unit,
    ) {
        val meta = reportMetadata(context)
        val body = if (message.isBlank()) meta else message.trim() + "\n\n" + meta
        val token = TELEGRAM_BOT_TOKEN
        val chat = TELEGRAM_CHAT_ID
        val total = if (uploads.isEmpty() || uploads.any { it.size < 0 }) -1L else uploads.sumOf { it.size }
        onProgress(0L, total)

        if (uploads.isEmpty()) {
            check(sendText(token, chat, body)) { "sendMessage" }
            return
        }
        // A caption is capped at 1024 characters; leave room for the metadata.
        val caption = if (body.length <= 1000) body else null
        if (caption == null) check(sendText(token, chat, body)) { "sendMessage" }
        var done = 0L
        uploads.forEachIndexed { index, upload ->
            val method = when {
                upload.mime.startsWith("image/") -> "sendPhoto"
                upload.mime.startsWith("video/") -> "sendVideo"
                else -> "sendDocument"
            }
            val field = when (method) {
                "sendPhoto" -> "photo"
                "sendVideo" -> "video"
                else -> "document"
            }
            val before = done
            val ok = sendFile(token, chat, method, field, upload, if (index == 0) caption else null, context) { sent, _ ->
                onProgress(before + sent, total)
            }
            check(ok) { method }
            if (upload.size > 0) done += upload.size
        }
        onProgress(done, total)
    }

    private fun endpoint(token: String, method: String) = "https://api.telegram.org/bot$token/$method"

    internal fun sendText(token: String, chat: String, text: String): Boolean = runCatching {
        val body = "chat_id=" + URLEncoder.encode(chat, "UTF-8") +
            "&disable_web_page_preview=true&text=" + URLEncoder.encode(text.take(4000), "UTF-8")
        val conn = (URL(endpoint(token, "sendMessage")).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20000
            readTimeout = 40000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setFixedLengthStreamingMode(body.toByteArray(Charsets.UTF_8).size)
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        runCatching { (if (code in 200..299) conn.inputStream else conn.errorStream)?.close() }
        conn.disconnect()
        code in 200..299
    }.getOrDefault(false)

    /**
     * One multipart request per file, written straight to the socket in 32 KB chunks.
     *
     * Two things here are the whole difference between "sent" and "seemed stuck" (v7.30): the body
     * length is declared up front, so the request starts going out immediately instead of being
     * buffered whole in memory first, and the file is copied chunk by chunk from the provider's
     * stream, so an 8 MB video is never held in memory and its progress is real.
     */
    private fun sendFile(
        token: String,
        chat: String,
        method: String,
        field: String,
        upload: FeedbackUpload,
        caption: String?,
        context: Context,
        onProgress: (Long, Long) -> Unit,
    ): Boolean = runCatching {
        val boundary = "----BMK" + System.nanoTime()
        val head = java.io.ByteArrayOutputStream().apply {
            fun part(name: String, value: String) {
                write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
                write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray(Charsets.UTF_8))
                write(value.toByteArray(Charsets.UTF_8))
                write("\r\n".toByteArray(Charsets.UTF_8))
            }
            part("chat_id", chat)
            if (!caption.isNullOrBlank()) part("caption", caption.take(1024))
            write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            write(
                ("Content-Disposition: form-data; name=\"$field\"; filename=\"" + upload.name.replace("\"", "") + "\"\r\n")
                    .toByteArray(Charsets.UTF_8)
            )
            write("Content-Type: ${upload.mime}\r\n\r\n".toByteArray(Charsets.UTF_8))
        }.toByteArray()
        val tail = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        val conn = (URL(endpoint(token, method)).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20000
            readTimeout = 90000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            // Exact length only when the bytes are our own prepared file. A provider's reported
            // size can be wrong, and a body that declares the wrong length is rejected outright;
            // chunked still streams, so nothing is buffered either way.
            if (upload.file != null && upload.size >= 0) {
                setFixedLengthStreamingMode(head.size + upload.size + tail.size)
            } else {
                setChunkedStreamingMode(32 * 1024)
            }
        }
        conn.outputStream.use { out ->
            out.write(head)
            var sent = 0L
            val input = upload.file?.inputStream()
                ?: context.contentResolver.openInputStream(upload.uri ?: error("no source"))
                ?: error("no stream")
            input.use { stream ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    sent += read
                    onProgress(sent, upload.size)
                }
            }
            out.write(tail)
            out.flush()
        }
        val code = conn.responseCode
        runCatching { (if (code in 200..299) conn.inputStream else conn.errorStream)?.close() }
        conn.disconnect()
        code in 200..299
    }.getOrDefault(false)
}

/** Whether a bot token and chat id have been pasted. */
internal fun reportConfigured(): Boolean =
    TELEGRAM_BOT_TOKEN.isNotBlank() && TELEGRAM_CHAT_ID.isNotBlank()

/**
 * Sends one plain-text report through the same bot and chat as the sheet above. Blocking, so call
 * it off the main thread. The crash reporter uses this, which means one configuration covers both.
 */
internal fun sendTelegramText(text: String): Boolean =
    reportConfigured() && FeedbackSender.sendText(TELEGRAM_BOT_TOKEN, TELEGRAM_CHAT_ID, text)
