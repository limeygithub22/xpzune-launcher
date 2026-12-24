package com.xpzune.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import androidx.core.content.ContextCompat

object ZuneAssetLoader {
    private const val ORANGE = 0xFFE86A17.toInt()
    private const val MATTE_BLACK = 0xFF1A1A1A.toInt()
    private const val CHARCOAL = 0xFF1E1E1E.toInt()
    private const val TITLE_BAR = 0xFF343434.toInt()
    private const val INACTIVE_TITLE = 0xFF747474.toInt()

    fun loadBitmap(context: Context, name: String): BitmapDrawable? {
        val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (resId == 0) return null
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val bmp = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return null
        val d = BitmapDrawable(context.resources, bmp)
        d.isFilterBitmap = false
        return d
    }

    private fun sliceSheet(context: Context, name: String, rows: Int, cols: Int = 1): List<BitmapDrawable> {
        val bmp = loadBitmap(context, name)?.bitmap ?: return emptyList()
        val out = mutableListOf<BitmapDrawable>()
        val cellW = bmp.width / cols
        val cellH = bmp.height / rows
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val b = Bitmap.createBitmap(bmp, c * cellW, r * cellH, cellW, cellH)
                val d = BitmapDrawable(context.resources, b)
                d.isFilterBitmap = false
                out.add(d)
            }
        }
        return out
    }

    fun startButtonStates(context: Context): StateListDrawable {
        val sld = StateListDrawable()
        // btn_start_normal is a 3-row vertical sprite sheet (normal/hot/pressed).
        val bands = sliceSheet(context, "btn_start_normal", 3, 1)
        val normal = bands.getOrElse(0) { loadBitmap(context, "btn_start_normal") }
        val hover = bands.getOrElse(1) { bands.getOrElse(0) { loadBitmap(context, "btn_start_normal") } }
        val pressed = bands.getOrElse(2) { bands.getOrElse(1) { loadBitmap(context, "btn_start_normal") } }
        if (pressed != null) sld.addState(intArrayOf(android.R.attr.state_pressed), pressed)
        if (hover != null) sld.addState(intArrayOf(android.R.attr.state_hovered), hover)
        if (normal != null) sld.addState(intArrayOf(), normal)
        if (normal == null) {
            val fallback = ContextCompat.getDrawable(context, R.drawable.zune_start_fallback)
            if (fallback != null) sld.addState(intArrayOf(), fallback)
        }
        return sld
    }

    fun closeButtonStates(context: Context): StateListDrawable {
        val sld = StateListDrawable()
        // btn_close_normal is an 8-row vertical sprite sheet; use rows 0 (normal), 1 (hot), 4 (pressed).
        val bands = sliceSheet(context, "btn_close_normal", 8, 1)
        val normal = bands.getOrElse(0) { loadBitmap(context, "btn_close_normal") }
        val hover = bands.getOrElse(1) { normal }
        val pressed = bands.getOrElse(4) { hover ?: normal }
        if (pressed != null) sld.addState(intArrayOf(android.R.attr.state_pressed), pressed)
        if (hover != null) sld.addState(intArrayOf(android.R.attr.state_hovered), hover)
        if (normal != null) sld.addState(intArrayOf(), normal)
        return sld
    }

    fun fallbackColor(color: Int): Int = color

    fun matteBlack() = MATTE_BLACK
    fun charcoal() = CHARCOAL
    fun zuneOrange() = ORANGE
    fun titleBar() = TITLE_BAR
    fun inactiveTitle() = INACTIVE_TITLE
}
