/*
 * BMKeyboard - sticker browser
 * Copyright (c) 2026 BMCodz
 * All rights reserved.
 *
 * This file is part of the BMKeyboard project by BMCodz.
 * Unauthorized copying, modification, or distribution is prohibited.
 */
package org.iosclone.keyboard.view

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.iosclone.keyboard.i18n.tr
import org.iosclone.keyboard.stickers.CustomSticker
import org.iosclone.keyboard.stickers.StickerPack
import org.iosclone.keyboard.stickers.StickerPackStore
import org.iosclone.keyboard.theme.ThemeColors
import org.json.JSONArray

/**
 * The keyboard's sticker browser: a bottom icon bar (Recents, Favorites,
 * WhatsApp, WhatsApp Business, Create, Store) with a content area on top
 * that shows one tab's stickers in a continuous horizontal scroll.
 */
class StickerBrowserView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    enum class WhatsAppKind { REGULAR, BUSINESS }
    enum class StickerTab { RECENTS, FAVORITES, PACKS, WHATSAPP, WHATSAPP_BUSINESS, CREATE, STORE }

    var onStickerSelected: ((StickerPack, CustomSticker) -> Unit)? = null
    var onManageRequested: (() -> Unit)? = null
    var onOpenStoreRequested: (() -> Unit)? = null
    var onWhatsAppImportRequested: ((WhatsAppKind) -> Unit)? = null
    var onBackToEmojiRequested: (() -> Unit)? = null

    var currentTab: StickerTab = StickerTab.RECENTS
    var whatsappPackFilter: String? = null

    private val d = resources.displayMetrics.density
    private val store = StickerPackStore.get(context)
    private val prefs: SharedPreferences =
        context.getSharedPreferences("bm_sticker_prefs", Context.MODE_PRIVATE)

    private val contentRecycler: RecyclerView
    private val cellAdapter: CellAdapter
    private val chipsScroll: HorizontalScrollView
    private val chipsRow: LinearLayout
    private val chipViews = mutableListOf<Pair<String?, LinearLayout>>()
    private val iconBar: LinearLayout
    private val backView: TextView
    private val emptyHolder: LinearLayout
    private val emptyTextView: TextView
    private val tabViews = mutableListOf<TabView>()

    private var packs: List<StickerPack> = emptyList()
    private var selectedId: String? = null
    /** The pack the indicator is on: the one the leftmost visible sticker belongs to. */
    private var indicatorPackId: String? = null
    private var theme: ThemeColors = ThemeColors.Light
    private var currentItems: List<CellItem> = emptyList()
    private var favoritesSet: Set<String> = emptySet()
    private var whatsappInstalled = false
    private var whatsappBusinessInstalled = false

    private val sourceWhatsapp: String = StickerPack.whatsappSource()
    private val sourceWhatsappBusiness: String = StickerPack.whatsappBusinessSource()

    private class CellItem(val pack: StickerPack, val sticker: CustomSticker, val packStart: Boolean = false) {
        val key: String get() = "${pack.id}|${sticker.id}"
    }

    /** RecyclerView ViewHolder must live outside the adapter (Kotlin forbids a class inside an inner class). */
    private class CellHolder(
        val frame: FrameLayout,
        val thumb: ImageView,
        val star: LinearLayout,
    ) : RecyclerView.ViewHolder(frame)

    private inner class TabView(val tab: StickerTab, val iconRes: Int?, val label: String) {
        val container: LinearLayout
        val underline: View
        val icon: ImageView
        init {
            container = LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (48 * d).toInt())
            }
            icon = ImageView(context).apply {
                layoutParams = LayoutParams((28 * d).toInt(), (28 * d).toInt())
                setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageResource(iconRes ?: android.R.drawable.ic_menu_add)
            }
            underline = View(context).apply {
                layoutParams = LayoutParams((28 * d).toInt(), (2 * d).toInt())
                setBackground(GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(0)
                })
            }
            container.addView(icon)
            container.addView(underline)
        }
    }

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
                layoutParams = FrameLayout.LayoutParams((12 * d).toInt(), (12 * d).toInt())
            }
            star.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(theme.accentBlue)
            }
            val badgeStar = TextView(parent.context).apply {
                text = "★"
                textSize = 9f
                setTextColor(0xFFFFFFFF.toInt())
                gravity = Gravity.CENTER
            }
            star.addView(badgeStar)
            val starParams = FrameLayout.LayoutParams((12 * d).toInt(), (12 * d).toInt())
            starParams.gravity = Gravity.TOP or Gravity.END
            star.layoutParams = starParams
            frame.addView(star)
            return CellHolder(frame, thumb, star)
        }

        override fun onBindViewHolder(holder: CellHolder, position: Int) {
            val item = items[position]
            // A wider gap where a new pack starts, so the packs read as separate sets.
            val lead = if (item.packStart) (8 * d).toInt() else (2 * d).toInt()
            holder.frame.setPadding(lead, (2 * d).toInt(), (2 * d).toInt(), (2 * d).toInt())
            val file = store.fileFor(item.pack.id, item.sticker)
            if (file == null) {
                holder.thumb.setImageResource(android.R.drawable.ic_menu_add)
                holder.thumb.setColorFilter(theme.textSecondary)
                holder.thumb.setOnClickListener(null)
                holder.thumb.setOnLongClickListener(null)
            } else {
                holder.thumb.setImageDrawable(null)
                val tag = file.path
                holder.thumb.tag = tag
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
            holder.star.visibility = if (favoritesSet.contains(item.key)) View.VISIBLE else View.GONE
            holder.thumb.setOnClickListener { onTap?.invoke(item) }
            holder.thumb.setOnLongClickListener {
                holder.thumb.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                val wasFavorite = favoritesSet.contains(item.key)
                onLongPress?.invoke(item)
                val msg = if (wasFavorite) "Removed from Favorites" else "Added to Favorites"
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                true
            }
        }

        override fun getItemCount(): Int = items.size
    }

    init {
        orientation = VERTICAL
        setBackgroundColor(android.graphics.Color.TRANSPARENT)

        whatsappInstalled = isAppInstalled("com.whatsapp")
        whatsappBusinessInstalled = isAppInstalled("com.whatsapp.w4b")

        cellAdapter = this.CellAdapter()
        cellAdapter.onTap = { cell ->
            addRecent(cell.pack.id, cell.sticker.id)
            onStickerSelected?.invoke(cell.pack, cell.sticker)
        }
        cellAdapter.onLongPress = { cell ->
            toggleFavorite(cell.pack, cell.sticker)
        }

        // 1. Content area: horizontal RecyclerView
        contentRecycler = RecyclerView(context).apply {
            layoutManager = GridLayoutManager(context, 3, GridLayoutManager.HORIZONTAL, false)
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = View.OVER_SCROLL_NEVER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            adapter = this@StickerBrowserView.cellAdapter
        }
        // Packs run into each other in one horizontal scroll: crossing into the next one gets a
        // light tick, and the pack indicator moves with you.
        contentRecycler.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                if (dx == 0) return
                val first = (rv.layoutManager as? GridLayoutManager)?.findFirstVisibleItemPosition() ?: return
                val item = cellAdapter.items.getOrNull(first) ?: return
                if (item.pack.id == indicatorPackId) return
                indicatorPackId = item.pack.id
                rv.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                highlightChip(item.pack.id)
            }
        })
        addView(contentRecycler)

        // Empty holder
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
        emptyHolder.addView(emptyTextView)
        addView(emptyHolder)

        // 2. Pack chips row (only for WhatsApp tabs)
        chipsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (46 * d).toInt())
        }
        chipsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
        }
        chipsScroll.addView(
            chipsRow,
            ViewGroup.LayoutParams(LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        // 3. Bottom icon bar (48dp)
        iconBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((4 * d).toInt(), 0, (4 * d).toInt(), 0)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (48 * d).toInt())
        }
        backView = TextView(context).apply {
            text = "<"
            textSize = 16f
            setPadding((4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt(), (4 * d).toInt())
            setOnClickListener { _ -> onBackToEmojiRequested?.invoke() }
        }
        iconBar.addView(backView)

        addTab(StickerTab.RECENTS, android.R.drawable.ic_menu_recent_history, tr("Recents"))
        addTab(StickerTab.FAVORITES, android.R.drawable.btn_star, tr("Favorites"))
        addTab(StickerTab.PACKS, android.R.drawable.ic_menu_agenda, tr("Packs"))
        if (whatsappInstalled) addTab(StickerTab.WHATSAPP, android.R.drawable.ic_menu_call, tr("WhatsApp"))
        if (whatsappBusinessInstalled) addTab(StickerTab.WHATSAPP_BUSINESS, android.R.drawable.ic_menu_call, tr("WhatsApp Business"))
        addTab(StickerTab.CREATE, android.R.drawable.ic_menu_add, tr("Create"))
        addTab(StickerTab.STORE, android.R.drawable.ic_menu_agenda, tr("Store"))
        addView(iconBar)
        // The pack bar is the bottom row, under the tabs: pack names only, with the one you are
        // inside lit and moving as the scroll goes.
        addView(chipsScroll)

        refresh()
    }

    private fun isAppInstalled(pkg: String): Boolean = try {
        context.packageManager.getPackageInfo(pkg, 0)
        true
    } catch (_: Exception) {
        false
    }

    private fun addTab(tab: StickerTab, iconRes: Int?, label: String) {
        val v = TabView(tab, iconRes, label)
        iconBar.addView(v.container)
        tabViews.add(v)
        v.icon.setOnClickListener { onTabSelected(tab) }
        updateTabHighlight()
    }

    private fun onTabSelected(tab: StickerTab) {
        if (tab == StickerTab.WHATSAPP || tab == StickerTab.WHATSAPP_BUSINESS) {
            val kind = if (tab == StickerTab.WHATSAPP) WhatsAppKind.REGULAR else WhatsAppKind.BUSINESS
            val source = if (kind == WhatsAppKind.REGULAR) sourceWhatsapp else sourceWhatsappBusiness
            if (store.packs().none { it.source == source }) {
                onWhatsAppImportRequested?.invoke(kind)
            }
        }
        currentTab = tab
        updateContent()
    }

    private fun updateTabHighlight() {
        for (v in tabViews) {
            v.icon.setColorFilter(if (currentTab == v.tab) theme.textPrimary else theme.textSecondary)
            v.underline.visibility = if (currentTab == v.tab) View.VISIBLE else View.GONE
            v.underline.setBackground(GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(theme.accentBlue)
            })
        }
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
    }

    private fun resolveRefs(refs: List<String>): List<CellItem> {
        val out = ArrayList<CellItem>()
        for (ref in refs) {
            val parts = ref.split("|")
            if (parts.size != 2) continue
            val pack = store.pack(parts[0]) ?: continue
            val sticker = pack.stickers.firstOrNull { it.id == parts[1] } ?: continue
            out.add(CellItem(pack, sticker))
        }
        return out
    }

    // ---- content per tab ----

    private fun whatsappItems(source: String): List<CellItem> {
        val packs = store.packs().filter { it.source == source }
        val filtered = if (whatsappPackFilter == null) packs else packs.filter { it.id == whatsappPackFilter }
        return filtered.flatMap { p -> p.stickers.mapIndexed { i, s -> CellItem(p, s, i == 0) } }
    }

    /** Every sticker of every pack, whatever brought it in: WhatsApp, the Store, or one the user built. */
    private fun allPackItems(): List<CellItem> {
        val packs = store.packs().filter { p ->
            p.source.startsWith("store:") || p.source != sourceWhatsapp && p.source != sourceWhatsappBusiness
        }
        val filtered = if (whatsappPackFilter == null) packs else packs.filter { it.id == whatsappPackFilter }
        return filtered.flatMap { p -> p.stickers.mapIndexed { i, s -> CellItem(p, s, i == 0) } }
    }

    private fun currentTabItems(): List<CellItem> {
        return when (currentTab) {
            StickerTab.RECENTS -> resolveRefs(readPrefStrings("recents"))
            StickerTab.FAVORITES -> resolveRefs(readPrefStrings("favorites"))
            StickerTab.PACKS -> allPackItems()
            StickerTab.WHATSAPP -> whatsappItems(sourceWhatsapp)
            StickerTab.WHATSAPP_BUSINESS -> whatsappItems(sourceWhatsappBusiness)
            StickerTab.CREATE, StickerTab.STORE -> emptyList()
        }
    }

    private fun showCenterView(tab: StickerTab) {
        emptyHolder.removeAllViews()
        val title = TextView(context).apply {
            text = if (tab == StickerTab.CREATE) tr("Create a Sticker") else tr("Open the Store")
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(theme.textPrimary)
            setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
        }
        val subtitle = TextView(context).apply {
            text = if (tab == StickerTab.CREATE) tr("Coming soon") else tr("Download sticker packs")
            textSize = 14f
            setTextColor(theme.textSecondary)
            setPadding((16 * d).toInt(), (4 * d).toInt(), (16 * d).toInt(), (4 * d).toInt())
        }
        title.setOnClickListener {
            if (tab == StickerTab.CREATE) {
                Toast.makeText(context, tr("Coming soon"), Toast.LENGTH_SHORT).show()
            } else {
                onOpenStoreRequested?.invoke()
            }
        }
        emptyHolder.addView(title)
        emptyHolder.addView(subtitle)
    }

    private fun updateContent() {
        if (currentTab == StickerTab.CREATE || currentTab == StickerTab.STORE) {
            emptyHolder.visibility = View.VISIBLE
            showCenterView(currentTab)
            contentRecycler.visibility = View.GONE
            chipsScroll.visibility = View.GONE
            currentItems = emptyList()
            cellAdapter.items = currentItems
            cellAdapter.notifyDataSetChanged()
            updateTabHighlight()
            return
        }
        currentItems = currentTabItems()
        cellAdapter.items = currentItems
        cellAdapter.notifyDataSetChanged()
        contentRecycler.visibility = View.VISIBLE
        emptyHolder.visibility = View.GONE
        val showChips = currentTab == StickerTab.PACKS || currentTab == StickerTab.WHATSAPP || currentTab == StickerTab.WHATSAPP_BUSINESS
        chipsScroll.visibility = if (showChips) View.VISIBLE else View.GONE
        indicatorPackId = currentItems.firstOrNull()?.pack?.id
        rebuildChips()
        updateTabHighlight()
    }

    private fun rebuildChips() {
        chipsRow.removeAllViews()
        chipViews.clear()
        val source = when (currentTab) {
            StickerTab.PACKS -> null
            StickerTab.WHATSAPP -> sourceWhatsapp
            StickerTab.WHATSAPP_BUSINESS -> sourceWhatsappBusiness
            else -> return
        }
        addChip(tr("All"), null) { jumpToPack(null) }
        val appPacks = when (source) {
            null -> store.packs().filter { p ->
                p.source.startsWith("store:") || p.source != sourceWhatsapp && p.source != sourceWhatsappBusiness
            }
            else -> store.packs().filter { it.source == source }
        }
        for (p in appPacks) {
            addChip(p.name, p.id) { jumpToPack(p.id) }
        }
        highlightChip(indicatorPackId)
    }

    /** Takes the content to the first sticker of [packId] (null = the very beginning). */
    private fun jumpToPack(packId: String?) {
        val pos = if (packId == null) 0 else cellAdapter.items.indexOfFirst { it.pack.id == packId }
        if (pos < 0) return
        (contentRecycler.layoutManager as? GridLayoutManager)?.scrollToPositionWithOffset(pos, 0)
        indicatorPackId = packId
        highlightChip(packId)
    }

    /** Lights the pack you are inside and keeps its chip in view as the packs go by. */
    private fun highlightChip(packId: String?) {
        for ((id, chip) in chipViews) {
            val on = id == packId
            (chip.getChildAt(0) as? TextView)?.setTextColor(if (on) theme.textPrimary else theme.textSecondary)
            chip.background = if (on) GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 13f * d
                setColor(theme.selectionFill)
            } else null
        }
        val lit = chipViews.firstOrNull { it.first == packId }?.second ?: return
        if (chipsScroll.width <= 0) return
        val x = lit.left - (chipsScroll.width - lit.width) / 2
        chipsScroll.smoothScrollTo(x.coerceAtLeast(0), 0)
    }

    private fun addChip(label: String, packId: String?, onClick: () -> Unit) {
        val chip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (32 * d).toInt()).apply {
                marginEnd = (6 * d).toInt()
            }
            isClickable = true
            setOnClickListener { _ -> onClick() }
        }
        chip.addView(TextView(context).apply {
            text = label
            textSize = 13f
            setTextColor(theme.textSecondary)
        })
        chipsRow.addView(chip)
        chipViews += packId to chip
    }

    // ---- public API ----

    fun refresh() {
        // Re-check WhatsApp app detection; rebuild the icon bar if it changed.
        val newWhatsapp = isAppInstalled("com.whatsapp")
        val newBusiness = isAppInstalled("com.whatsapp.w4b")
        if (newWhatsapp != whatsappInstalled || newBusiness != whatsappBusinessInstalled) {
            whatsappInstalled = newWhatsapp
            whatsappBusinessInstalled = newBusiness
            iconBar.removeAllViews()
            iconBar.addView(backView)
            tabViews.clear()
            addTab(StickerTab.RECENTS, android.R.drawable.ic_menu_recent_history, tr("Recents"))
            addTab(StickerTab.FAVORITES, android.R.drawable.btn_star, tr("Favorites"))
            addTab(StickerTab.PACKS, android.R.drawable.ic_menu_agenda, tr("Packs"))
            if (whatsappInstalled) addTab(StickerTab.WHATSAPP, android.R.drawable.ic_menu_call, tr("WhatsApp"))
            if (whatsappBusinessInstalled) addTab(StickerTab.WHATSAPP_BUSINESS, android.R.drawable.ic_menu_call, tr("WhatsApp Business"))
            addTab(StickerTab.CREATE, android.R.drawable.ic_menu_add, tr("Create"))
            addTab(StickerTab.STORE, android.R.drawable.ic_menu_agenda, tr("Store"))
            if (currentTab == StickerTab.WHATSAPP && !whatsappInstalled) currentTab = StickerTab.RECENTS
            if (currentTab == StickerTab.WHATSAPP_BUSINESS && !whatsappBusinessInstalled) currentTab = StickerTab.RECENTS
        }
        store.reloadIfChanged()
        packs = store.packs()
        if (selectedId != null && store.pack(selectedId) == null) {
            selectedId = packs.firstOrNull()?.id
        }
        favoritesSet = readPrefStrings("favorites").toSet()
        updateContent()
    }

    fun applyTheme(newTheme: ThemeColors) {
        theme = newTheme
        updateTabHighlight()
        highlightChip(indicatorPackId)
        emptyTextView.setTextColor(theme.textSecondary)
        cellAdapter.notifyDataSetChanged()
    }

    fun selectedPackForTest(): StickerPack? = store.pack(selectedId) ?: packs.firstOrNull()

    fun stickerCountForTest(): Int = selectedPackForTest()?.stickers?.size ?: 0

    fun selectPackForTest(packId: String) {
        selectedId = packId
    }
}