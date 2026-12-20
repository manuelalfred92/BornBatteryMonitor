package de.bornbattery.app

import de.bornbattery.app.obd.MebDids
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Prueft die Umrechnungen der MEB-DIDs an den Beispielen aus den
 * Community-Listen und an Klartext-Faellen.
 *
 * Die Beweise fuer die Faktoren stehen in den Kommentaren der Tests.
 */
class MebDecodeTest {

    private fun bytes(vararg hex: Int) = hex.map { it.toByte() }.toByteArray()

    @Test
    fun `ladezustand wird durch 2,5 geteilt`() {
        // 0x0078 = 120 -> 48,0 %
        assertEquals(48.0, MebDids.soc(bytes(0x00, 0x78))!!, 0.0001)
        assertEquals(100.0, MebDids.soc(bytes(0x00, 0xFA))!!, 0.0001)
    }

    @Test
    fun `hochspannung wird durch 4 geteilt`() {
        // Mitschnitt 17FE007B 05 62 1E 3B 06 87 AA AA  ->  417,75 V
        assertEquals(417.75, MebDids.hvVoltage(bytes(0x06, 0x87))!!, 0.0001)
    }

    @Test
    fun `zellspannungs-summe wird durch 4096 geteilt`() {
        // 0x00FA0000 = 16.384.000 -> 4000,0 V
        val payload = bytes(0x00, 0xFA, 0x00, 0x00)
        assertEquals(4000.0, MebDids.cellSumVoltage(payload)!!, 0.001)
    }

    @Test
    fun `strom hat seinen nullpunkt bei 150000`() {
        assertEquals(0.0, MebDids.hvCurrent(bytes(0x02, 0x49, 0xF0))!!, 0.0001)
        // 160400 -> (160400 - 150000) / 100 = 104,00 A
        assertEquals(104.0, MebDids.hvCurrent(bytes(0x02, 0x72, 0x90))!!, 0.0001)
        // Richtung umschalten: aus +104 A wird -104 A
        assertEquals(-104.0, MebDids.hvCurrent(bytes(0x02, 0x72, 0x90), invertSign = true)!!, 0.0001)
        // 0x0222A0 = 139936 -> (139936 - 150000) / 100 = -100,64 A (Entladen)
        assertEquals(-100.64, MebDids.hvCurrent(bytes(0x02, 0x22, 0xA0))!!, 0.0001)
    }

    @Test
    fun `zellspannung gilt oberhalb von 0x0F00 als ungueltig`() {
        // 1000 -> 1000 / 1000 + 1 = 2,000 V
        assertEquals(2.0, MebDids.cellVoltage(1000)!!, 0.0001)
        // 3000 -> 4,000 V
        assertEquals(4.0, MebDids.cellVoltage(3000)!!, 0.0001)
        assertNull(MebDids.cellVoltage(0x0F01))
        assertNull(MebDids.cellVoltage(0xFFFF))
    }

    @Test
    fun `zelltemperatur nutzt 0,125 und den abzug von 40`() {
        // 490 * 0,125 - 40 = 21,25 °C
        assertEquals(21.25, MebDids.cellTemp(490)!!, 0.0001)
        assertEquals(-40.0, MebDids.cellTemp(0)!!, 0.0001)
        assertNull(MebDids.cellTemp(0x0FF1))
    }

    @Test
    fun `maximale und minimale zellspannung mit zellnummer`() {
        // 0x4000 = 16384 -> 16384 / 4096 = 4,0 V, Zellnummer im vierten Byte
        val pair = MebDids.maxMinCell(bytes(0x40, 0x00, 0x00, 0x07))!!
        assertEquals(4.0, pair.first, 0.0001)
        assertEquals(7, pair.second)
    }

    @Test
    fun `bms-temperatur durch 64`() {
        // 0x0840 = 2112 -> 33,0 °C
        assertEquals(33.0, MebDids.bmsTemp(bytes(0x08, 0x40))!!, 0.0001)
    }

    @Test
    fun `stromgrenzen durch 5`() {
        assertEquals(150.0, MebDids.currentLimit(bytes(0x02, 0xEE))!!, 0.0001)
    }

    @Test
    fun `kilometerstand der bms steht ab dem dritten nutzdaten-byte`() {
        val payload = bytes(0x00, 0x00, 0x00, 0x0A, 0xD3, 0x7C)
        assertEquals(709_500L, MebDids.odometer(payload))
    }

    @Test
    fun `kilometerstand des cockpits sind 24 bit ab byte 0`() {
        // Mitschnitt 17FE0076 06 62 29 5A 00 22 D1 AA  ->  0x0022D1 = 8913 km
        assertEquals(8913L, MebDids.dashOdometer(bytes(0x00, 0x22, 0xD1, 0xAA)))
    }

    @Test
    fun `kapazitaet nutzt den faktor 50 durch 1000`() {
        // Mitschnitt 62 2A B2 05 91  ->  1425 * 50 / 1000 = 71,25 kWh
        assertEquals(71.25, MebDids.capacityKwh(bytes(0x05, 0x91))!!, 0.0001)
    }

    @Test
    fun `zell-ladezustand mit zellnummer`() {
        // 0x022C = 556 -> 5,56 %, Zellnummer 0x0003
        val pair = MebDids.maxMinCellSoc(bytes(0x02, 0x2C, 0x00, 0x03))!!
        assertEquals(5.56, pair.first, 0.0001)
        assertEquals(3, pair.second)
    }

    @Test
    fun `anzeige-soC naeherung aus dem id3`() {
        // Bei 46 % BMS zeigt das Cockpit 44,6 %
        assertEquals(44.6, MebDids.displayedSoc(46.0), 0.0001)
    }

    @Test
    fun `zustandscode wird lesbar`() {
        assertEquals("Standby", MebDids.stateLabel(0))
        assertEquals("Fahren", MebDids.stateLabel(1))
        assertEquals("Schnellladen (Gleichstrom)", MebDids.stateLabel(6))
        assertEquals("Code 77", MebDids.stateLabel(77))
    }

    @Test
    fun `zelldid-bereich umfasst 108 zellen`() {
        assertEquals(108, MebDids.CELL_COUNT)
        assertEquals(0x1E40, MebDids.CELL_FIRST)
        assertEquals(0x1EAB, MebDids.CELL_LAST)
    }

    @Test
    fun `zaehler der lademengen werden mit den community-faktoren gerechnet`() {
        // 54932 / 549,3164 ist etwa 100,0 Ah; 85831 / 8583,0712 ist etwa 10,0 kWh
        val payload = ByteArray(16)
        writeI32(payload, 0, 54_932)
        writeI32(payload, 4, -109_864)
        writeI32(payload, 8, 85_831)
        writeI32(payload, 12, -171_662)
        val counters = MebDids.counters(payload)
        assertEquals(100.0, counters.chargedAh!!, 0.01)
        assertEquals(-200.0, counters.dischargedAh!!, 0.01)
        assertEquals(10.0, counters.chargedKwh!!, 0.01)
        assertEquals(-20.0, counters.dischargedKwh!!, 0.01)
    }

    private fun writeI32(target: ByteArray, off: Int, value: Int) {
        target[off] = ((value shr 24) and 0xFF).toByte()
        target[off + 1] = ((value shr 16) and 0xFF).toByte()
        target[off + 2] = ((value shr 8) and 0xFF).toByte()
        target[off + 3] = (value and 0xFF).toByte()
    }
}
