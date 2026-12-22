/*
 * BM Keyboard - in-app legal pages
 * Copyright (C) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. Licensed under the Apache License, Version 2.0:
 * see the LICENSE file at the root of the project, or the Licences page in Settings.
 *
 * The privacy policy and the licence texts ship inside the APK as the .md files in
 * assets/legal, so they can be read with no connection and no browser. The licence list
 * also sits at the root of the repository (LICENSE, THIRD_PARTY_NOTICES.md), so the in-app
 * copy and the repo copy can be diffed against each other.
 *
 * Rendered by a small markdown subset: # and ## headings, "- " bullets, |table|
 * rows, ``` code blocks and paragraphs. Anything else shows as its own line, which
 * is what the documents are written in.
 */

package com.bmcodz.keyboard.settings.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bmcodz.keyboard.i18n.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The legal documents, as routes the Settings screen can open and files it can read. */
object BMKLegalDocs {

    const val PRIVACY = "legal-privacy"
    /** Drawn by BMKCreditsBody, not read from a file: its four contact lines have to be tappable. */
    const val CREDITS = "legal-credits"
    const val LICENSES = "legal-licenses"

    /** Every route this object answers, in the order the About rows list them. */
    val routes = listOf(PRIVACY, CREDITS, LICENSES)

    fun isLegalRoute(route: String): Boolean = route in routes

    /** The asset behind a route, or null when the route is not one of ours. */
    fun assetFor(route: String): String? = when (route) {
        PRIVACY -> "legal/privacy-policy.md"
        CREDITS -> null
        LICENSES -> "legal/licenses.md"
        else -> null
    }

    /** The page title. Kept here so the route name appears in one file only. */
    fun titleFor(route: String): String? = when (route) {
        PRIVACY -> "Privacy Policy"
        CREDITS -> "Credits"
        LICENSES -> "Licences"
        else -> null
    }

    /**
     * The document text. A build that lost its assets still opens the page and says so,
     * instead of showing an empty screen with no explanation.
     */
    fun read(context: Context, route: String): String {
        val name = assetFor(route) ?: return ""
        return try {
            context.assets.open(name).bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            tr("This document is missing from this build. The full text is in the project's repository: PRIVACY.md, LICENSE and THIRD_PARTY_NOTICES.md.")
        }
    }
}

private enum class BMKLegalBlockKind { HEADING, BODY, BULLET, PRE }

private class BMKLegalBlock(val kind: BMKLegalBlockKind, val text: String)

/**
 * The Credits page: the app, who makes it, and the four ways to reach him.
 *
 * Drawn here rather than read from a markdown file because every line is an action: a website, an
 * email address, a Facebook page and a WhatsApp number in plain text are not something a reader can
 * do anything with. The licence texts are deliberately not on this page; the last line says where
 * they are.
 */
@Composable
fun BMKCreditsBody(dark: Boolean) {
    val context = LocalContext.current
    val open: (String) -> Unit = { url ->
        runCatching {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
        Unit
    }

    Column(Modifier.fillMaxWidth()) {
        V7Card {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 14.dp)) {
                Text(
                    text = tr("BM Keyboard"),
                    fontSize = V7Type.row,
                    lineHeight = V7Type.rowLine,
                    fontWeight = FontWeight.SemiBold,
                    color = v7Text(dark)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = tr("Made by Basem Mohamed (bmcodz), 2026."),
                    fontSize = V7Type.sub,
                    lineHeight = V7Type.subLine,
                    color = v7Sub(dark)
                )
                Spacer(Modifier.height(10.dp))
                // What the page is actually for, as far as he is concerned: the people who chose
                // the keyboard. Warm and one line, in his own voice rather than a house style.
                Text(
                    text = tr("Thanks to everyone who picked BM Keyboard and types with it every day."),
                    fontSize = V7Type.value,
                    lineHeight = V7Type.valueLine,
                    color = v7Text(dark)
                )
            }
        }

        V7SectionHeader("Contact", dark)
        V7Card {
            BMKCreditLink("Website", "bmcodz.github.io/BMKeyboard", dark) {
                open("https://bmcodz.github.io/BMKeyboard/")
            }
            BMKCreditLink("Email", "bmbzns@gmail.com", dark) {
                open("mailto:bmbzns@gmail.com")
            }
            BMKCreditLink("Facebook", "facebook.com/dr.dasem", dark) {
                open("https://www.facebook.com/dr.dasem/")
            }
            BMKCreditLink("WhatsApp", "+20 107 015 0251", dark, showDivider = false) {
                open("https://wa.me/201070150251")
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = tr("The licences for the libraries this app uses are on the Licences page."),
            fontSize = V7Type.sub,
            lineHeight = V7Type.subLine,
            color = v7Sub(dark),
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** One contact line: the label, the address in grey, and a chevron, the width of a Settings row. */
@Composable
private fun BMKCreditLink(
    title: String,
    value: String,
    dark: Boolean,
    showDivider: Boolean = true,
    onClick: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(start = 16.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tr(title),
                fontSize = V7Type.row,
                lineHeight = V7Type.rowLine,
                color = v7Text(dark),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                fontSize = V7Type.value,
                lineHeight = V7Type.valueLine,
                color = v7Sub(dark),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 4.dp).widthIn(max = 190.dp)
            )
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = v7Chevron(dark),
                modifier = Modifier.size(18.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = v7Hairline(dark),
                thickness = 0.5.dp,
                modifier = Modifier.padding(start = 16.dp)
            )
        }
    }
}

