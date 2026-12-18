package com.fawj3.cardreader

import com.fawj3.cardreader.core.Translit
import org.junit.Assert.*
import org.junit.Test

class TranslitTest {
    @Test fun matchesRealCards() {
        assertTrue(Translit.matches("محمد", "MXHMD"))
        assertTrue(Translit.matches("کارزان", "KARZAN"))
        assertTrue(Translit.matches("دنیا", "DNYA"))
        assertTrue(Translit.matches("شیلان", "SHYLAN"))
        assertTrue(Translit.matches("خالد", "XALD"))
        assertTrue(Translit.matches("ژیان", "ZHYAN"))
        assertTrue(Translit.matches("ئاکار", "AKAR"))
        assertTrue(Translit.matches("ئاکار", "XIAKAR"))
    }

    @Test fun rejectsDifferentNames() {
        assertFalse(Translit.matches("کارزان", "MXHMD"))
        assertFalse(Translit.matches("دنیا", "SHYLAN"))
    }

    @Test fun leadingHamzaFix() {
        assertEquals("ئاکار", Translit.fixLeadingHamza("ناکار", "AKAR"))
        assertEquals("نەوزاد", Translit.fixLeadingHamza("نەوزاد", "NWZAD"))
    }

    @Test fun ranksCandidates() {
        assertEquals("کارزان", Translit.bestByMrz(listOf("کاروان", "کارزان", "کارسان"), "KARZAN"))
    }
}
