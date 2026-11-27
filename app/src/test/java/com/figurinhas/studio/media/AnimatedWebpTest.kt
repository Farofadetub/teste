package com.figurinhas.studio.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AnimatedWebpTest {
    private fun res(name: String) = javaClass.classLoader!!.getResourceAsStream(name)!!.readBytes()

    @Test
    fun muxProducesValidAnimatedWebp() {
        val frames = (0..4).map { AnimatedWebp.extractFrame(res("f$it.webp")) }
        assertTrue(frames[0].hasAlpha)
        val out = AnimatedWebp.mux(frames, 512, 512, 100)
        assertEquals("RIFF", String(out, 0, 4))
        assertEquals(out.size - 8, (out[4].toInt() and 0xFF) or ((out[5].toInt() and 0xFF) shl 8) or
            ((out[6].toInt() and 0xFF) shl 16) or ((out[7].toInt() and 0xFF) shl 24))
        System.getProperty("webpOut")?.let { File(it).writeBytes(out) }
    }
}
