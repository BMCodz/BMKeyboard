/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.writingtools

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.bmcodz.keyboard.settings.KeyboardPreferences
import com.bmcodz.keyboard.theme.ThemeColors
import com.bmcodz.keyboard.view.GlassUi

/**
 * The AI panel: the page that replaces the keys when the sparkle in the bar (or the toolbar's
 * Translate neighbour) is tapped.
 *
 * It is one panel with six states and one job per state — [State.MENU] what can be done,
 * [State.DESCRIBE] typing the request, [State.RUNNING] waiting, [State.RESULT] the answer with
 * Copy / Insert / Replace, [State.ERROR] what went wrong and the way out, [State.SETUP] how to
 * connect an AI service. Every state draws the same three parts: a header that says where you
 * are and gives one way back, a body, and (where it applies) one row of actions.
 *
 * What it does with the text is stated on screen, not implied: Replace says whether it will
 * replace the selection or the text before the cursor, Insert always types at the cursor, and
 * Copy never touches the editor.
 *
 * No new dependency and no new network call: the same [GeminiWritingToolsClient] and the same
 * on-device [WritingToolsEngine] the app already shipped, and Translate hands the text to the
 * keyboard's own Translate mode instead of growing a second translator.
 */
class WritingToolsPanelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    /** What the panel can do. [task] is null for Translate, which the keyboard translates. */
    enum class Tool(val title: String, val icon: String, val task: WritingToolsTask?) {
        PROOFREAD("Fix grammar", "ic_wt_proofread", WritingToolsTask.PROOFREAD),
        REWRITE("Rewrite", "ic_wt_rewrite", WritingToolsTask.REWRITE),
        CONCISE("Shorten", "ic_wt_concise", WritingToolsTask.CONCISE),
        TRANSLATE("Translate", "ic_translate", null),
        CUSTOM("Your change", "ic_wt_compose", WritingToolsTask.CUSTOM),
        FRIENDLY("Friendly", "ic_wt_friendly", WritingToolsTask.FRIENDLY),
        PROFESSIONAL("Professional", "ic_wt_professional", WritingToolsTask.PROFESSIONAL),
        SUMMARY("Summary", "ic_wt_summary", WritingToolsTask.SUMMARY),
        KEY_POINTS("Key points", "ic_wt_keypoints", WritingToolsTask.KEY_POINTS),
        LIST("List", "ic_wt_list", WritingToolsTask.LIST),
        TABLE("Table", "ic_wt_table", WritingToolsTask.TABLE);

        /** The four that get a button of their own on the first screen. */
        val quick: Boolean get() = this == PROOFREAD || this == REWRITE || this == CONCISE || this == TRANSLATE
    }

    /** Which of the six surfaces is showing. */
    enum class State { MENU, DESCRIBE, RUNNING, RESULT, ERROR, SETUP }

    /** Replace the source text with the result (the selection, or the text before the cursor). */
    var onReplace: ((String) -> Unit)? = null
    /** Type the result at the cursor, leaving the source where it is. */
    var onInsert: ((String) -> Unit)? = null
    /** Hand the text to the keyboard's Translate mode. */
    var onTranslateRequested: ((String) -> Unit)? = null
    var onClose: (() -> Unit)? = null
    /** The describe field was tapped: the host shows the keys and routes typing here. */
    var onDescribeRequested: (() -> Unit)? = null
    /** Typing the request is over (sent, or backed out): the host restores the full panel. */
    var onDescribeFinished: (() -> Unit)? = null

    private val prefs = KeyboardPreferences(context)
    private val client = GeminiWritingToolsClient(context)
    /** The keyboard's spell checker, used by offline Proofread. */
    var speller: ((String, List<String>) -> String?)? = null
    private val local by lazy { WritingToolsEngine(speller) }
    private var scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var job: Job? = null

    private var theme: ThemeColors = ThemeColors.Light
    private val ui = GlassUi(context, theme)
    private val header = LinearLayout(context)
    private val body = FrameLayout(context)

    private var state = State.MENU
    private var sourceText = ""
    private var hasSelection = false
    private var lastTool: Tool? = null
    private var lastResult = ""
    private var lastError: Throwable? = null
    private var offline = false
    /** Text of the answer being shown, so the action row can hand it to the editor. */
    private var shownResult = ""

    /** Text typed into "Describe your change". */
    var instruction = ""
        private set
    var isDescribing = false
        private set

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.TRANSPARENT)
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setPadding(ui.dp(14f), ui.dp(10f), ui.dp(10f), ui.dp(4f))
        addView(header, LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(52f)))
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    /** Where the panel is right now (tests and the host). */
    fun stateForTest(): State = state

    fun applyTheme(t: ThemeColors) {
        theme = t
        ui.theme = t
        render()
    }

    /** Opens the panel for [text]: the selection, or the paragraph before the cursor. */
    fun open(text: String, selection: Boolean = false) {
        sourceText = text
        hasSelection = selection
        instruction = ""
        isDescribing = false
        lastTool = null
        lastResult = ""
        shownResult = ""
        // No key and the user already said "not now": go straight to the on-device tools.
        offline = !prefs.aiConfigured && prefs.writingToolsSetupDeclined
        state = if (!prefs.aiConfigured && !offline) State.SETUP else State.MENU
        render()
    }

    fun close() {
        cancelWork()
        isDescribing = false
    }

    override fun onDetachedFromWindow() {
        cancelWork()
        scope.cancel()
        scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
        super.onDetachedFromWindow()
    }

    private fun cancelWork() {
        job?.cancel(); job = null
        // A blocking HTTP read does not stop on job.cancel(): drop the socket as well, so
        // closing the sheet or tapping Back ends the request instead of leaving it to run.
        client.cancel()
    }

    /** True while a request is in flight, so the host can keep the keys hidden. */
    val isWorking: Boolean get() = state == State.RUNNING

    // ---------------------------------------------------------------- header

    /**
     * The header is the panel's one constant: the sparkle (the AI mark, from the app icon), the
     * title of the state, and the two buttons that always mean the same thing — back to the
     * previous state, and close the panel.
     */
    private fun buildHeader(title: String, back: Boolean) {
        header.removeAllViews()
        if (back) {
            header.addView(ui.circleButton("ic_chevron_right", tr("Back")) {
                cancelWork()
                // Leaving the prompt gives the keys back to the host before the menu is drawn,
                // so the panel is never a full menu squeezed into the prompt's small height.
                if (isDescribing) { isDescribing = false; onDescribeFinished?.invoke(); return@circleButton }
                state = State.MENU
                render()
            }.apply { rotation = 180f; (layoutParams as LayoutParams).marginEnd = ui.dp(10f) })
        } else {
            header.addView(sparkle(26f), LayoutParams(ui.dp(26f), ui.dp(26f)).apply { marginEnd = ui.dp(10f) })
        }
        header.addView(
            ui.text(title, 18f, bold = true).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END },
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        )
        header.addView(ui.circleButton("ic_xmark", tr("Close")) { cancelWork(); onClose?.invoke() })
    }

    /** The AI mark: the app icon's sparkle, as a VectorDrawable so it stays sharp at any size. */
    private fun sparkle(sizeDp: Float, tint: Int = theme.textPrimary) = ImageView(context).apply {
        setImageDrawable(ui.icon("ic_ai_sparkle"))
        setColorFilter(tint)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = tr("AI")
        val p = ui.dp(sizeDp * 0.12f); setPadding(p, p, p, p)
        layoutParams = LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp))
    }

    private fun tr(s: String) = com.bmcodz.keyboard.i18n.tr(s)

    // ---------------------------------------------------------------- render

    /** Draws the state that [state] names. Every transition goes through here. */
    private fun render() {
        when (state) {
            State.MENU -> showMenu()
            State.DESCRIBE -> beginDescribe()
            State.RUNNING -> showLoading(lastTool ?: Tool.REWRITE)
            State.RESULT -> showResult(lastTool ?: Tool.REWRITE, lastResult)
            State.ERROR -> showError(lastError ?: RuntimeException("Something went wrong."))
            State.SETUP -> showSetup()
        }
    }

    private fun bodyScroll(content: View): ScrollView = ScrollView(context).apply {
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_NEVER
        clipToPadding = false
        addView(content, ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private fun contentColumn(): LinearLayout = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(ui.dp(12f), 0, ui.dp(12f), ui.dp(10f))
    }

    private fun card(): LinearLayout = LinearLayout(context).apply {
        orientation = VERTICAL
        background = ui.rounded(ui.cardColor(), 18f, ui.hairline())
    }

    // ---------------------------------------------------------------- MENU

    private fun showMenu() {
        cancelWork()
        state = if (isDescribing) State.DESCRIBE else State.MENU
        if (isDescribing) { beginDescribe(); return }
        buildHeader(tr("AI"), back = false)
        body.removeAllViews()
        val col = contentColumn()
        col.addView(sourceCard(), lp(top = ui.dp(2f)))
        col.addView(quickActions(), lp(top = ui.dp(10f)))
        col.addView(describeField(), lp(top = ui.dp(10f), height = ui.dp(46f)))
        // The custom prompt is the field above, so it is not repeated in the list.
        val more = Tool.entries.filter { !it.quick && it != Tool.CUSTOM }
        if (sourceText.isNotBlank()) col.addView(moreCard(more), lp(top = ui.dp(10f)))
        col.addView(statusLine(), lp(top = ui.dp(10f)))
        body.addView(bodyScroll(col), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    private fun lp(top: Int = 0, height: Int = LayoutParams.WRAP_CONTENT): LayoutParams =
        LayoutParams(LayoutParams.MATCH_PARENT, height).apply { topMargin = top }

    /**
     * What the actions will work on, said plainly. A selection is named as one; otherwise it is
     * the paragraph before the cursor, which is what the host sent.
     */
    private fun sourceCard(): View = card().apply {
        setPadding(ui.dp(14f), ui.dp(11f), ui.dp(14f), ui.dp(12f))
        addView(ui.text(if (hasSelection) tr("YOUR SELECTION") else tr("THE TEXT BEFORE THE CURSOR"), 11f, theme.textSecondary, bold = true))
        if (sourceText.isBlank()) {
            addView(ui.text(tr("Nothing to work on yet. Describe what to write below."), 14f, theme.textSecondary).apply {
                setPadding(0, ui.dp(5f), 0, 0)
            })
        } else {
            addView(ui.text(sourceText.trim(), 14f, theme.textPrimary).apply {
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setPadding(0, ui.dp(5f), 0, 0)
            })
        }
    }

    /** The four actions worth a button: fix grammar, rewrite, shorten, translate. */
    private fun quickActions(): View {
        val row = LinearLayout(context).apply { orientation = HORIZONTAL }
        val tools = Tool.entries.filter { it.quick }
        for ((i, tool) in tools.withIndex()) {
            val enabled = when {
                tool == Tool.TRANSLATE -> sourceText.isNotBlank() && onTranslateRequested != null
                else -> true
            }
            row.addView(quickButton(tool, enabled), LayoutParams(0, ui.dp(56f), 1f).apply {
                if (i > 0) marginStart = ui.dp(8f)
            })
        }
        return row
    }

    private fun quickButton(tool: Tool, enabled: Boolean): View = LinearLayout(context).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        background = ui.card(16f)
        alpha = if (enabled) 1f else 0.45f
        addView(sparkleOr(tool.icon, 20f))
        addView(ui.text(tool.title, 12.5f, theme.textPrimary, bold = true).apply {
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(ui.dp(2f), ui.dp(5f), ui.dp(2f), 0)
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        contentDescription = tr(tool.title)
        isEnabled = enabled
        setOnClickListener { if (enabled) run(tool) }
    }

    /** The tool's own icon, or the sparkle for the AI action that has no icon of its own. */
    private fun sparkleOr(icon: String, sizeDp: Float): View {
        val drawable = ui.icon(icon)
        return ImageView(context).apply {
            if (drawable != null) {
                setImageDrawable(drawable)
                setColorFilter(theme.accentBlue)
            } else {
                setImageDrawable(ui.icon("ic_ai_sparkle"))
                setColorFilter(theme.accentBlue)
            }
            layoutParams = LayoutParams(ui.dp(sizeDp), ui.dp(sizeDp))
        }
    }

    /** The rest of the tools, as one inset-grouped card: a row each, like iOS lists. */
    private fun moreCard(tools: List<Tool>): View = card().apply {
        clipToOutline = true
        tools.forEachIndexed { i, tool ->
            addView(toolRow(tool), LayoutParams(LayoutParams.MATCH_PARENT, ui.dp(46f)))
            if (i < tools.lastIndex) addView(ui.separator(46f))
        }
    }

    private fun toolRow(tool: Tool): View = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ui.dp(14f), 0, ui.dp(12f), 0)
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(ui.pressColor()),
            null, android.graphics.drawable.ColorDrawable(Color.WHITE)
        )
        addView(ImageView(context).apply {
            setImageDrawable(ui.icon(tool.icon)); setColorFilter(theme.textPrimary)
            layoutParams = LayoutParams(ui.dp(19f), ui.dp(19f)).apply { marginEnd = ui.dp(12f) }
        })
        addView(ui.text(tool.title, 15.5f).apply { maxLines = 1 }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(ImageView(context).apply {
            setImageDrawable(ui.icon("ic_chevron_right")); setColorFilter(theme.textSecondary)
            layoutParams = LayoutParams(ui.dp(16f), ui.dp(16f))
        })
        isClickable = true
        contentDescription = tr(tool.title)
        setOnClickListener { run(tool) }
    }

    /** One line at the bottom: what is doing the work, and how to change it. */
    private fun statusLine(): View {
        val onDevice = offline || !prefs.aiConfigured
        val label = when {
            onDevice -> tr("On-device tools · tap to connect an AI service")
            prefs.aiProvider == "custom" -> tr("Your own AI server · tap to change")
            else -> tr("Gemini · tap to change")
        }
        return ui.text(label, 12.5f, theme.accentBlue).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(4f), 0, 0)
            setOnClickListener { state = State.SETUP; render() }
        }
    }

    // ---------------------------------------------------------------- DESCRIBE

    /**
     * The prompt field: one line, a leading compose icon, and a send button that appears as soon
     * as there is something to send. Tapping the field itself opens the keys (the host routes
     * typing here), so the panel never has to carry a keyboard of its own.
     */
    private fun describeField(): View = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(ui.dp(14f), 0, ui.dp(6f), 0)
        background = ui.card(22f)
        addView(ImageView(context).apply {
            setImageDrawable(ui.icon("ic_wt_compose")); setColorFilter(theme.textSecondary)
            layoutParams = LayoutParams(ui.dp(18f), ui.dp(18f)).apply { marginEnd = ui.dp(9f) }
        })
        val placeholder = tr("Ask for something else…")
        val label = if (instruction.isEmpty()) placeholder else instruction
        addView(ui.text(if (isDescribing) "$label|" else label, 15.5f,
            if (instruction.isEmpty()) theme.textSecondary else theme.textPrimary).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.START
        }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        if (instruction.isNotBlank()) {
            addView(ImageView(context).apply {
                setImageDrawable(ui.icon("ic_arrow_up")); setColorFilter(theme.returnKeyText)
                val p = ui.dp(6f); setPadding(p, p, p, p)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(theme.accentBlue)
                }
                contentDescription = tr("Apply")
                layoutParams = LayoutParams(ui.dp(32f), ui.dp(32f))
                setOnClickListener { submitInstruction() }
            })
        }
        isClickable = true
        setOnClickListener { if (!isDescribing) onDescribeRequested?.invoke() }
    }

    /** Compact view while typing the instruction (keys are shown below by the host). */
    fun beginDescribe() {
        isDescribing = true
        state = State.DESCRIBE
        body.removeAllViews()
        buildHeader(tr("Ask AI"), back = true)
        body.addView(describeField(), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, ui.dp(46f)).apply {
            setMargins(ui.dp(12f), ui.dp(2f), ui.dp(12f), 0)
        })
    }

    fun appendInstruction(s: String) { instruction += s; beginDescribe() }

    fun deleteInstructionChar() { if (instruction.isNotEmpty()) instruction = instruction.dropLast(1); beginDescribe() }

    fun endDescribe() {
        isDescribing = false
        state = State.MENU
        showMenu()
    }

    /** Return key / arrow: run the custom change (or compose when there is no text yet). */
    fun submitInstruction() {
        if (instruction.isBlank()) return
        isDescribing = false
        // Leave the prompt's compact layout before the request starts, so the answer has room.
        onDescribeFinished?.invoke()
        run(Tool.CUSTOM)
    }

    // ---------------------------------------------------------------- RUNNING

    /**
     * Waiting. One line that names the job, a breathing sparkle, and a Cancel that ends the
     * request rather than leaving it to finish behind a closed panel.
     */
    private fun showLoading(tool: Tool) {
        buildHeader(tr(tool.title), back = true)
        body.removeAllViews()
        val box = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.dp(24f), 0, ui.dp(24f), 0)
        }
        box.addView(sparkle(44f, theme.accentBlue))
        box.addView(ui.text(tr("Working on it…"), 16f, theme.textSecondary).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(12f), 0, ui.dp(14f))
        })
        box.addView(ui.pill(tr("Cancel")) { cancelWork(); state = State.MENU; render() },
            LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(36f)))
        body.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    // ---------------------------------------------------------------- running the job

    fun run(tool: Tool) {
        cancelWork()
        lastTool = tool
        // Translate is not an AI request: it hands the text to the keyboard's Translate mode,
        // which already has the Arabic ↔ English packs and works offline.
        if (tool == Tool.TRANSLATE) {
            val text = sourceText.ifBlank { instruction }
            val go = onTranslateRequested
            if (text.isBlank() || go == null) { showErrorState(RuntimeException("There is nothing to translate yet.")); return }
            go(text)
            return
        }
        state = State.RUNNING
        showLoading(tool)
        val text = sourceText
        val instr = instruction

        job = scope.launch {
            val result: Result<String> = if (offline || !prefs.aiConfigured) {
                withContext(Dispatchers.Default) { runCatching { runLocal(tool, text, instr) } }
            } else {
                val task = if (tool == Tool.CUSTOM && text.isBlank()) WritingToolsTask.COMPOSE else tool.task ?: WritingToolsTask.REWRITE
                if (prefs.aiProvider == "custom") client.executeCustom(prefs.customAiBaseUrl, prefs.customAiKey, prefs.customAiModel, task, text, instr)
                else client.executeTask(prefs.geminiApiKey, prefs.geminiModel, task, text, instr)
            }
            job = null
            result.fold(
                onSuccess = {
                    if (it.isBlank()) showErrorState(RuntimeException("No text came back — try again."))
                    else { lastResult = it; state = State.RESULT; showResult(tool, it) }
                },
                onFailure = { showErrorState(it) }
            )
        }
    }

    private fun runLocal(tool: Tool, text: String, instr: String): String = when (tool) {
        Tool.PROOFREAD -> local.proofread(text).correctedText
        Tool.REWRITE, Tool.FRIENDLY -> local.rewrite(text, WritingToolsEngine.Tone.FRIENDLY)
        Tool.PROFESSIONAL -> local.rewrite(text, WritingToolsEngine.Tone.PROFESSIONAL)
        Tool.CONCISE -> local.rewrite(text, WritingToolsEngine.Tone.CONCISE)
        Tool.SUMMARY -> local.summarize(text, WritingToolsEngine.SummaryStyle.TLDR)
        Tool.KEY_POINTS -> local.summarize(text, WritingToolsEngine.SummaryStyle.KEY_POINTS)
        Tool.LIST -> local.formatList(text)
        Tool.TABLE -> local.formatTable(text)
        Tool.CUSTOM -> if (text.isBlank()) local.composeText(instr) else local.customTransform(text, instr)
        Tool.TRANSLATE -> text
    }

    // ---------------------------------------------------------------- RESULT

    /**
     * The answer, with the three things a person actually wants to do with it. Replace is the
     * primary action and says what it replaces; Insert leaves the original alone; Copy touches
     * nothing. Try Again reruns the same tool without losing the answer on screen until the new
     * one arrives.
     */
    private fun showResult(tool: Tool, result: String) {
        shownResult = result
        buildHeader(tr(tool.title), back = true)
        body.removeAllViews()
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(ui.dp(12f), 0, ui.dp(12f), ui.dp(8f))
        }
        val cardScroll = ScrollView(context).apply {
            background = ui.rounded(ui.cardColor(), 18f, ui.hairline())
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(ui.text(result, 16f).apply {
                // Selectable, so a word or a phrase can be picked out of the answer itself.
                setTextIsSelectable(true)
                setLineSpacing(0f, 1.2f)
                setPadding(ui.dp(16f), ui.dp(14f), ui.dp(16f), ui.dp(14f))
            })
        }
        col.addView(cardScroll, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        col.addView(resultActions(tool), lp(top = ui.dp(9f)))
        col.addView(ui.text(replaceHint(), 11.5f, theme.textSecondary).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(5f), 0, 0)
        })
        body.addView(col, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    /** Copy / Insert / Replace, and Try Again as the quiet fourth. */
    private fun resultActions(tool: Tool): View {
        val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        row.addView(ui.pill(tr("Copy"), "ic_copy") { copy(shownResult) }, LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)))
        row.addView(ui.pill(tr("Try Again"), "ic_retry") { run(tool) },
            LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)).apply { marginStart = ui.dp(8f) })
        row.addView(View(context), LayoutParams(0, 1, 1f))
        if (onInsert != null) {
            row.addView(ui.pill(tr("Insert")) { onInsert?.invoke(shownResult) },
                LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)).apply { marginEnd = ui.dp(8f) })
        }
        row.addView(ui.pill(tr("Replace"), filled = true) { onReplace?.invoke(shownResult) },
            LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)))
        return row
    }

    private fun replaceHint(): String = when {
        hasSelection -> tr("Replace swaps your selection for the answer.")
        sourceText.isNotBlank() -> tr("Replace swaps the text before the cursor; Insert types the answer at it.")
        else -> tr("Insert types the answer at the cursor.")
    }

    // ---------------------------------------------------------------- ERROR

    private fun showErrorState(e: Throwable) = showError(e)

    /**
     * What went wrong, in one calm sentence, and the two ways forward that always exist: try the
     * same thing again, or do it on the phone with no connection at all.
     */
    private fun showError(e: Throwable) {
        state = State.ERROR
        lastError = e
        buildHeader(tr(lastTool?.title ?: "AI"), back = true)
        body.removeAllViews()
        val box = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding(ui.dp(26f), 0, ui.dp(26f), 0)
        }
        box.addView(sparkle(34f, theme.textSecondary))
        box.addView(ui.text(tr("Couldn't finish that"), 17f, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(10f), 0, 0)
        })
        box.addView(ui.text(AiErrors.message(e), 14f, theme.textSecondary).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(6f), 0, ui.dp(16f))
        })
        val missingKey = AiErrors.kind(e) == AiErrors.Kind.NO_KEY
        val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
        if (missingKey) {
            row.addView(ui.pill(tr("Set Up"), filled = true) { state = State.SETUP; render() },
                LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)))
        } else lastTool?.let { t ->
            row.addView(ui.pill(tr("Try Again"), "ic_retry", filled = true) { run(t) },
                LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)))
        }
        row.addView(ui.pill(tr("Use On-Device")) {
            offline = true
            lastTool?.let { t -> if (t == Tool.TRANSLATE) showMenu() else run(t) } ?: showMenu()
        }, LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)).apply { marginStart = ui.dp(8f) })
        box.addView(row)
        body.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    /** Tests / screenshots: the error card for [e] after [tool]. */
    fun showErrorForTest(tool: Tool, e: Throwable) { lastTool = tool; showError(e) }

    // ---------------------------------------------------------------- SETUP

    /**
     * No key yet. Two honest ways in (paste a key that is already on the clipboard, or open the
     * full settings page), and one way to carry on without any of it: the on-device tools.
     */
    fun showSetup() {
        cancelWork()
        state = State.SETUP
        buildHeader(tr("Set up AI"), back = prefs.aiConfigured || offline)
        body.removeAllViews()
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(ui.dp(24f), ui.dp(4f), ui.dp(24f), ui.dp(10f))
        }
        col.addView(sparkle(46f, theme.accentBlue))
        col.addView(ui.text(tr("Proofread, rewrite and summarize with AI"), 17f, bold = true).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(10f), 0, ui.dp(4f))
        })
        col.addView(ui.text(tr("Get a free Gemini key, copy it, then tap Paste Key. Keys from OpenAI, Groq and OpenRouter work too."),
            13.5f, theme.textSecondary).apply { gravity = Gravity.CENTER })
        val status = ui.text("", 13f, theme.accentBlue).apply { setPadding(0, ui.dp(6f), 0, 0); gravity = Gravity.CENTER }
        col.addView(status)
        val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, ui.dp(12f), 0, 0) }
        row.addView(ui.pill(tr("Get Free Key")) {
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/app/apikey"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {}
        }, LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)))
        row.addView(ui.pill(tr("Paste Key"), filled = true) {
            val raw = clipboardText()
            val key = raw?.let { apiKeyIn(it) }
            if (key == null) {
                // Two different problems, two different sentences: an empty clipboard, or a
                // clipboard with something in it that is not a key.
                status.text = if (raw == null) tr("The clipboard is empty. Copy the key, then tap Paste Key.")
                else tr("The clipboard holds text, but no API key in it. Copy only the key.")
            } else {
                // The key is checked with the service before this screen says it is on (v7.15):
                // a key of the right shape that the provider rejects is the commonest mistake,
                // and "it is active" has to be something this screen knows, not something it hopes.
                status.text = tr("Checking…")
                val service = keyService(key) ?: "gemini"
                val preset = if (service == "gemini") null else AiPresets.byId(service)
                job?.cancel()
                job = scope.launch {
                    val checked = client.listModels(service, key, preset?.baseUrl ?: "")
                    val failure = checked.exceptionOrNull()
                    when {
                        checked.isSuccess -> {
                            useKey(key)
                            prefs.writingToolsSetupDeclined = false
                            offline = false
                            status.text = tr("AI Assistant is active")
                            delay(650)
                            state = State.MENU
                            render()
                        }
                        // Saved but not checked: the key is kept and used once there is a network,
                        // and the screen says exactly that instead of claiming it is on.
                        failure != null && AiErrors.kind(failure) == AiErrors.Kind.OFFLINE -> {
                            useKey(key)
                            prefs.writingToolsSetupDeclined = false
                            offline = false
                            status.text = tr("Saved. It couldn't be checked without a connection, so it turns on when the phone is online.")
                            delay(1400)
                            state = State.MENU
                            render()
                        }
                        else -> status.text = failure?.let { AiErrors.message(it) } ?: tr("Couldn't finish that")
                    }
                }
            }
        }, LayoutParams(LayoutParams.WRAP_CONTENT, ui.dp(40f)).apply { marginStart = ui.dp(8f) })
        col.addView(row)
        col.addView(ui.text(tr("More services (Ollama, LM Studio, Mistral…)"), 13.5f, theme.accentBlue).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(14f), 0, 0)
            setOnClickListener {
                try {
                    context.startActivity(Intent(context, com.bmcodz.keyboard.settings.BMKSettingsActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {}
            }
        })
        col.addView(ui.text(tr("Use basic on-device tools instead"), 13.5f, theme.accentBlue).apply {
            gravity = Gravity.CENTER
            setPadding(0, ui.dp(12f), 0, 0)
            setOnClickListener {
                offline = true
                prefs.writingToolsSetupDeclined = true
                state = State.MENU
                render()
            }
        })
        body.addView(bodyScroll(col), FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }

    /** Tests: every text on the panel right now. */
    fun textsForTest(): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is android.widget.TextView) out += v.text.toString()
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(this)
        return out
    }

    private fun copy(text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(android.content.ClipData.newPlainText("AI", text))
    }

    /**
     * What the system clipboard holds for this tap, as text.
     *
     * Read here, on the tap, and nowhere else: a key pasted this way is never written to the
     * clipboard history, so the v7.6 rules (no history for sensitive clips, no history in a
     * password field, nothing while incognito) are untouched.
     *
     * v7.10 fix: the old code read the first item once, through coerceToText only, and demanded
     * that the whole clip be the key. A copy that carried a label, a second line, or a clip some
     * OEMs hand back with an empty coerceToText answer was rejected as "copy it first". Now every
     * item is read in every form it offers (text, html, coerced), and the key is found inside it.
     */
    private fun clipboardText(): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount == 0) return null
        val parts = ArrayList<String>()
        for (i in 0 until clip.itemCount) {
            val item = clip.getItemAt(i)
            runCatching { item.coerceToText(context)?.toString() }.getOrNull()?.let { parts.add(it) }
            runCatching { item.text?.toString() }.getOrNull()?.let { parts.add(it) }
            runCatching { item.htmlText?.toString() }.getOrNull()?.let { parts.add(it) }
        }
        return parts.firstOrNull { it.isNotBlank() }?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** Sets AI up for whichever service the pasted key belongs to. */
    private fun useKey(key: String) {
        val service = keyService(key) ?: return
        if (service == "gemini") {
            prefs.geminiApiKey = key
            prefs.aiProvider = "gemini"
        } else {
            val p = AiPresets.byId(service)
            prefs.customAiBaseUrl = p.baseUrl
            prefs.customAiModel = p.model
            prefs.customAiKey = key
            prefs.aiPreset = p.id
            prefs.aiProvider = "custom"
        }
    }

    companion object {
        /** Which service a pasted API key is for, from its well-known prefix. */
        fun keyService(key: String): String? {
            if (key.length !in 30..200 || key.any { it.isWhitespace() }) return null
            return when {
                key.startsWith("AIza") && key.length <= 64 -> "gemini"
                // Google's newer AI Studio keys start with "AQ."; accepted on shape so a valid key
                // is not refused before it is ever tried.
                key.startsWith("AQ.") -> "gemini"
                key.startsWith("sk-ant-") -> null
                key.startsWith("sk-or-") -> "openrouter"
                key.startsWith("gsk_") -> "groq"
                key.startsWith("sk-") -> "openai"
                else -> null
            }
        }

        /** Every key shape this app knows, so one can be found inside a longer copy. */
        private val KEY_TOKEN = Regex(
            """(?<![A-Za-z0-9_\-])(AIza[0-9A-Za-z_\-]{20,}|AQ\.[0-9A-Za-z_\-]{20,}|sk-or-[0-9A-Za-z_\-]{20,}|gsk_[0-9A-Za-z_\-]{20,}|sk-[0-9A-Za-z_\-]{20,})(?![A-Za-z0-9_\-])"""
        )

        /**
         * The API key in [text]: the whole trimmed text when it is a key, else the first
         * key-shaped token in it. Copying from a page often brings a label or a newline with it.
         */
        fun apiKeyIn(text: String): String? {
            val whole = text.trim()
            if (keyService(whole) != null) return whole
            for (match in KEY_TOKEN.findAll(whole)) {
                val token = match.value.trimEnd('.', ',', ';', ')', ']', '"', '\'')
                if (keyService(token) != null) return token
            }
            return null
        }
    }
}
