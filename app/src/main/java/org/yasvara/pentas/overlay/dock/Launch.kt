/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.overlay.dock

import android.app.yasvara.Layang
import android.content.ComponentName
import android.graphics.Rect
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.View
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import kotlin.math.roundToInt

/** Computes display-space screen bounds of a Compose node inside an overlay [view]. */
fun screenBoundsOf(view: View, coords: LayoutCoordinates): Rect? {
    if (!coords.isAttached) return null
    val loc = IntArray(2)
    view.getLocationOnScreen(loc)
    val b = coords.boundsInRoot()
    val l = loc[0] + b.left.roundToInt()
    val t = loc[1] + b.top.roundToInt()
    val r = loc[0] + b.right.roundToInt()
    val bot = loc[1] + b.bottom.roundToInt()
    return if (r > l && bot > t) Rect(l, t, r, bot) else null
}

/**
 * Opens [pkg] as a Layang floating window; Layang owns size and position. When [sourceBounds]
 * is provided, the open transition morphs directly out of that icon rect on screen.
 */
fun openInWindow(pkg: String, sourceBounds: Rect? = null) {
    val srcCopy = if (sourceBounds != null && !sourceBounds.isEmpty) Rect(sourceBounds) else null
    Thread {
        val opts = Bundle()
        if (srcCopy != null) {
            opts.putParcelable(Layang.OPT_SOURCE_BOUNDS, srcCopy)
        }
        val result = runCatching {
            Layang.service()?.openApp(ComponentName(pkg, ""), Process.myUserHandle().identifier, opts)
        }.getOrNull() ?: Layang.RESULT_FAILED
        if (result != Layang.RESULT_OK) Log.w("Pentas", "Layang refused $pkg: $result")
    }.start()
}
