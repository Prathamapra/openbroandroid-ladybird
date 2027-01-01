package dev.openbro.ladybird

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.abs

/**
 * Android SurfaceView backed by a native ANativeWindow frame sink rendered
 * from upstream Ladybird's LibWeb/LibGfx pipeline.
 */
class LadybirdSurfaceView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : SurfaceView(context, attrs, defStyleAttr), SurfaceHolder.Callback2 {

    private var lastScrollX = 0f
    private var lastScrollY = 0f
    private var isDragging = false

    init {
        setBackgroundColor(Color.BLACK)
        holder.addCallback(this)
        isFocusable = true
        isFocusableInTouchMode = true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        val frame = holder.surfaceFrame
        val dpr = resources.displayMetrics.density
        LadybirdBridge.nativeAttachSurface(
            surface = holder.surface,
            width = frame.width().coerceAtLeast(1),
            height = frame.height().coerceAtLeast(1),
            dpr = dpr,
        )
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val dpr = resources.displayMetrics.density
        LadybirdBridge.nativeResizeViewport(
            width = width.coerceAtLeast(1),
            height = height.coerceAtLeast(1),
            dpr = dpr,
        )
    }

    override fun surfaceRedrawNeeded(holder: SurfaceHolder) {
        val frame = holder.surfaceFrame
        val dpr = resources.displayMetrics.density
        LadybirdBridge.nativeResizeViewport(
            width = frame.width().coerceAtLeast(1),
            height = frame.height().coerceAtLeast(1),
            dpr = dpr,
        )
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        LadybirdBridge.nativeDetachSurface()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val idx = event.actionIndex
        val pointerId = event.getPointerId(idx)
        val x = event.getX(idx)
        val y = event.getY(idx)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestFocus()
                lastScrollX = x
                lastScrollY = y
                isDragging = false
                LadybirdBridge.nativeDispatchPointerEvent(event.actionMasked, x, y, pointerId)
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = lastScrollX - x
                val dy = lastScrollY - y
                if (isDragging || abs(dx) > 6f || abs(dy) > 6f) {
                    isDragging = true
                    LadybirdBridge.nativeDispatchScrollEvent(x, y, dx, dy)
                    lastScrollX = x
                    lastScrollY = y
                } else {
                    LadybirdBridge.nativeDispatchPointerEvent(event.actionMasked, x, y, pointerId)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) {
                    LadybirdBridge.nativeDispatchPointerEvent(event.actionMasked, x, y, pointerId)
                }
                isDragging = false
            }
            else -> {
                LadybirdBridge.nativeDispatchPointerEvent(event.actionMasked, x, y, pointerId)
            }
        }
        return true
    }
}
