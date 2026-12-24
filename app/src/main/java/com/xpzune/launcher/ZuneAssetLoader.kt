package com.xpzune.launcher

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import android.view.View
import androidx.core.content.ContextCompat

object ZuneAssetLoader {
    private const val ORANGE = 0xFFE86A17.toInt()
    private const val MATTE_BLACK = 0xFF111111.toInt()
    private const val CHARCOAL = 0xFF1E1E1E.toInt()

    fun loadBitmap(context: Context, name: String): BitmapDrawable? {
        val resId = context.resources.getIdentifier(name, "drawable", context.packageName)
        if (resId == 0) return null
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val bmp = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return null
        val d = BitmapDrawable(context.resources, bmp)
        d.isFilterBitmap = false
        return d
    }

    fun startButtonStates(context: Context): StateListDrawable {
        val sld = StateListDrawable()
        // Try slicing a vertical sprite sheet if present
        val sprite = loadBitmap(context, "btn_start_sprite")
        var normal: BitmapDrawable?
        var hover: BitmapDrawable?
        var pressed: BitmapDrawable?
        if (sprite != null) {
            val bmp = sprite.bitmap
            val h = bmp.height / 3
            val w = bmp.width
            normal = BitmapDrawable(context.resources, android.graphics.Bitmap.createBitmap(bmp, 0, 0, w, h))
            hover = BitmapDrawable(context.resources, android.graphics.Bitmap.createBitmap(bmp, 0, h, w, h))
            pressed = BitmapDrawable(context.resources, android.graphics.Bitmap.createBitmap(bmp, 0, 2 * h, w, h))
            normal.isFilterBitmap = false; hover.isFilterBitmap = false; pressed.isFilterBitmap = false
        } else {
            pressed = loadBitmap(context, "btn_start_pressed")
            normal = loadBitmap(context, "btn_start_normal")
            hover = pressed ?: normal
        }
        if (pressed != null) sld.addState(intArrayOf(android.R.attr.state_pressed), pressed)
        if (hover != null) sld.addState(intArrayOf(android.R.attr.state_hovered), hover)
        if (normal != null) sld.addState(intArrayOf(), normal)
        if (normal == null) {
            val fallback = ContextCompat.getDrawable(context, R.drawable.zune_start_fallback)
            if (fallback != null) sld.addState(intArrayOf(), fallback)
        }
        return sld
    }

    fun fallbackColor(color: Int): Int = color

    fun applyDesktopLabel() {
        // Helper for callers: set shadow via code if needed
    }

    fun matteBlack() = MATTE_BLACK
    fun charcoal() = CHARCOAL
    fun zuneOrange() = ORANGE
}
