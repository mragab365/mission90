package com.mission90.tracker.data

import com.mission90.tracker.util.VoiceParse
import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceParseTest {
    @Test fun parsesCommonSpokenForms() {
        assertEquals(12850L, VoiceParse.weight("128.5"))
        assertEquals(12850L, VoiceParse.weight("128 point 5"))
        assertEquals(12895L, VoiceParse.weight("my weight is 128.95 kg"))
        assertEquals(12800L, VoiceParse.weight("128"))
        assertEquals(12850L, VoiceParse.weight("١٢٨٫٥"))
        assertEquals(12850L, VoiceParse.weight("128 فاصلة 5"))
        assertEquals(12850L, VoiceParse.weight("128 ونص"))
        assertEquals(12850L, VoiceParse.weight("128,5"))
        assertEquals(null, VoiceParse.weight("hello"))
    }
}
