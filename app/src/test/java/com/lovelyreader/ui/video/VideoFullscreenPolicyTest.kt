package com.lovelyreader.ui.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoFullscreenPolicyTest {
    @Test
    fun `web player fullscreen uses immersive landscape presentation`() {
        val behavior = videoFullscreenBehavior()

        assertTrue(behavior.hideSystemBars)
        assertTrue(behavior.preferLandscape)
    }

    @Test fun smallMarginsCanBeFilledWithoutCroppingAWholeSubtitleLine() {
        assertTrue(fillByDefault(1920,1080,1f,1840,1080))
        assertTrue(fillByDefault(1920,1080,1f,2000,1080))
        assertEquals(false,fillByDefault(1920,1080,1f,2400,1080))
        assertEquals(false,fillByDefault(1920,1080,1f,1280,720))
    }

    @Test fun preserveFourByThreePortraitScopeAndUnmeasuredVideoByDefault() {
        assertEquals(false,fillByDefault(800,600,1f,1280,720))
        assertEquals(false,fillByDefault(1080,1920,1f,1280,720))
        assertEquals(false,fillByDefault(2400,1000,1f,1280,720))
        assertEquals(false,fillByDefault(0,0,1f,1280,720))
        assertEquals(false,fillByDefault(1920,1080,Float.NaN,1280,720))
        assertEquals(false,fillByDefault(1920,1080,1f,0,0))
        assertEquals(false,fillByDefault(1440,1080,4f/3f,1280,720))
    }

    @Test fun matchedAspectUsesManualScaleInsteadOfAnIneffectiveFill() {
        assertEquals(1f, screenFillScale(1280,720,1f,1280,720))
        assertEquals(1f, screenFillScale(1440,1080,4f/3f,1280,720))
        assertEquals(null, screenFillScale(0,720,1f,1280,720))
        assertEquals(null, screenFillScale(1280,720,Float.NaN,1280,720))
        assertEquals(null, screenFillScale(1280,720,1f,0,720))
        assertEquals(1.05f, steppedZoom(1f,1f,true))
        assertEquals(1f, steppedZoom(1.05f,1f,false))
    }

    @Test fun manualStepsStopAtTrueFillAndRemainBounded() {
        val fill = screenFillScale(800,600,1f,1280,720)!!
        assertEquals(4f/3f,fill,.0001f)
        assertEquals(1.35f, screenFillScale(2400,1000,1f,1280,720)!!,.0001f)
        assertEquals(fill,steppedZoom(1.3f,fill,true))
        assertEquals(fill,steppedZoom(1.35f,fill,false))
        assertEquals(1.35f,steppedZoom(fill,fill,true))
        assertEquals(1.3f,steppedZoom(fill,fill,false))
        assertEquals(MAX_MANUAL_ZOOM,steppedZoom(MAX_MANUAL_ZOOM,fill,true))
        assertEquals(1f,steppedZoom(1f,fill,false))
    }
}
