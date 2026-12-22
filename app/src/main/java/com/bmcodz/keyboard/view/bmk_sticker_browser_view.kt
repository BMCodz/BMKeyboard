/*
 * BMKeyboard - sticker browser
 * Copyright (C) 2026 bmcodz (Basem Mohamed)
 *
 * This file is part of BM Keyboard. See the LICENSE file at the
 * root of the project for the terms it is distributed under.
 */
package com.bmcodz.keyboard.view

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bmcodz.keyboard.i18n.tr
import com.bmcodz.keyboard.stickers.BMKBundledPacks
import com.bmcodz.keyboard.stickers.CustomSticker
import com.bmcodz.keyboard.stickers.StickerPack
import com.bmcodz.keyboard.stickers.StickerPackStore
import com.bmcodz.keyboard.stickers.whatsapp.BMKStickerContentProvider
import com.bmcodz.keyboard.theme.ThemeColors
import org.json.JSONArray

/**
 * The keyboard's sticker browser: one row of pack-name chips at the bottom, the stickers above it.
 *
 * The bar is a single scrolling row of names, in the order the user meets them: Recents (only once
 * something is in there), Favourites, the packs they imported, their own packs, packs from the
 * Store, then the packs that come with the app. A chevron on the left goes back to emoji; a "+" on
 * the right opens the import and Store menu. There is no icon tab strip: the names are the tabs.
 */
