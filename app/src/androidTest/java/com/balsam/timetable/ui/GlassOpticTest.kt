package com.balsam.timetable.ui

import android.os.Build
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertNotNull
import org.junit.Test

class GlassOpticTest {
    @Test fun gpuRoundedLensBuildsForCapsuleAndMenu() {
        if (Build.VERSION.SDK_INT < 33) return
        val optic = RoundedGlassLens(34f, 28f, 18f, 11f)
        assertNotNull(optic.effect(Size(360f, 72f)))
        assertNotNull(optic.effect(Size(264f, 362f)))
    }
}
