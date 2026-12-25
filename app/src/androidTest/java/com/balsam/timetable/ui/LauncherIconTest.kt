package com.balsam.timetable.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.balsam.timetable.R
import org.junit.Test
import kotlin.math.hypot

class LauncherIconTest {
    @Test
    fun B留白版有奶油前景与浅绿色课程模块() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val icon = context.getDrawable(R.mipmap.ic_launcher) as AdaptiveIconDrawable
        val bitmap = Bitmap.createBitmap(324, 324, Bitmap.Config.ARGB_8888)
        icon.foreground.setBounds(0, 0, 324, 324)
        icon.foreground.draw(Canvas(bitmap))
        var cream = 0
        var green = 0
        var minX = bitmap.width
        var maxX = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            val p = bitmap.getPixel(x, y)
            if (Color.alpha(p) > 220) {
                minX = minOf(minX, x)
                maxX = maxOf(maxX, x)
                val r = Color.red(p)
                val g = Color.green(p)
                val b = Color.blue(p)
                if (r > 225 && g > 215 && b > 185) cream++
                if (r > 150 && g > r + 12 && g > b + 25) green++
            }
        }
        check(cream > 2500 && green > 250)
        // 72/108 viewport 下仍保持原图约 41% 的图案宽度；避免自动拉满安全区。
        check(maxX - minX in 75..100)
    }

    @Test
    fun 图标轮廓与单色层位于圆形和圆角方形共同安全区内() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        for (id in listOf(R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)) {
            val icon = context.getDrawable(id) as AdaptiveIconDrawable
            val layers = if (Build.VERSION.SDK_INT >= 33) {
                listOf(icon.foreground, checkNotNull(icon.monochrome))
            } else listOf(icon.foreground)
            for (layer in layers) {
                val bitmap = Bitmap.createBitmap(324, 324, Bitmap.Config.ARGB_8888)
                layer.setBounds(0, 0, 324, 324)
                layer.draw(Canvas(bitmap))
                var ink = 0
                for (y in 0 until 324) for (x in 0 until 324) {
                    if (Color.alpha(bitmap.getPixel(x, y)) > 127) {
                        ink++
                        check(hypot(x - 161.5, y - 161.5) <= 100.0) { "超出安全区 ($x, $y)" }
                    }
                }
                check(ink > 1000)
            }
        }
    }
}
