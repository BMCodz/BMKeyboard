/*
 * BM Keyboard
 * Copyright (c) 2026 Basem Mohamed (bmcodz)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */

package com.bmcodz.keyboard.view

import com.bmcodz.keyboard.i18n.tr

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bmcodz.keyboard.emoji.DeviceDetector
import com.bmcodz.keyboard.emoji.EmojiCategory
import com.bmcodz.keyboard.emoji.EmojiData
import com.bmcodz.keyboard.emoji.EmojiItem
import com.bmcodz.keyboard.emoji.EmojiTextView
import com.bmcodz.keyboard.emoji.ZFontAutomator
import com.bmcodz.keyboard.theme.ThemeColors

/**
 * iOS 26 emoji keyboard: tr("Search Emoji") field on top, a horizontally scrolling grid
 * of all emoji, the category bar (ABC · recents · smileys … flags · delete) and the
 * globe / mic bar. Search is typed on the regular keyboard (see the service), the
 * results show in a single row under the search field.
 */
class EmojiPickerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : LinearLayout(context, attrs, defStyleAttr) {

    var onEmojiSelected: ((String) -> Unit)? = null
    var onEmojiLarpRequested: ((String) -> Unit)? = null
    var onBackspaceClicked: (() -> Unit)? = null
    var onBackToAlphaClicked: (() -> Unit)? = null
    var onGlobeClicked: (() -> Unit)? = null
    var onDictationClicked: (() -> Unit)? = null
    var onSearchRequested: (() -> Unit)? = null
    var onSearchClosed: (() -> Unit)? = null
    var onRecentsChanged: ((List<String>) -> Unit)? = null

    /** A sticker was tapped: the IME owns the send path. */
    var onStickerSelected: ((com.bmcodz.keyboard.stickers.StickerPack, com.bmcodz.keyboard.stickers.CustomSticker) -> Unit)? = null
        set(value) {
            field = value
            stickerBrowser?.onStickerSelected = value
        }
    /** The empty state asks for Settings › Stickers. */
    var onManageStickers: (() -> Unit)? = null
        set(value) {
            field = value
            stickerBrowser?.onManageRequested = value
        }
    /** The Store tab asks for the BMK Store. */
    var onOpenStoreRequested: (() -> Unit)? = null
        set(value) {
            field = value
            stickerBrowser?.onOpenStoreRequested = value
        }
    /** The sticker browser's Import button: a Telegram or Signal pack (v7.10). */
    var onStickerImportRequested: (() -> Unit)? = null

    /** Tapping the WhatsApp / WhatsApp Business tab with no packs yet asks for an import. */
    var onWhatsAppImportRequested: ((StickerBrowserView.WhatsAppKind) -> Unit)? = null
        set(value) {
            field = value
            stickerBrowser?.onWhatsAppImportRequested = value
        }

    private val d = resources.displayMetrics.density

    // ---- emoji font prompt (v7.9): shown in place of the grid until the font is here or skipped
    private var fontTheme: ThemeColors = ThemeColors.Light
    private var fontCard: LinearLayout? = null
    private var fontTitle: TextView? = null
    private var fontBody: TextView? = null
    private var fontTrack: android.widget.FrameLayout? = null
    private var fontFill: View? = null
    private var fontDownload: View? = null
    private var fontSkip: View? = null
    private var fontBusy = false
    private val searchPill: LinearLayout
    private val searchIcon: ImageView
    private val searchText: TextView
    private val searchClose: TextView
    private lateinit var searchRow: LinearLayout
    private val recyclerView: RecyclerView
    private val gridManager: GridLayoutManager
    private val resultsManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
    private val categoryBar: LinearLayout
    private val backToAlphaBtn: TextView
    private val backspaceBtn: ImageView
    private val bottomBar: LinearLayout
    private val globeIconView: ImageView
    private val micIconView: ImageView

    private val barCategories = listOf(
        EmojiCategory.RECENTS, EmojiCategory.SMILEYS, EmojiCategory.ANIMALS, EmojiCategory.FOOD,
        EmojiCategory.ACTIVITIES, EmojiCategory.TRAVEL, EmojiCategory.OBJECTS, EmojiCategory.SYMBOLS,
        EmojiCategory.FLAGS
    )
    private val categoryIconViews = LinkedHashMap<EmojiCategory, ImageView>()
    /** iOS section title over the grid ("FREQUENTLY USED", "SMILEYS & PEOPLE" …). */
    private val sectionTitle: TextView
    private val sectionStart = LinkedHashMap<EmojiCategory, Int>()
    private val recentEmojis = mutableListOf<String>()
    private var currentCategory = EmojiCategory.SMILEYS
    private var currentTheme: ThemeColors = ThemeColors.Light
    private val adapter: EmojiRecyclerAdapter
    private val stickerBrowser: StickerBrowserView
    private val stickerTabBtn: ImageView
    private var stickerMode = false

