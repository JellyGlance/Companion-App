package dev.nerdytech.jellyglance

import dev.nerdytech.jellyglance.ui.components.PlainHttp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlainHttpTest {
    @Test fun plainHttpIsFlagged() {
        assertTrue(PlainHttp.isPlain("http://192.168.1.20:3000"))
        assertTrue(PlainHttp.isPlain("  HTTP://glance.lan "))
    }

    @Test fun httpsAndUnfinishedInputAreNot() {
        assertFalse(PlainHttp.isPlain("https://glance.example.com"))
        assertFalse(PlainHttp.isPlain("https://"))
        assertFalse(PlainHttp.isPlain("glance.lan")) // setup adds https:// to a bare host
        assertFalse(PlainHttp.isPlain(""))
    }
}
