package com.mn.kurdcast

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every custom view used in a layout XML needs the (Context, AttributeSet) constructor, or the screen fails to open. */
class LayoutViewsTest {
    @Test fun customViewsInflatable() {
        val dir = listOf(File("src/main/res/layout"), File("app/src/main/res/layout")).first { it.isDirectory }
        val names = dir.listFiles()!!.flatMap { f -> Regex("<(com\\.mn\\.kurdcast\\.[\\w.]+)").findAll(f.readText()).map { it.groupValues[1] }.toList() }.toSet()
        assertTrue(names.isNotEmpty())
        for (n in names) {
            val c = Class.forName(n)
            val ok = c.constructors.any { k -> k.parameterTypes.map { it.name } == listOf("android.content.Context", "android.util.AttributeSet") }
            assertTrue("$n has no (Context, AttributeSet) constructor", ok)
        }
    }
}