/**
 * Markdown to blocks. Deliberately small: the documents use headings, bullets, a few
 * tables and code blocks for the licence texts, and nothing else.
 */
private fun bmkLegalBlocks(markdown: String): List<BMKLegalBlock> {
    val out = ArrayList<BMKLegalBlock>()
    val para = StringBuilder()
    val pre = StringBuilder()
    var inPre = false

    fun flushPara() {
        if (para.isNotBlank()) {
            out.add(BMKLegalBlock(BMKLegalBlockKind.BODY, bmkLegalInline(para.toString().trim())))
            para.setLength(0)
        }
    }

    for (raw in markdown.lines()) {
        val line = raw.trimEnd()
        val t = line.trim()
        if (t.startsWith("```")) {
            if (inPre) {
                out.add(BMKLegalBlock(BMKLegalBlockKind.PRE, pre.toString().trimEnd()))
                pre.setLength(0)
                inPre = false
            } else {
                flushPara()
                inPre = true
            }
            continue
        }
        if (inPre) {
            pre.append(line).append('\n')
            continue
        }
        when {
            t.isEmpty() -> flushPara()
            // The page title is drawn by the Settings screen; the document's own H1 would
            // repeat it word for word.
            t.startsWith("# ") -> flushPara()
            t.startsWith("## ") -> {
                flushPara()
                out.add(BMKLegalBlock(BMKLegalBlockKind.HEADING, bmkLegalInline(t.removePrefix("## ").trim())))
            }
            t.startsWith("|") -> {
                flushPara()
                val cells = t.trim('|').split('|').map { it.trim() }
                if (cells.any { it.isNotEmpty() } && cells.none { it.matches(Regex("^:?-{2,}:?$")) }) {
                    out.add(BMKLegalBlock(BMKLegalBlockKind.BODY, cells.filter { it.isNotEmpty() }.joinToString("  ·  ") { bmkLegalInline(it) }))
                }
            }
            t.startsWith("- ") -> {
                flushPara()
                out.add(BMKLegalBlock(BMKLegalBlockKind.BULLET, bmkLegalInline(t.removePrefix("- ").trim())))
            }
            else -> {
                if (para.isNotEmpty()) para.append(' ')
                para.append(t)
            }
        }
    }
    flushPara()
    if (inPre && pre.isNotBlank()) out.add(BMKLegalBlock(BMKLegalBlockKind.PRE, pre.toString().trimEnd()))
    return out
}

/** Strips the inline markers the documents use, so the text reads as text. */
private fun bmkLegalInline(text: String): String = text
    .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
    .replace(Regex("`(.+?)`"), "$1")
    .replace(Regex("\\[([^]]+)]\\(([^)]+)\\)"), "$1 ($2)")

/**
 * One legal document, drawn in the Settings page. Read-only and selectable, so a line
 * can be copied out if someone needs to quote it.
 */
@Composable
fun BMKLegalBody(route: String, dark: Boolean) {
    // The Credits page is drawn, not parsed: it carries four links that have to open something.
    if (route == BMKLegalDocs.CREDITS) {
        BMKCreditsBody(dark)
        return
    }
    val context = LocalContext.current
    val markdown by produceState(initialValue = "", route) {
        value = withContext(Dispatchers.IO) { BMKLegalDocs.read(context, route) }
    }
    val blocks = remember(markdown) { bmkLegalBlocks(markdown) }

    val bodyColor = if (dark) Color(0xFFE5E5EA) else Color(0xFF1C1C1E)
    val headingColor = if (dark) Color.White else Color.Black
    val preBg = if (dark) Color(0xFF1C1C1E) else Color(0xFFF7F7F9)
    val preColor = if (dark) Color(0xFFC7C7CC) else Color(0xFF3A3A3C)

    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
        if (blocks.isEmpty()) {
            Text(
                tr("Opening…"),
                style = TextStyle(fontSize = 15.sp, color = bodyColor),
                modifier = Modifier.padding(bottom = 12.dp)
            )
            return@Column
        }
        SelectionContainer {
            Column(Modifier.fillMaxWidth()) {
                for (block in blocks) {
                    when (block.kind) {
                        BMKLegalBlockKind.HEADING -> {
                            Spacer(Modifier.height(14.dp))
                            Text(
                                block.text,
                                style = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = headingColor),
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        BMKLegalBlockKind.BODY -> Text(
                            block.text,
                            style = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = bodyColor),
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        BMKLegalBlockKind.BULLET -> Text(
                            "•  ${block.text}",
                            style = TextStyle(fontSize = 15.sp, lineHeight = 21.sp, color = bodyColor),
                            modifier = Modifier.padding(start = 2.dp, bottom = 6.dp)
                        )
                        BMKLegalBlockKind.PRE -> Text(
                            block.text,
                            style = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontFamily = FontFamily.Monospace, color = preColor),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(preBg)
                                .padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}
