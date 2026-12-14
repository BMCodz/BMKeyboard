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
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.iosclone.keyboard.R
import org.iosclone.keyboard.i18n.tr
import org.iosclone.keyboard.stickers.CustomSticker
import org.iosclone.keyboard.stickers.StickerPack
import org.iosclone.keyboard.stickers.StickerPackStore
import org.iosclone.keyboard.theme.ThemeColors
import java.io.File

/**
 * The keyboard's sticker browser: a horizontal pack selector over a grid of
 * the selected pack's stickers.
 *
 * It reads the same [StickerPackStore] Settings and the Store write, so a pack
 * imported or deleted while the keyboard stays open appears or disappears the
 * next time the panel opens ([refresh] calls `reloadIfChanged`). Thumbnails are
 * decoded off the main thread; tapping a sticker hands it back to the IME,
 * which owns the send path.
 */
class StickerBrowserView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LinearLayout(context, attrs, defStyleAttr) {

    var onStickerSelected: ((StickerPack, CustomSticker) -> Unit)? = null
    var onManageRequested: (() -> Unit)? = null

    private val d = resources.displayMetrics.density
    private val store = StickerPackStore.get(context)
    private val packScroll: android.widget.HorizontalScrollView
    private val packRow: LinearLayout
    private val grid: RecyclerView
    private val manager: GridLayoutManager
    private val adapter = StickerAdapter()
    private val emptyView: LinearLayout
    private val emptyTitle: TextView
    private val emptySubtitle: TextView
    private val manageButton: TextView

    private var packs: List<StickerPack> = emptyList()
    private var selectedId: String? = null
    private var theme: ThemeColors = ThemeColors.Light
    private var cellSize = 0

