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

    @Test fun parsesNumberWords() {
        assertEquals(12850L, VoiceParse.weight("one hundred twenty eight point five"))
        assertEquals(12895L, VoiceParse.weight("one hundred twenty-eight point nine five kilos"))
        assertEquals(12850L, VoiceParse.weight("one hundred and twenty eight and a half"))
        assertEquals(12850L, VoiceParse.weight("مية وتمانية وعشرين ونص"))
        assertEquals(12850L, VoiceParse.weight("مائة وثمانية وعشرون فاصلة خمسة"))
        assertEquals(12800L, VoiceParse.weight("وزني مية تمانية وعشرين كيلو"))
        assertEquals(11300L, VoiceParse.weight("مية وتلتاشر"))
        assertEquals(11300L, VoiceParse.weight("مائة وثلاثة عشر"))
        assertEquals(12825L, VoiceParse.weight("مية تمانية وعشرين وربع"))
        assertEquals(9500L, VoiceParse.weight("ninety five"))
    }
}