class StickerBrowserView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    enum class WhatsAppKind { REGULAR, BUSINESS }

    /**
     * Kept for the callers that still set a tab by name. The bar itself is built from the packs
     * that exist, so [PACKS] now means "the first pack chip" and [RECENTS]/[FAVORITES] pick those.
     */
    enum class StickerTab { RECENTS, FAVORITES, PACKS, WHATSAPP, WHATSAPP_BUSINESS, CREATE, STORE }

    var onStickerSelected: ((StickerPack, CustomSticker) -> Unit)? = null
    var onManageRequested: (() -> Unit)? = null
    var onOpenStoreRequested: (() -> Unit)? = null
    var onWhatsAppImportRequested: ((WhatsAppKind) -> Unit)? = null
    /** Import a Telegram or Signal pack from a link (the v7.10 sheet takes either). */
    var onImportRequested: (() -> Unit)? = null
    var onBackToEmojiRequested: (() -> Unit)? = null

    var currentTab: StickerTab = StickerTab.RECENTS
    /** Restricts the pack chips to one pack, when a caller opens the browser on a single pack. */
    var whatsappPackFilter: String? = null

    private val d = resources.displayMetrics.density
    private val store = StickerPackStore.get(context)
    private val prefs: SharedPreferences =
        context.getSharedPreferences("bm_sticker_prefs", Context.MODE_PRIVATE)

    private val contentRecycler: RecyclerView
    private val cellAdapter: CellAdapter
    private val chipsScroll: HorizontalScrollView
    private val chipsRow: LinearLayout
    private val chipViews = mutableListOf<Pair<String, TextView>>()
    private val dividers = mutableListOf<View>()
    private val barLine: View
    private val bar: LinearLayout
    private val backView: TextView
    private val plusView: TextView
    private val emptyHolder: LinearLayout
    private val emptyTextView: TextView
    private val emptyHintView: TextView

    private var packs: List<StickerPack> = emptyList()
    private var selected: String? = null
    private var theme: ThemeColors = ThemeColors.Light
    private var favoritesSet: Set<String> = emptySet()
    private var bundledIds: Set<String> = emptySet()
    private var seeding = false
    private var popup: PopupWindow? = null

    // The sideways drag that runs off the end of a pack: where it started, how far it has gone, and
    // whether it has already changed packs (one change per gesture).
    /** Plays a sticker's sound while the panel is open; one at a time, released on the next. */
    private var soundPlayer: android.media.MediaPlayer? = null

    private fun playSound(pack: StickerPack, sticker: CustomSticker) {
        val file = store.soundFileFor(pack.id, sticker) ?: return
        runCatching {
            soundPlayer?.release()
            soundPlayer = android.media.MediaPlayer().apply {
                setDataSource(file.path)
                setOnCompletionListener { player ->
                    player.release()
                    if (soundPlayer === player) soundPlayer = null
                }
                prepare()
                start()
            }
        }.onFailure {
            soundPlayer?.release()
            soundPlayer = null
        }
    }

    override fun onDetachedFromWindow() {
        soundPlayer?.release()
        soundPlayer = null
        super.onDetachedFromWindow()
    }

    private var edgeDownX = 0f
    private var edgeDownY = 0f
    private var edgeMoved = 0f
    private var edgeChanged = false

    private class CellItem(val pack: StickerPack, val sticker: CustomSticker) {
        val key: String get() = "${pack.id}|${sticker.id}"
    }

    /** RecyclerView ViewHolder must live outside the adapter (Kotlin forbids a class inside an inner class). */
    private class CellHolder(
        val frame: FrameLayout,
        val thumb: ImageView,
        val star: LinearLayout,
        val sound: LinearLayout,
    ) : RecyclerView.ViewHolder(frame)

    private inner class CellAdapter : RecyclerView.Adapter<CellHolder>() {
        var items: List<CellItem> = emptyList()
        var onTap: ((CellItem) -> Unit)? = null
        var onLongPress: ((CellItem) -> Unit)? = null

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CellHolder {
            val frame = FrameLayout(parent.context).apply {
                layoutParams = LayoutParams((72 * d).toInt(), (72 * d).toInt())
                setPadding((2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt())
            }
            val thumb = ImageView(parent.context).apply {
                layoutParams = LayoutParams((60 * d).toInt(), (60 * d).toInt())
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            frame.addView(thumb)
            val star = LinearLayout(parent.context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
            }
            star.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(theme.accentBlue)
            }
            star.addView(TextView(parent.context).apply {
                text = "★"
                textSize = 9f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
            })
            val starParams = FrameLayout.LayoutParams((12 * d).toInt(), (12 * d).toInt())
            starParams.gravity = Gravity.TOP or Gravity.END
            star.layoutParams = starParams
            frame.addView(star)
            // v7.95: a note in the corner of every sticker that carries a sound, so the panel says
            // which ones speak before they are tapped.
            val sound = LinearLayout(parent.context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
            }
            sound.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(theme.accentBlue)
            }
            sound.addView(TextView(parent.context).apply {
                text = "♪"
                textSize = 8f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
            })
            val soundParams = FrameLayout.LayoutParams((12 * d).toInt(), (12 * d).toInt())
            soundParams.gravity = Gravity.BOTTOM or Gravity.END
            sound.layoutParams = soundParams
            frame.addView(sound)
            return CellHolder(frame, thumb, star, sound)
        }

        override fun onBindViewHolder(holder: CellHolder, position: Int) {
            val item = items[position]
            val pad = (2 * d).toInt()
            holder.frame.setPadding(pad, pad, pad, pad)
            val file = store.fileFor(item.pack.id, item.sticker)
            if (file == null) {
                holder.thumb.setImageResource(android.R.drawable.ic_menu_add)
                holder.thumb.setColorFilter(theme.textSecondary)
            } else {
                // Stop the animation of the cell this view is being reused from, or it keeps
                // running off screen (v7.83).
                (holder.thumb.drawable as? android.graphics.drawable.AnimatedImageDrawable)?.stop()
                holder.thumb.setImageDrawable(null)
                holder.thumb.clearColorFilter()
                val tag = file.path
                holder.thumb.tag = tag
                // An animated sticker is drawn as an animation; everything else stays a bitmap.
                if (item.sticker.animated) {
                    StickerThumbnailLoader.loadAnimated(file, (60 * d).toInt()) { drawable ->
                        if (holder.thumb.tag == tag) {
                            if (drawable != null) holder.thumb.setImageDrawable(drawable)
                            else {
                                holder.thumb.setImageResource(android.R.drawable.ic_menu_add)
                                holder.thumb.setColorFilter(theme.textSecondary)
                            }
                        }
                    }
                } else {
                    StickerThumbnailLoader.load(file, (60 * d).toInt()) { bitmap ->
                        if (holder.thumb.tag == tag) {
                            if (bitmap != null) holder.thumb.setImageBitmap(bitmap)
                            else {
                                holder.thumb.setImageResource(android.R.drawable.ic_menu_add)
                                holder.thumb.setColorFilter(theme.textSecondary)
                            }
                        }
                    }
                }
            }
            holder.star.visibility = if (favoritesSet.contains(item.key)) View.VISIBLE else View.GONE
            holder.sound.visibility = if (item.sticker.soundFile.isNotBlank() &&
                store.soundFileFor(item.pack.id, item.sticker) != null
            ) View.VISIBLE else View.GONE
            holder.thumb.setOnClickListener { onTap?.invoke(item) }
            holder.thumb.setOnLongClickListener {
                holder.thumb.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                val wasFavorite = favoritesSet.contains(item.key)
                onLongPress?.invoke(item)
                val msg = if (wasFavorite) tr("Removed from Favourites") else tr("Added to Favourites")
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                true
            }
        }

        override fun getItemCount(): Int = items.size
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(android.graphics.Color.TRANSPARENT)

        cellAdapter = this.CellAdapter()
        cellAdapter.onTap = { cell ->
            addRecent(cell.pack.id, cell.sticker.id)
            // A sticker that came with a sound plays it here, where the keyboard owns the audio
            // (v7.85). WhatsApp plays its own copies from packs it holds; this is for the panel.
            playSound(cell.pack, cell.sticker)
            onStickerSelected?.invoke(cell.pack, cell.sticker)
        }
        cellAdapter.onLongPress = { cell -> toggleFavorite(cell.pack, cell.sticker) }

        // 1. The stickers.
        contentRecycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 3, GridLayoutManager.HORIZONTAL, false)
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            adapter = this@StickerBrowserView.cellAdapter
        }
        addView(contentRecycler)
        // Sideways drags belong to the list until it has nowhere left to go; past that they change
        // pack, which is the same axis as the stickers themselves scroll on.
        contentRecycler.setOnTouchListener(edgeSwipeListener())

        // 2. The empty state: a line of what is here, and a smaller line of what to do about it.
        emptyHolder = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
        }
        emptyTextView = TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        emptyHintView = TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 13f
            setPadding((24 * d).toInt(), (6 * d).toInt(), (24 * d).toInt(), 0)
        }
        emptyHolder.addView(emptyTextView)
        emptyHolder.addView(emptyHintView)
        emptyHolder.setOnTouchListener(edgeSwipeListener())
        addView(emptyHolder)

        // 3. One bar: back chevron, the pack names, "+", with a hairline so the stickers end cleanly.
        barLine = View(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (0.5f * d).toInt().coerceAtLeast(1))
            setBackgroundColor(theme.separator)
        }
        addView(barLine)
        bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((2 * d).toInt(), 0, (2 * d).toInt(), 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (42 * d).toInt())
        }
        backView = TextView(context).apply {
            text = "\u2039"
            textSize = 22f
            gravity = Gravity.CENTER
            layoutParams = LayoutParams((34 * d).toInt(), LayoutParams.MATCH_PARENT)
            isClickable = true
            setOnClickListener { onBackToEmojiRequested?.invoke() }
        }
        chipsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            // The names fade out at both ends instead of being cut, so nothing looks clipped.
            isHorizontalFadingEdgeEnabled = true
            setFadingEdgeLength((18 * d).toInt())
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        }
        chipsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        chipsScroll.addView(
            chipsRow,
            ViewGroup.LayoutParams(LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        plusView = TextView(context).apply {
            text = "+"
            textSize = 22f
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            layoutParams = LayoutParams((38 * d).toInt(), LayoutParams.MATCH_PARENT)
            isClickable = true
            setOnClickListener { toggleMenu(it) }
        }
        bar.addView(backView)
        bar.addView(hairline())
        bar.addView(chipsScroll)
        bar.addView(hairline())
        bar.addView(plusView)
        addView(bar)

        refresh()
    }

    // ---- the bar ----

    /** A 1px vertical rule, so the fixed slots read as separate from the scrolling names. */
    private fun hairline(): View {
        val v = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                (0.5f * d).toInt().coerceAtLeast(1), (22 * d).toInt()
            )
            setBackgroundColor(theme.separator)
        }
        dividers += v
        return v
    }

    /** The chips, in the order they are met: Recents, Favourites, imported, own, Store, bundled. */
    private fun rebuildBar() {
        chipsRow.removeAllViews()
        chipViews.clear()

        val recentsExist = readPrefStrings("recents").isNotEmpty()
        if (recentsExist) addChip(tr("Recents"), "recents")
        addChip(tr("Favourites"), "favorites")

        val ordered = orderedPacks()
        for (p in ordered) addChip(p.name, "pack:${p.id}")

        val keys = chipViews.map { it.first }
        if (selected == null || !keys.contains(selected)) {
            selected = keys.firstOrNull()
        }
        currentTab = when {
            selected == "recents" -> StickerTab.RECENTS
            selected == "favorites" -> StickerTab.FAVORITES
            else -> StickerTab.PACKS
        }
        paintChips()
    }

    /**
     * Packs in the order the bar shows them: what the user imported, then their own, then Store
     * downloads, then the three that ship with the app. Ties keep the store's own order.
     */
    private fun orderedPacks(): List<StickerPack> {
        val filter = whatsappPackFilter
        val all = if (filter == null) packs else packs.filter { it.id == filter }
        fun rank(p: StickerPack): Int = when {
            bundledIds.contains(p.id) -> 4
            p.source.startsWith("store:") -> 3
            p.source.isBlank() -> 2
            else -> 1
        }
        return all.sortedBy { rank(it) }
    }

    private fun addChip(label: String, key: String) {
        val chip = TextView(context).apply {
            text = label
            textSize = 13f
            maxLines = 1
            gravity = Gravity.CENTER
            setPadding((12 * d).toInt(), 0, (12 * d).toInt(), 0)
            layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (32 * d).toInt()).apply {
                marginStart = (2 * d).toInt()
                marginEnd = (2 * d).toInt()
            }
            isClickable = true
            setOnClickListener { _ -> selectChip(key) }
        }
        chipsRow.addView(chip)
        chipViews += key to chip
    }

    /**
     * A sideways drag that the list cannot use any more: once it passes [EDGE_SWIPE_DP] the pack
     * changes. The list itself handles the drag while it can still scroll, so the two never fight.
     */
    private fun edgeSwipeListener(): View.OnTouchListener = View.OnTouchListener { _, event ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                edgeDownX = event.x
                edgeDownY = event.y
                edgeMoved = 0f
                edgeChanged = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (edgeChanged) return@OnTouchListener false
                val dx = event.x - edgeDownX
                val dy = event.y - edgeDownY
                // A mostly vertical drag is not this gesture.
                if (kotlin.math.abs(dy) > kotlin.math.abs(dx)) return@OnTouchListener false
                val forward = dx < 0
                val room = contentRecycler.canScrollHorizontally(if (forward) 1 else -1)
                if (room) {
                    edgeMoved = 0f
                    return@OnTouchListener false
                }
                edgeMoved = kotlin.math.abs(dx)
                if (edgeMoved > EDGE_SWIPE_DP * d) {
                    edgeChanged = true
                    switchPack(if (forward) 1 else -1)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                edgeMoved = 0f
                edgeChanged = false
            }
        }
        false
    }

    /** The view the gesture and the shake act on: the list, or the message when a pack is empty. */
    private fun listView(): View =
        if (contentRecycler.visibility == View.VISIBLE) contentRecycler else emptyHolder

    /**
     * Moves one pack along, in the direction the drag was going. The list is pushed away, the pack
     * behind it is swapped in, and the new one settles back with a short bounce, so the change reads
     * as a different pack and not as more of the same. At the first or last pack the push and bounce
     * happen with nothing behind it: the edge says so, and the bar does not move.
     */
    private fun switchPack(direction: Int) {
        val keys = chipViews.map { it.first }
        val index = keys.indexOf(selected)
        if (index < 0) return
        val key = keys.getOrNull(index + direction)
        val view = listView()
        view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        view.animate().cancel()
        val push = -(10 * d) * direction
        view.animate().translationX(push).setDuration(80).withEndAction {
            if (key != null) {
                selected = key
                currentTab = tabFor(key)
                updateContent()
                contentRecycler.scrollToPosition(0)
            }
            val back = if (key != null) -push * 0.6f else 0f
            view.translationX = back
            view.animate().translationX(0f).setDuration(150).start()
        }.start()
    }

    private fun tabFor(key: String): StickerTab = when {
        key == "recents" -> StickerTab.RECENTS
        key == "favorites" -> StickerTab.FAVORITES
        else -> StickerTab.PACKS
    }

    private fun selectChip(key: String) {
        // v8.18: an empty Favourites says how to fill it, then puts the user on a pack where there
        // is something to long-press, instead of leaving them on a blank page.
        if (key == "favorites" && itemsFor("favorites").isEmpty()) {
            Toast.makeText(
                context,
                tr("Long-press any sticker to add it to Favourites"),
                Toast.LENGTH_SHORT,
            ).show()
            val firstPack = firstPackWithStickers()
            if (firstPack != null) {
                selected = firstPack
                currentTab = tabFor(firstPack)
                paintChips()
                updateContent()
                return
            }
        }
        selected = key
        currentTab = tabFor(key)
        paintChips()
        updateContent()
    }

    /** The first pack chip that has a sticker behind it, or null when nothing does. */
    private fun firstPackWithStickers(): String? = chipViews
        .map { it.first }
        .firstOrNull { it.startsWith("pack:") && itemsFor(it).isNotEmpty() }

    private fun paintChips() {
        for ((key, chip) in chipViews) {
            val on = key == selected
            chip.setTextColor(if (on) theme.textPrimary else theme.textSecondary)
            chip.typeface = if (on) Typeface.create("sans-serif-medium", Typeface.NORMAL)
            else Typeface.create("sans-serif", Typeface.NORMAL)
            chip.background = if (on) GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 16f * d
                setColor(theme.selectionFill)
            } else null
        }
        val lit = chipViews.firstOrNull { it.first == selected }?.second ?: return
        if (chipsScroll.width <= 0) return
        val x = lit.left - (chipsScroll.width - lit.width) / 2
        chipsScroll.smoothScrollTo(x.coerceAtLeast(0), 0)
    }

    // ---- the "+" menu ----

    private fun toggleMenu(anchor: View) {
        val existing = popup
        if (existing != null && existing.isShowing) { existing.dismiss(); return }
        val card = LinearLayout(context).apply {
            orientation = VERTICAL
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 14f * d
                setColor(theme.popupBackground)
            }
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
        }
        fun row(label: String, onClick: () -> Unit) {
            if (card.childCount > 0) {
                card.addView(View(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, (0.5f * d).toInt().coerceAtLeast(1)
                    ).apply { marginStart = (12 * d).toInt(); marginEnd = (12 * d).toInt() }
                    setBackgroundColor(theme.separator)
                })
            }
            val row = TextView(context).apply {
                text = label
                textSize = 15f
                gravity = Gravity.CENTER_VERTICAL
                setTextColor(theme.textPrimary)
                setPadding((16 * d).toInt(), 0, (16 * d).toInt(), 0)
                layoutParams = LinearLayout.LayoutParams((240 * d).toInt(), (48 * d).toInt())
                isClickable = true
                setOnClickListener { _ ->
                    popup?.dismiss()
                    onClick()
                }
            }
            card.addView(row)
        }
        row(tr("Import from WhatsApp")) { onWhatsAppImportRequested?.invoke(WhatsAppKind.REGULAR) }
        row(tr("Import from Telegram / Signal")) { onImportRequested?.invoke() }
        row(tr("Sticker Store")) { onOpenStoreRequested?.invoke() }
        // v7.98: the pack on screen, straight into WhatsApp's picker. A keyboard cannot send audio
        // with a sticker (WhatsApp has no such API), so a pack WhatsApp owns is the only way its
        // sound travels; this is the shortest route to that.
        currentPack()?.let { pack ->
            if (pack.stickers.any { it.soundFile.isNotBlank() }) {
                row(tr("Add this pack to WhatsApp")) {
                    if (!BMKStickerContentProvider.addToWhatsApp(context, pack)) {
                        Toast.makeText(context, tr("WhatsApp is not installed"), Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        row(tr("Manage stickers")) { onManageRequested?.invoke() }

        val menuW = (256 * d).toInt()
        card.measure(
            View.MeasureSpec.makeMeasureSpec(menuW, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        // It opens upwards from the bar and never leaves the panel: on a short keyboard the four
        // rows scroll inside a card that stops at the top edge.
        val room = (height - bar.height - (10 * d).toInt()).coerceAtLeast((132 * d).toInt())
        val cardH = card.measuredHeight
        val rounded = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 14f * d
            setColor(theme.popupBackground)
        }
        val content: View
        val contentH: Int
        if (cardH > room) {
            content = ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                background = rounded
                addView(card, ViewGroup.LayoutParams(menuW, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            contentH = room
        } else {
            content = card
            contentH = cardH
        }
        val win = PopupWindow(content, menuW, contentH, true)
        win.setBackgroundDrawable(null)
        win.isOutsideTouchable = true
        win.elevation = 10f * d
        win.showAsDropDown(anchor, -(menuW - anchor.width), -(contentH + anchor.height + (6 * d).toInt()))
        popup = win
    }

    // ---- prefs helpers ----

    private fun readPrefStrings(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<String>()
            for (i in 0 until arr.length()) out.add(arr.getString(i))
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun writePrefStrings(key: String, values: List<String>) {
        prefs.edit().putString(key, JSONArray(values).toString()).apply()
    }

    private fun addRecent(packId: String, stickerId: String) {
        val key = "$packId|$stickerId"
        val list = readPrefStrings("recents").toMutableList()
        list.removeAll(list.filter { it == key })
        list.add(0, key)
        while (list.size > 40) list.removeAt(list.size - 1)
        writePrefStrings("recents", list)
    }

    private fun toggleFavorite(pack: StickerPack, sticker: CustomSticker) {
        val key = "${pack.id}|${sticker.id}"
        val list = readPrefStrings("favorites").toMutableList()
        val idx = list.indexOf(key)
        if (idx >= 0) list.removeAt(idx) else list.add(key)
        while (list.size > 100) list.removeAt(list.size - 1)
        writePrefStrings("favorites", list)
        favoritesSet = readPrefStrings("favorites").toSet()
        cellAdapter.notifyDataSetChanged()
        if (selected == "favorites") updateContent()
    }

    private fun resolveRefs(refs: List<String>): List<CellItem> {
        val out = ArrayList<CellItem>()
        val seen = HashSet<String>()
        for (ref in refs) {
            val parts = ref.split("|")
            if (parts.size != 2) continue
            val pack = store.pack(parts[0]) ?: continue
            val sticker = pack.stickers.firstOrNull { it.id == parts[1] } ?: continue
            val item = CellItem(pack, sticker)
            // v8.18: the same sticker once. A list that somehow holds a reference twice shows it once.
            if (!seen.add(item.key)) continue
            out.add(item)
        }
        return out
    }

    // ---- content ----

    private fun itemsFor(key: String?): List<CellItem> = when {
        key == "recents" -> resolveRefs(readPrefStrings("recents"))
        key == "favorites" -> resolveRefs(readPrefStrings("favorites"))
        key != null && key.startsWith("pack:") -> {
            val pack = store.pack(key.removePrefix("pack:"))
            if (pack == null) emptyList() else pack.stickers.map { CellItem(pack, it) }.distinctBy { it.key }
        }
        else -> emptyList()
    }

    private fun updateContent() {
        val items = itemsFor(selected)
        cellAdapter.items = items
        cellAdapter.notifyDataSetChanged()
        if (items.isEmpty()) {
            contentRecycler.visibility = View.GONE
            emptyHolder.visibility = View.VISIBLE
            showEmptyState()
        } else {
            contentRecycler.visibility = View.VISIBLE
            emptyHolder.visibility = View.GONE
        }
        paintChips()
    }

    private fun showEmptyState() {
        val title: String
        val hint: String
        when {
            selected == "favorites" -> {
                title = tr("No Favourites yet")
                hint = tr("Long-press a sticker to add it here, and long-press it again to take it out.")
            }
            selected == "recents" -> {
                title = tr("Nothing here yet")
                hint = tr("Stickers you send show up here.")
            }
            packs.isEmpty() -> {
                title = tr("No sticker packs yet")
                hint = tr("Tap + to import a pack, or to open the Sticker Store.")
            }
            else -> {
                title = tr("This pack is empty")
                hint = ""
            }
        }
        emptyTextView.text = title
        emptyTextView.setTextColor(theme.textPrimary)
        emptyHintView.text = hint
        emptyHintView.visibility = if (hint.isEmpty()) View.GONE else View.VISIBLE
        emptyHintView.setTextColor(theme.textSecondary)
    }

    // ---- public API ----

    fun refresh() {
        store.reloadIfChanged()
        packs = store.packs()
        favoritesSet = readPrefStrings("favorites").toSet()
        bundledIds = BMKBundledPacks.bundledIds(context)
        // The packs that come with the app: installed once, in the background, then shown.
        if (!seeding && !BMKBundledPacks.isDone(context)) {
            seeding = true
            BMKBundledPacks.ensure(context) { installed ->
                seeding = false
                if (installed) refresh()
            }
        }
        // A caller that set a tab by name still lands somewhere real.
        if (selected == null) {
            selected = when (currentTab) {
                StickerTab.FAVORITES -> "favorites"
                else -> null
            }
        }
        rebuildBar()
        // v8.19: the panel opens on Recents whenever Recents has anything in it. An empty Recents
        // hands over to Favourites, and an empty Favourites to the first pack with stickers. A caller
        // that opened the browser on one pack keeps that pack.
        if (whatsappPackFilter == null) {
            selected = when {
                itemsFor("recents").isNotEmpty() -> "recents"
                itemsFor("favorites").isNotEmpty() -> "favorites"
                else -> firstPackWithStickers() ?: selected
            }
        }
        updateContent()
    }

    fun applyTheme(newTheme: ThemeColors) {
        theme = newTheme
        backView.setTextColor(newTheme.textPrimary)
        barLine.setBackgroundColor(newTheme.separator)
        for (v in dividers) v.setBackgroundColor(newTheme.separator)
        plusView.setTextColor(newTheme.accentBlue)
        paintChips()
        if (emptyHolder.visibility == View.VISIBLE) showEmptyState()
        cellAdapter.notifyDataSetChanged()
    }

    /** The pack whose stickers are on screen: the chosen tab, or the first one. */
    private fun currentPack(): StickerPack? =
        store.pack(selected?.removePrefix("pack:")) ?: packs.firstOrNull()

    fun selectedPackForTest(): StickerPack? =
        store.pack(selected?.removePrefix("pack:")) ?: packs.firstOrNull()

    fun stickerCountForTest(): Int = selectedPackForTest()?.stickers?.size ?: 0

    fun selectPackForTest(packId: String) {
        selected = "pack:$packId"
    }


    private companion object {
        /** How far a drag has to run past the end of a pack before it counts as "next pack". */
        const val EDGE_SWIPE_DP = 44f
    }

}