    init {
        orientation = VERTICAL
        setBackgroundColor(android.graphics.Color.TRANSPARENT)

        packScroll = android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = OVER_SCROLL_NEVER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, (46 * d).toInt())
        }
        packRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * d).toInt(), 0, (8 * d).toInt(), 0)
        }
        packScroll.addView(packRow, android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT,
        ))
        addView(packScroll)

        manager = GridLayoutManager(context, 4, GridLayoutManager.VERTICAL, false)
        grid = RecyclerView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            layoutManager = manager
            setHasFixedSize(true)
            itemAnimator = null
            overScrollMode = OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            setPadding((6 * d).toInt(), (2 * d).toInt(), (6 * d).toInt(), (6 * d).toInt())
            clipToPadding = false
            adapter = this@StickerBrowserView.adapter
        }
        addView(grid)

        emptyView = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.CENTER
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            visibility = GONE
        }
        emptyTitle = TextView(context).apply {
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
        }
        emptySubtitle = TextView(context).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding((24 * d).toInt(), (4 * d).toInt(), (24 * d).toInt(), 0)
        }
        manageButton = TextView(context).apply {
            text = tr("Manage Stickers")
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            val padH = (16 * d).toInt()
            val padV = (8 * d).toInt()
            setPadding(padH, padV, padH, padV)
            setOnClickListener { onManageRequested?.invoke() }
        }
        emptyView.addView(emptyTitle)
        emptyView.addView(emptySubtitle)
        emptyView.addView(manageButton)
        addView(emptyView)

        adapter.onSelected = { pack, sticker -> onStickerSelected?.invoke(pack, sticker) }
        applyTheme(ThemeColors.Light)
        refresh()
    }

    /**
     * Re-reads the store (only when it changed), keeps the selection when its
     * pack still exists, and rebuilds the selector and grid.
     */
    fun refresh() {
        store.reloadIfChanged()
        packs = store.packs()
        if (packs.none { it.id == selectedId }) selectedId = packs.firstOrNull()?.id
        rebuildPackRow()
        showSelectedPack()
    }

    fun applyTheme(theme: ThemeColors) {
        this.theme = theme
        rebuildPackRow()
        adapter.notifyDataSetChanged()
        emptyTitle.setTextColor(theme.textPrimary)
        emptySubtitle.setTextColor(theme.textSecondary)
        manageButton.setTextColor(theme.accentBlue)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val available = w - grid.paddingLeft - grid.paddingRight
        if (available <= 0) return
        val size = available / 4
        if (size != cellSize) {
            cellSize = size
            adapter.setCellSize(size)
        }
    }

    /** Tests: the pack currently shown, or null. */
    fun selectedPackForTest(): StickerPack? = packs.firstOrNull { it.id == selectedId }

    fun stickerCountForTest(): Int = adapter.itemCount

    fun selectPackForTest(packId: String) {
        selectedId = packId
        rebuildPackRow()
        showSelectedPack()
    }

    private fun rebuildPackRow() {
        packRow.removeAllViews()
        packScroll.visibility = if (packs.isEmpty()) GONE else VISIBLE
        for (pack in packs) {
            packRow.addView(packChip(pack))
        }
    }

    private fun packChip(pack: StickerPack): View {
        val selected = pack.id == selectedId
        val chip = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((8 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            layoutParams = LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (36 * d).toInt()).apply {
                marginEnd = (6 * d).toInt()
            }
            background = GradientDrawable().apply {
                cornerRadius = 18f * d
                setColor(if (selected) theme.selectionFill else android.graphics.Color.TRANSPARENT)
            }
            isClickable = true
            setOnClickListener {
                if (selectedId == pack.id) return@setOnClickListener
                selectedId = pack.id
                rebuildPackRow()
                showSelectedPack()
            }
        }
        val cover = ImageView(context).apply {
            layoutParams = LayoutParams((24 * d).toInt(), (24 * d).toInt())
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageResource(R.drawable.ic_sticker)
            setColorFilter(theme.textPrimary)
        }
        val first = pack.stickers.firstOrNull()
        val file = first?.let { store.fileFor(pack.id, it) }
        if (file != null) {
            cover.clearColorFilter()
            val tag = file.path
            cover.tag = tag
            StickerThumbnailLoader.load(file, (24 * d).toInt()) { bitmap ->
                if (cover.tag == tag && bitmap != null) cover.setImageBitmap(bitmap)
            }
        }
        chip.addView(cover)
        chip.addView(TextView(context).apply {
            text = pack.name
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(if (selected) theme.textPrimary else theme.textSecondary)
            setPadding((6 * d).toInt(), 0, 0, 0)
        })
        return chip
    }

    private fun showSelectedPack() {
        val pack = packs.firstOrNull { it.id == selectedId }
        val stickers = pack?.stickers.orEmpty()
        if (pack == null || stickers.isEmpty()) {
            grid.visibility = GONE
            emptyView.visibility = VISIBLE
            if (packs.isEmpty()) {
                emptyTitle.text = tr("No stickers yet")
                emptySubtitle.text = tr("Import a sticker pack or add one from the Store.")
                manageButton.visibility = VISIBLE
            } else {
                emptyTitle.text = tr("This pack is empty")
                emptySubtitle.text = tr("The pack has no sticker this build can show.")
                manageButton.visibility = GONE
            }
            return
        }
        grid.visibility = VISIBLE
        emptyView.visibility = GONE
        adapter.setPack(pack, stickers)
    }

    private inner class StickerAdapter : RecyclerView.Adapter<Holder>() {

        var onSelected: ((StickerPack, CustomSticker) -> Unit)? = null
        private var pack: StickerPack? = null
        private var items: List<CustomSticker> = emptyList()
        private var size = 0

        fun setPack(pack: StickerPack, stickers: List<CustomSticker>) {
            this.pack = pack
            this.items = stickers
            notifyDataSetChanged()
        }

        fun setCellSize(px: Int) {
            if (px == size) return
            size = px
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val iv = ImageView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(1, 1)
                scaleType = ImageView.ScaleType.FIT_CENTER
                val pad = (6 * d).toInt()
                setPadding(pad, pad, pad, pad)
            }
            return Holder(iv)
        }

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val sticker = items[position]
            val pack = pack ?: return
            val px = if (size > 0) size else (64 * d).toInt()
            val lp = holder.image.layoutParams
            if (lp.width != px || lp.height != px) {
                lp.width = px
                lp.height = px
                holder.image.layoutParams = lp
            }
            holder.image.contentDescription = sticker.name.ifBlank { sticker.keywords.firstOrNull() ?: tr("Sticker") }
            val file = store.fileFor(pack.id, sticker)
            if (file == null) {
                holder.image.setImageResource(R.drawable.ic_sticker)
                holder.image.setColorFilter(theme.textSecondary)
                holder.image.setOnClickListener(null)
                return
            }
            holder.image.clearColorFilter()
            holder.image.setImageDrawable(null)
            val tag = file.path
            holder.image.tag = tag
            StickerThumbnailLoader.load(file, px) { bitmap ->
                if (holder.image.tag == tag) {
                    if (bitmap != null) holder.image.setImageBitmap(bitmap)
                    else {
                        holder.image.setImageResource(R.drawable.ic_sticker)
                        holder.image.setColorFilter(theme.textSecondary)
                    }
                }
            }
            holder.image.setOnClickListener { onSelected?.invoke(pack, sticker) }
        }

        override fun getItemCount(): Int = items.size
    }

    class Holder(val image: ImageView) : RecyclerView.ViewHolder(image)
}