    /** True while the search field is active (results in one row, keyboard below). */
    var isSearching = false
        private set
    var searchQuery = ""
        private set

    /** Bottom bar (globe / mic) visibility and the space reserved under it for the nav bar. */
    var showMic = true
        set(v) { field = v; micIconView.visibility = if (v) View.VISIBLE else View.INVISIBLE }

    /** iOS: with one keyboard the globe would just repeat ABC, so only ABC is shown. */
    var showGlobe: Boolean = true
        set(v) { field = v; globeIconView.visibility = if (v) View.VISIBLE else View.INVISIBLE }

    init {
        EmojiData.init(context)
        orientation = VERTICAL
        setBackgroundColor(Color.TRANSPARENT)

        // 1. Search field
        searchRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val ph = (10 * d).toInt()
            setPadding(ph, (6 * d).toInt(), ph, (4 * d).toInt())
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (48 * d).toInt())
        }
        searchPill = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            isClickable = true
            setOnClickListener { if (!isSearching) onSearchRequested?.invoke() }
        }
        searchIcon = ImageView(context).apply {
            layoutParams = LayoutParams((17 * d).toInt(), (17 * d).toInt()).apply { marginEnd = (7 * d).toInt() }
            val id = context.resources.getIdentifier("ic_search", "drawable", context.packageName)
            if (id != 0) setImageResource(id)
        }
        searchText = TextView(context).apply {
            text = tr("Search Emoji")
            textSize = 17f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.START
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        searchClose = TextView(context).apply {
            text = tr("Cancel")
            textSize = 16f
            visibility = View.GONE
            setPadding((12 * d).toInt(), (8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt())
            setOnClickListener { onSearchClosed?.invoke() }
        }
        searchPill.addView(searchIcon)
        searchPill.addView(searchText)
        searchRow.addView(searchPill)
        searchRow.addView(searchClose)
        addView(searchRow)

        // 2. Section title + emoji grid (horizontal, like iOS)
        sectionTitle = TextView(context).apply {
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.02f
            maxLines = 1
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), (2 * d).toInt())
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)
        }
        addView(sectionTitle)

        gridManager = GridLayoutManager(context, 4, GridLayoutManager.HORIZONTAL, false)
        recyclerView = RecyclerView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            layoutManager = gridManager
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            isHorizontalScrollBarEnabled = false
            setPadding((6 * d).toInt(), 0, (6 * d).toInt(), 0)
            clipToPadding = false
        }
        adapter = EmojiRecyclerAdapter(
            onItemClick = { emoji -> onEmojiClicked(emoji) },
            onItemLongClick = { item, anchor -> showEmojiLarpPopup(item, anchor) }
        )
        recyclerView.adapter = adapter
        recyclerView.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (isSearching || dx == 0) return
                val first = gridManager.findFirstVisibleItemPosition()
                if (first < 0) return
                val cat = sectionStart.entries.lastOrNull { it.value <= first }?.key ?: return
                val barCat = if (cat == EmojiCategory.PEOPLE) EmojiCategory.SMILEYS else cat
                setSectionTitle(cat)
                if (barCat != currentCategory) { currentCategory = barCat; updateCategoryIconHighlights() }
            }
        })
        // The emoji list ends here: one more swipe carries on into the sticker packs, with a
        // light tick so it feels like stepping into the next pack.
        recyclerView.addOnItemTouchListener(object : RecyclerView.SimpleOnItemTouchListener() {
            private var downX = 0f
            private var armed = false
            override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> { downX = e.x; armed = !rv.canScrollHorizontally(1) }
                    MotionEvent.ACTION_MOVE ->
                        if (armed && downX - e.x > 64 * d) { armed = false; enterStickersFromEnd() }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> armed = false
                }
                return false
            }
        })
        addView(recyclerView)
        // The font prompt takes the grid's place (same weight), so it never covers the category
        // bar or the bottom bar: the keyboard stays usable while it shows (v7.9).
        fontCard = buildFontCard()
        addView(fontCard, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        fontCard?.visibility = View.GONE

        // The sticker browser shares the grid's space and is swapped in by the
        // sticker icon in the category bar. It reads the same StickerPackStore
        // Settings and the Store write, and refreshes every time it opens.
        stickerBrowser = StickerBrowserView(context).apply {
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            onStickerSelected = { pack, sticker -> this@EmojiPickerView.onStickerSelected?.invoke(pack, sticker) }
            onManageRequested = { this@EmojiPickerView.onManageStickers?.invoke() }
            onOpenStoreRequested = { this@EmojiPickerView.onOpenStoreRequested?.invoke() }
            onWhatsAppImportRequested = { kind -> this@EmojiPickerView.onWhatsAppImportRequested?.invoke(kind) }
            onImportRequested = { this@EmojiPickerView.onStickerImportRequested?.invoke() }
            onBackToEmojiRequested = { this@EmojiPickerView.exitStickerMode() }
        }
        addView(stickerBrowser)

        // 3. Category bar: ABC · categories · delete
        categoryBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (40 * d).toInt())
            setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
        }
        backToAlphaBtn = TextView(context).apply {
            text = tr("ABC")
            textSize = 15f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
            setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
            setOnClickListener { onBackToAlphaClicked?.invoke() }
        }
        categoryBar.addView(backToAlphaBtn)
        stickerTabBtn = ImageView(context).apply {
            layoutParams = LayoutParams(0, (30 * d).toInt(), 1f)
            val p = (5 * d).toInt()
            setPadding(p, p, p, p)
            scaleType = ImageView.ScaleType.FIT_CENTER
            // The real sticker glyph once it is in the project, the old placeholder otherwise.
            val stickerGlyph = resources.getIdentifier("ic_toolbar_sticker", "drawable", context.packageName)
            setImageResource(if (stickerGlyph != 0) stickerGlyph else com.bmcodz.keyboard.R.drawable.ic_sticker)
            contentDescription = tr("Stickers")
            setOnClickListener { if (stickerMode) exitStickerMode() else showStickers() }
        }
        categoryBar.addView(stickerTabBtn)
        for (cat in barCategories) {
            val iv = ImageView(context).apply {
                layoutParams = LayoutParams(0, (30 * d).toInt(), 1f)
                val p = (5 * d).toInt()
                setPadding(p, p, p, p)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val id = context.resources.getIdentifier(cat.iconResName, "drawable", context.packageName)
                if (id != 0) setImageResource(id)
                contentDescription = cat.title
                setOnClickListener { selectCategory(cat) }
            }
            categoryIconViews[cat] = iv
            categoryBar.addView(iv)
        }
        backspaceBtn = ImageView(context).apply {
            layoutParams = LayoutParams((40 * d).toInt(), (30 * d).toInt())
            val p = (4 * d).toInt()
            setPadding(p, p, p, p)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val id = context.resources.getIdentifier("ic_backspace", "drawable", context.packageName)
            if (id != 0) setImageResource(id)
            contentDescription = tr("Delete")
            setOnClickListener { onBackspaceClicked?.invoke() }
        }
        categoryBar.addView(backspaceBtn)
        addView(categoryBar)

        // 4. Globe / mic bar
        bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (46 * d).toInt())
            setPadding((15 * d).toInt(), 0, (15 * d).toInt(), 0)
        }
        globeIconView = ImageView(context).apply {
            layoutParams = LayoutParams((27 * d).toInt(), (27 * d).toInt())
            val id = context.resources.getIdentifier("ic_globe", "drawable", context.packageName)
            if (id != 0) setImageResource(id)
            contentDescription = tr("Next keyboard")
            setOnClickListener { onGlobeClicked?.invoke() ?: onBackToAlphaClicked?.invoke() }
        }
        micIconView = ImageView(context).apply {
            layoutParams = LayoutParams((26 * d).toInt(), (26 * d).toInt())
            val id = context.resources.getIdentifier("ic_dictation", "drawable", context.packageName)
            if (id != 0) setImageResource(id)
            contentDescription = tr("Dictate")
            setOnClickListener { onDictationClicked?.invoke() }
        }
        bottomBar.addView(globeIconView)
        bottomBar.addView(View(context).apply { layoutParams = LayoutParams(0, 1, 1f) })
        bottomBar.addView(micIconView)
        addView(bottomBar)

        rebuildBrowseList()
    }

    /** Number of emoji currently listed (grid or search results). */
    fun itemCount(): Int = adapter.itemCount

    fun setRecents(list: List<String>) {
        recentEmojis.clear()
        recentEmojis.addAll(list)
        if (!isSearching) rebuildBrowseList()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        post { applyCellSize() }
    }

    /** iOS fits ~7½ columns; rows fill the grid height. */
    private fun applyCellSize() {
        val w = recyclerView.width - recyclerView.paddingLeft - recyclerView.paddingRight
        val h = recyclerView.height
        if (w <= 0 || h <= 0) return
        val cellW = (w / if (w / d > 560) 11.5f else 7.5f).toInt()
        val rows = if (isSearching) 1 else maxOf(3, minOf(6, (h / (cellW * 0.95f)).toInt()))
        if (!isSearching && gridManager.spanCount != rows) gridManager.spanCount = rows
        adapter.setCellSize(cellW, h / rows)
        // Frequently Used gets a page of its own: re-pad it when the page size changes.
        val page = rows * kotlin.math.ceil(w.toFloat() / cellW).toInt()
        if (!isSearching && page != pageSize) { pageSize = page; if (recentEmojis.isNotEmpty()) { rebuildBrowseList(); showFromStart() } }
    }

    /** Emoji cells that fit on one screen of the grid (rows × visible columns). */
    private var pageSize = 32

    private fun rebuildBrowseList() {
        sectionStart.clear()
        val all = ArrayList<EmojiItem>()
        val recents = recentEmojis.mapNotNull { u -> EmojiData.find(u) ?: EmojiItem(u, u, EmojiCategory.RECENTS) }
        if (recents.isNotEmpty()) {
            sectionStart[EmojiCategory.RECENTS] = 0
            all.addAll(recents.take(pageSize))
            // Empty cells fill the rest of the first page, so Frequently Used stands alone
            // and the full catalog starts when you scroll on.
            val rows = gridManager.spanCount.coerceAtLeast(1)
            val padTo = maxOf(pageSize, ((all.size + rows - 1) / rows) * rows)
            while (all.size < padTo) all.add(EmojiItem("", "", EmojiCategory.RECENTS))
        }
        val order = listOf(
            EmojiCategory.SMILEYS, EmojiCategory.PEOPLE, EmojiCategory.ANIMALS, EmojiCategory.FOOD,
            EmojiCategory.ACTIVITIES, EmojiCategory.TRAVEL, EmojiCategory.OBJECTS, EmojiCategory.SYMBOLS, EmojiCategory.FLAGS
        )
        for (cat in order) {
            val items = EmojiData.getEmojisForCategory(cat)
            if (items.isEmpty()) continue
            sectionStart[cat] = all.size
            all.addAll(items)
        }
        adapter.setItems(all)
        val first = gridManager.findFirstVisibleItemPosition().coerceAtLeast(0)
        setSectionTitle(sectionStart.entries.lastOrNull { it.value <= first }?.key ?: EmojiCategory.SMILEYS)
    }

    private fun selectCategory(category: EmojiCategory) {
        exitStickerMode()
        currentCategory = category
        updateCategoryIconHighlights()
        val target = if (category == EmojiCategory.RECENTS && !sectionStart.containsKey(EmojiCategory.RECENTS)) 0
        else sectionStart[category] ?: return
        gridManager.scrollToPositionWithOffset(target, 0)
        setSectionTitle(if (category == EmojiCategory.RECENTS && !sectionStart.containsKey(EmojiCategory.RECENTS)) EmojiCategory.SMILEYS else category)
    }

    private fun setSectionTitle(cat: EmojiCategory) {
        sectionTitle.text = tr(if (cat == EmojiCategory.SMILEYS || cat == EmojiCategory.PEOPLE) "Smileys & People" else cat.title).let { com.bmcodz.keyboard.i18n.I18n.upper(it) }
    }

    /**
     * Opening the emoji page, like iOS: it starts at Frequently Used (or the first smileys
     * when nothing is used yet), not wherever it was scrolled to last time.
     */
    fun showFromStart() {
        exitStickerMode()
        if (isSearching) return
        val first = if (sectionStart.containsKey(EmojiCategory.RECENTS)) EmojiCategory.RECENTS else EmojiCategory.SMILEYS
        currentCategory = first
        updateCategoryIconHighlights()
        gridManager.scrollToPositionWithOffset(0, 0)
        setSectionTitle(first)
    }

    // ---------------------------------------------------------------- stickers

    /**
     * Swaps the emoji grid for the sticker browser in the same content area.
     * The category bar, ABC, globe and mic stay exactly where they were, so a
     * tap on any emoji category brings the emoji grid back immediately.
     */
    fun showStickers() {
        if (isSearching) endSearch()
        stickerMode = true
        sectionTitle.visibility = View.GONE
        recyclerView.visibility = View.GONE
        categoryBar.visibility = View.GONE
        searchRow.visibility = View.GONE
        stickerBrowser.visibility = View.VISIBLE
        stickerBrowser.applyTheme(currentTheme)
        stickerBrowser.refresh()
        updateCategoryIconHighlights()
    }

    /** Returns to the emoji grid; safe to call when already there. */
    fun exitStickerMode() {
        if (!stickerMode) return
        stickerMode = false
        stickerBrowser.visibility = View.GONE
        stickerBrowser.translationX = 0f
        stickerBrowser.alpha = 1f
        sectionTitle.visibility = View.VISIBLE
        recyclerView.visibility = View.VISIBLE
        categoryBar.visibility = View.VISIBLE
        searchRow.visibility = View.VISIBLE
        updateCategoryIconHighlights()
    }

    /**
     * The emoji list ran out under the finger: a light tick, then the packs slide in from the
     * right as if the grid carried on into them.
     */
    private fun enterStickersFromEnd() {
        if (stickerMode || isSearching) return
        recyclerView.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        stickerBrowser.currentTab = StickerBrowserView.StickerTab.PACKS
        showStickers()
        stickerBrowser.translationX = width.toFloat().coerceAtLeast(1f)
        stickerBrowser.alpha = 0f
        stickerBrowser.animate().translationX(0f).alpha(1f).setDuration(Motion.durationMs(240)).start()
    }

    /** Tests: the embedded sticker browser. */
    fun stickerBrowserForTest(): StickerBrowserView = stickerBrowser

    fun isStickerModeForTest(): Boolean = stickerMode

    // ---------------------------------------------------------------- search

    /** Switches to search mode: one row of results; typing happens on the main keyboard. */
    fun beginSearch() {
        exitStickerMode()
        isSearching = true
        searchQuery = ""
        recyclerView.layoutManager = resultsManager
        sectionTitle.visibility = View.GONE
        categoryBar.visibility = View.GONE
        bottomBar.visibility = View.GONE
        searchClose.visibility = View.VISIBLE
        updateSearchField()
        adapter.setItems(EmojiData.search("").take(0))
        post { applyCellSize() }
    }

    fun endSearch() {
        isSearching = false
        searchQuery = ""
        recyclerView.layoutManager = gridManager
        sectionTitle.visibility = View.VISIBLE
        categoryBar.visibility = View.VISIBLE
        bottomBar.visibility = View.VISIBLE
        searchClose.visibility = View.GONE
        updateSearchField()
        rebuildBrowseList()
        post { applyCellSize() }
    }

    fun appendSearch(text: String) = setSearchQuery(searchQuery + text)
    fun deleteSearchChar() { if (searchQuery.isNotEmpty()) setSearchQuery(searchQuery.dropLast(1)) }

    fun setSearchQuery(q: String) {
        searchQuery = q
        updateSearchField()
        val results = if (q.isBlank()) emptyList() else EmojiData.search(q.trim())
        adapter.setItems(results)
        resultsManager.scrollToPosition(0)
    }

    private fun updateSearchField() {
        if (isSearching && searchQuery.isNotEmpty()) {
            searchText.text = searchQuery + "|"
            searchText.setTextColor(currentTheme.textPrimary)
        } else {
            searchText.text = if (isSearching) "|" else tr("Search Emoji")
            searchText.setTextColor(if (isSearching) currentTheme.accentBlue else currentTheme.textSecondary)
        }
    }

    // ---------------------------------------------------------------- misc

    private fun updateCategoryIconHighlights() {
        for ((cat, icon) in categoryIconViews) {
            val sel = cat == currentCategory
            icon.background = if (sel) GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(currentTheme.selectionFill)
            } else null
            icon.setColorFilter(if (sel) currentTheme.textPrimary else currentTheme.textSecondary)
        }
        stickerTabBtn.background = if (stickerMode) GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(currentTheme.selectionFill)
        } else null
        stickerTabBtn.setColorFilter(if (stickerMode) currentTheme.textPrimary else currentTheme.textSecondary)
    }

    private fun onEmojiClicked(unicode: String) {
        // Saved now; the Frequently Used row updates next time the page opens (like iOS,
        // so the grid doesn't jump under your finger).
        onRecentsChanged?.invoke(listOf(unicode))
        onEmojiSelected?.invoke(unicode)
    }

    /** Tests: the section title shown over the grid. */
    fun sectionTitleForTest(): String = sectionTitle.text.toString()

    /** Tests: the emoji shown in the Frequently Used section, in order. */
    fun frequentlyUsedForTest(): List<String> = recentEmojis.toList()

    private fun showEmojiLarpPopup(item: EmojiItem, anchor: View) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val density = resources.displayMetrics.density
        val rootContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            val pad = (12 * density).toInt()
            setPadding(pad, pad, pad, pad)
            background = GradientDrawable().apply {
                setColor(if (currentTheme.isDark) Color.parseColor("#E62C2C2E") else Color.parseColor("#F2FFFFFF"))
                cornerRadius = 16f * density
                setStroke((1.5f * density).toInt(), if (currentTheme.isDark) 0x33FFFFFF else 0x1A000000)
            }
        }

        // Large Preview of Apple Emoji
        val previewTv = EmojiTextView(context).apply {
            text = item.unicode
            textSize = 38f
            gravity = Gravity.CENTER
            layoutParams = LayoutParams((64 * density).toInt(), (64 * density).toInt()).apply {
                bottomMargin = (8 * density).toInt()
            }
        }
        rootContainer.addView(previewTv)

        var currentSelectedVariant = item.unicode

        // If supports skin tone, show horizontal tone picker
        if (item.supportsSkinTone) {
            // All of Unicode's versions: 5 tones, or up to 25 mixed-tone pairs (👩🏻‍🤝‍👨🏿),
            // in rows of 6 (pairs: rows of 5, one per first person's tone).
            val all = listOf(item.unicode) + item.toneVariants
            val perRow = if (item.toneVariants.size > 5) 5 else 6
            val grid = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = (10 * density).toInt()
                }
            }
            val rowsOf = if (item.toneVariants.size > 5) listOf(listOf(item.unicode)) + item.toneVariants.chunked(perRow) else all.chunked(perRow)
            for (chunk in rowsOf) {
                val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
                for (variant in chunk) {
                    val btn = EmojiTextView(context).apply {
                        text = variant
                        textSize = 24f
                        gravity = Gravity.CENTER
                        val size = (38 * density).toInt()
                        layoutParams = LayoutParams(size, size).apply { marginEnd = (4 * density).toInt() }
                        // Tap: type this version (iOS). Hold: pick it for the sticker below
                        // (the preview shows it and the popup stays open).
                        setOnClickListener {
                            currentSelectedVariant = variant
                            previewTv.text = variant
                            onEmojiClicked(variant)
                            dialog.dismiss()
                        }
                        setOnLongClickListener {
                            currentSelectedVariant = variant
                            previewTv.text = variant
                            for (i in 0 until grid.childCount) (grid.getChildAt(i) as? LinearLayout)?.let { r ->
                                for (j in 0 until r.childCount) r.getChildAt(j).background = null
                            }
                            background = GradientDrawable().apply {
                                setColor(if (currentTheme.isDark) 0x33FFFFFF else 0x1A000000); cornerRadius = 10f * density
                            }
                            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                            true
                        }
                    }
                    row.addView(btn)
                }
                grid.addView(row)
            }
            rootContainer.addView(grid)
        }

        try {
            val token = anchor.windowToken ?: windowToken
            if (token != null) {
                dialog.window?.attributes?.token = token
                dialog.window?.setType(android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG)
            }
        } catch (_: Throwable) {}

        val isNothing = DeviceDetector.isNothingPhone()
        val shortBrand = DeviceDetector.getShortBrandName()

        if (isNothing) {
            // Nothing Phone: "Larp?" Action Button (Inserts authentic Apple iOS PNG sticker)
            val larpBtn = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                val padH = (16 * density).toInt()
                val padV = (8 * density).toInt()
                setPadding(padH, padV, padH, padV)
                background = GradientDrawable().apply {
                    setColor(currentTheme.accentBlue)
                    cornerRadius = 19f * density
                }
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, (38 * density).toInt())
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    onEmojiLarpRequested?.invoke(currentSelectedVariant)
                    dialog.dismiss()
                }
            }

            val larpText = TextView(context).apply {
                text = tr("🍎 Larp? (iOS Sticker)")
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(currentTheme.returnKeyText)
            }
            larpBtn.addView(larpText)
            rootContainer.addView(larpBtn)
        } else {
            // Non-Nothing device: 1-Tap zFont 3 Auto-Apply button + Insert Sticker option
            val applyBtn = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER
                val padH = (16 * density).toInt()
                val padV = (8 * density).toInt()
                setPadding(padH, padV, padH, padV)
                background = GradientDrawable().apply {
                    setColor(currentTheme.accentBlue)
                    cornerRadius = 19f * density
                }
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, (38 * density).toInt()).apply {
                    bottomMargin = (8 * density).toInt()
                }
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    dialog.dismiss()
                    // A keyboard can't show the app's dialogs reliably: hand over to Settings,
                    // which runs the same iOS emoji flow (glass dialogs, changes nothing if the
                    // phone already shows iOS emoji).
                    com.bmcodz.keyboard.settings.ui.IosEmojiStart.pending = true
                    try {
                        context.startActivity(android.content.Intent(context, com.bmcodz.keyboard.settings.BMKSettingsActivity::class.java)
                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            .putExtra("apply_ios_emoji", true))
                    } catch (_: Exception) { com.bmcodz.keyboard.settings.ui.IosEmojiStart.pending = false }
                }
            }

            val applyText = TextView(context).apply {
                text = tr("🚀 Auto-Apply iOS Emojis ({0})").replace("{0}", shortBrand)
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(currentTheme.returnKeyText)
            }
            applyBtn.addView(applyText)
            rootContainer.addView(applyBtn)

            val stickerBtn = TextView(context).apply {
                text = tr("🍎 Insert as iOS Sticker")
                textSize = 13f
                setTextColor(currentTheme.accentBlue)
                val pad = (6 * density).toInt()
                setPadding(pad, pad, pad, pad)
                setOnClickListener {
                    onEmojiLarpRequested?.invoke(currentSelectedVariant)
                    dialog.dismiss()
                }
            }
            rootContainer.addView(stickerBtn)
        }

        dialog.setContentView(rootContainer)
        try {
            dialog.show()
        } catch (_: Exception) {}
    }

    fun applyTheme(theme: ThemeColors) {
        fontTheme = theme
        fontTitle?.setTextColor(theme.textPrimary)
        fontBody?.setTextColor(theme.textSecondary)
        currentTheme = theme
        searchPill.background = GradientDrawable().apply {
            setColor(if (theme.isDark) 0x29FFFFFF else 0x14000000)
            cornerRadius = 19f * d
        }
        searchIcon.setColorFilter(theme.textSecondary)
        sectionTitle.setTextColor(theme.textSecondary)
        searchClose.setTextColor(theme.accentBlue)
        backToAlphaBtn.setTextColor(theme.textPrimary)
        backspaceBtn.setColorFilter(theme.textPrimary)
        globeIconView.setColorFilter(theme.bottomIcon)
        micIconView.setColorFilter(theme.bottomIcon)
        stickerBrowser.applyTheme(theme)
        updateSearchField()
        updateCategoryIconHighlights()
    }

    // ---------------------------------------------------------------- emoji font prompt

    /**
     * Called every time the panel opens. If the iOS emoji font is on but not on the phone, the
     * grid is replaced by the download card until the user downloads it or taps Not Now; the
     * next open asks again. Returns true when the card is showing.
     */
    fun checkEmojiFont(): Boolean {
        val prefs = com.bmcodz.keyboard.settings.KeyboardPreferences(context)
        val provider = com.bmcodz.keyboard.emoji.EmojiFonts.current
        if (!prefs.iosEmojiFont || provider.isAvailable(context)) { hideFontPrompt(); return false }
        showFontPrompt(provider)
        return true
    }

    private fun buildFontCard(): LinearLayout {
        val ui = GlassUi(context, fontTheme)
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            setPadding((24 * d).toInt(), 0, (24 * d).toInt(), (6 * d).toInt())
        }
        fontTitle = ui.text(tr("iOS Emoji"), 17f, fontTheme.textPrimary, bold = true).apply { gravity = Gravity.CENTER }
        col.addView(fontTitle)
        fontBody = ui.text("", 13.5f, fontTheme.textSecondary).apply {
            gravity = Gravity.CENTER
            setPadding(0, (6 * d).toInt(), 0, (10 * d).toInt())
        }
        col.addView(fontBody, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        // A thin bar drawn by hand: no new asset, and it looks the same on every phone.
        val track = android.widget.FrameLayout(context).apply {
            background = GradientDrawable().apply {
                setColor(if (fontTheme.isDark) 0x33FFFFFF else 0x1F000000)
                cornerRadius = 2f * d
            }
        }
        fontFill = View(context).apply {
            background = GradientDrawable().apply {
                setColor(fontTheme.accentBlue)
                cornerRadius = 2f * d
            }
            layoutParams = android.widget.FrameLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT)
        }
        track.addView(fontFill)
        track.visibility = View.GONE
        fontTrack = track
        col.addView(track, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (4 * d).toInt()))
        val row = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER }
        fontDownload = ui.pill(tr("Download"), filled = true) { startFontDownload() }
        fontSkip = ui.pill(tr("Not Now")) { hideFontPrompt() }
        row.addView(fontDownload, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (40 * d).toInt()))
        row.addView(fontSkip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, (40 * d).toInt()).apply { marginStart = (8 * d).toInt() })
        col.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = (14 * d).toInt() })
        return col
    }

    private fun showFontPrompt(provider: com.bmcodz.keyboard.emoji.EmojiFontProvider) {
        fontBusy = false
        recyclerView.visibility = View.GONE
        stickerBrowser.visibility = View.GONE
        fontCard?.visibility = View.VISIBLE
        fontTrack?.visibility = View.GONE
        fontTitle?.text = tr(provider.name)
        val mb = provider.sizeMb(context)
        val metered = !com.bmcodz.keyboard.settings.Packs.unmetered(context)
        var body = tr("The iOS emoji style is a {0} MB download. Until it is here, your phone's own emoji are used.")
            .replace("{0}", mb.toString())
        if (metered) body += " " + tr("You are on mobile data.")
        fontBody?.text = body
        fontDownload?.visibility = View.VISIBLE
        fontSkip?.visibility = View.VISIBLE
    }

    private fun hideFontPrompt() {
        fontCard?.visibility = View.GONE
        fontTrack?.visibility = View.GONE
        fontBusy = false
        recyclerView.visibility = View.VISIBLE
    }

    /** The tap is the consent, on Wi-Fi or on mobile data: the size was on the card. */
    private fun startFontDownload() {
        if (fontBusy) return
        val provider = com.bmcodz.keyboard.emoji.EmojiFonts.current
        if (provider.packPath.isBlank() || provider.isAvailable(context)) { hideFontPrompt(); return }
        fontBusy = true
        fontTitle?.text = tr("Downloading…")
        fontBody?.text = ""
        fontDownload?.visibility = View.GONE
        fontTrack?.visibility = View.VISIBLE
        setFontProgress(0)
        com.bmcodz.keyboard.settings.Packs.download(
            context.applicationContext, provider.packPath,
            { pct -> post { setFontProgress(pct) } }
        ) { ok ->
            fontBusy = false
            if (ok) {
                // Parse off the main thread, then rebuild the grid so the cells use it.
                EmojiTextView.reset()
                Thread {
                    EmojiTextView.getBundledTypeface(context)
                    post {
                        hideFontPrompt()
                        val a = recyclerView.adapter
                        if (a != null) { recyclerView.adapter = null; recyclerView.adapter = a }
                    }
                }.start()
            } else {
                fontTitle?.text = tr("Couldn't download")
                fontBody?.text = tr("Check your connection and try again.")
                fontTrack?.visibility = View.GONE
                fontDownload?.visibility = View.VISIBLE
            }
        }
    }

    private fun setFontProgress(pct: Int) {
        val track = fontTrack ?: return
        val fill = fontFill ?: return
        val w = track.width
        if (w <= 0) return
        val lp = fill.layoutParams as android.widget.FrameLayout.LayoutParams
        lp.width = (w * pct / 100).coerceIn(0, w)
        fill.layoutParams = lp
    }

    private class EmojiRecyclerAdapter(
        private val onItemClick: (String) -> Unit,
        private val onItemLongClick: (EmojiItem, View) -> Unit
    ) : RecyclerView.Adapter<EmojiRecyclerAdapter.ViewHolder>() {

        private val items = ArrayList<EmojiItem>()
        private var cellW = 0
        private var cellH = 0

        fun setItems(newItems: List<EmojiItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        fun setCellSize(w: Int, h: Int) {
            if (w == cellW && h == cellH) return
            cellW = w; cellH = h
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val tv = EmojiTextView(parent.context).apply {
                gravity = Gravity.CENTER
                includeFontPadding = false
                layoutParams = RecyclerView.LayoutParams(1, 1)
            }
            return ViewHolder(tv)
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val d = holder.tv.resources.displayMetrics.density
            val w = if (cellW > 0) cellW else (48 * d).toInt()
            val h = if (cellH > 0) cellH else (48 * d).toInt()
            val lp = holder.tv.layoutParams
            if (lp.width != w || lp.height != h) { lp.width = w; lp.height = h; holder.tv.layoutParams = lp }
            holder.tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, minOf(w, h) * 0.66f)
            holder.tv.text = item.unicode
            if (item.unicode.isEmpty()) {
                holder.tv.setOnClickListener(null); holder.tv.setOnLongClickListener(null)
                holder.tv.isClickable = false; holder.tv.isLongClickable = false
                return
            }
            holder.tv.setOnClickListener { onItemClick(item.unicode) }
            holder.tv.setOnLongClickListener { onItemLongClick(item, holder.tv); true }
        }

        override fun getItemCount(): Int = items.size

        class ViewHolder(val tv: EmojiTextView) : RecyclerView.ViewHolder(tv)
    }
}
