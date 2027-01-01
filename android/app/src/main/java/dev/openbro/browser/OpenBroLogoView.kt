package dev.openbro.browser

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.animation.OvershootInterpolator
import androidx.appcompat.widget.AppCompatImageView

class OpenBroLogoView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatImageView(context, attrs, defStyleAttr) {

    init {
        setBackgroundColor(Color.BLACK)
        setImageResource(R.drawable.openbro_logo)
        scaleType = ScaleType.CENTER_CROP
        cameraDistance = 8000f
        isClickable = true
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val halfW = (width / 2f).coerceAtLeast(1f)
        val halfH = (height / 2f).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val dx = ((event.x - halfW) / halfW).coerceIn(-1f, 1f)
                val dy = ((event.y - halfH) / halfH).coerceIn(-1f, 1f)
                animate()
                    .rotationY(dx * 16f)
                    .rotationX(-dy * 16f)
                    .scaleX(1.12f)
                    .scaleY(1.12f)
                    .setDuration(80)
                    .start()
            }
            MotionEvent.ACTION_UP -> {
                performClick()
                animate()
                    .rotationX(0f)
                    .rotationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setInterpolator(OvershootInterpolator())
                    .setDuration(260)
                    .start()
            }
            MotionEvent.ACTION_CANCEL -> {
                animate()
                    .rotationX(0f)
                    .rotationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(200)
                    .start()
            }
        }
        return true
    }
}
