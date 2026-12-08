package com.mn.ipcamviewer

import com.mn.ipcamviewer.ai.Box
import com.mn.ipcamviewer.ai.Colors
import com.mn.ipcamviewer.ai.Kind
import com.mn.ipcamviewer.ai.PlateCloud
import com.mn.ipcamviewer.ai.Plates
import com.mn.ipcamviewer.ai.Tracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiTest {
    @Test fun plateFromOcrLines() {
        // Iraqi / Kurdistan style plates, with noise from the car (brand, dealer sticker)
        assertEquals("21 B 34567", Plates.best(listOf("TOYOTA", "21 B 34567", "ERBIL")))
        assertEquals("12345 A", Plates.best(listOf("IRAQ", "12345 A")))
        assertEquals("123456", Plates.best(listOf("اربيل", "١٢٣٤٥٦")))  // Arabic-Indic digits
        assertEquals("54321", Plates.best(listOf("KURDISTAN", "54321")))
        assertNull(Plates.best(listOf("TOYOTA", "LAND CRUISER", "V8")))
        assertNull(Plates.best(listOf("12")))
        assertEquals("21B34567", Plates.key("21 B 34567"))
    }

    @Test fun twoRowPlate() {
        assertEquals("22 A 1234", Plates.best(listOf("22 A", "1234")))
    }

    @Test fun colours() {
        assertEquals("white", Colors.name(240, 240, 238))
        assertEquals("black", Colors.name(20, 22, 25))
        assertEquals("red", Colors.name(200, 20, 30))
        assertEquals("blue", Colors.name(20, 60, 190))
        assertEquals("silver", Colors.name(170, 172, 175))
        assertEquals("yellow", Colors.name(230, 210, 30))
        // a white car with some dark window / tyre pixels is still white
        val px = IntArray(100) { if (it < 30) 0x101010 else 0xEEEEEE }
        assertEquals("white", Colors.dominant(px))
        assertEquals("black", Colors.dominant(IntArray(100) { if (it < 80) 0x101010 else 0xEEEEEE }))
    }

    @Test fun trackerLogsEachObjectOnce() {
        val t = Tracker(forgetPersonMs = 5000, forgetVehicleMs = 60_000)
        val car = Kind.VEHICLE to ("car" to Box(0.1f, 0.5f, 0.4f, 0.8f))
        val person = Kind.PERSON to ("person" to Box(0.6f, 0.2f, 0.7f, 0.7f))
        assertEquals(listOf(true, true), t.update(listOf(car, person), 0).map { it.second })
        // the car moved a little, the person walked: same objects, nothing new
        val car2 = Kind.VEHICLE to ("car" to Box(0.12f, 0.5f, 0.42f, 0.8f))
        val person2 = Kind.PERSON to ("person" to Box(0.63f, 0.2f, 0.73f, 0.7f))
        assertTrue(t.update(listOf(car2, person2), 1000).none { it.second })
        // the parked car is missed for a few seconds (detector flicker): still the same car
        assertFalse(t.update(listOf(car2), 30_000).single().second)
        // the person comes back after a long time: a new event
        assertTrue(t.update(listOf(person2), 40_000).single().second)
        // a second car elsewhere is new
        val other = Kind.VEHICLE to ("car" to Box(0.5f, 0.5f, 0.9f, 0.9f))
        assertTrue(t.update(listOf(car2, other), 41_000).first { it.first.box == other.second.second }.second)
    }

    @Test fun plateRecognizerAnswer() {
        val json = """{"processing_time":120,"results":[
            {"box":{"xmin":1,"ymin":2,"xmax":3,"ymax":4},"plate":"21b34567","score":0.91,"region":{"code":"iq","score":0.8},
             "vehicle":{"type":"Sedan","score":0.9},
             "model_make":[{"make":"Toyota","model":"Camry","score":0.7}],
             "color":[{"color":"white","score":0.8}]},
            {"plate":"999","score":0.3}]}"""
        val r = PlateCloud.parse(json)!!
        assertEquals("21B34567", r.plate)
        assertEquals("Toyota", r.make); assertEquals("Camry", r.model); assertEquals("white", r.color); assertEquals("Sedan", r.type)
        assertNull(PlateCloud.parse("""{"results":[]}"""))
    }
}
