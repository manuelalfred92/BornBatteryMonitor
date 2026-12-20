package de.bornbattery.app

import de.bornbattery.app.obd.IsoTp
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Prueft die ISO-TP-Logik anhand von Rahmen, so wie sie der Adapter wirklich
 * liefert (inklusive Auffuellbytes AA).
 *
 * Die Beispiele stammen aus den Community-Listeintragen fuer MEB-Fahrzeuge
 * (gsnw.de, meinid.com, OpenVWOC), also aus echten Auto-Mitschnitten.
 */
class IsoTpTest {

    private fun bytes(vararg hex: Int) = hex.map { it.toByte() }.toByteArray()

    private fun frame(line: String) = IsoTp.parse(line)!!

    @Test
    fun `kanalrahmen wird aus der Textzeile erkannt`() {
        val f = frame("17FE007B 05 62 1E 3B 06 87 AA AA")
        assertEquals("17FE007B", f.id)
        assertEquals(8, f.data.size)
        assertEquals(0x05, f.data[0].toInt() and 0xFF)
    }

    @Test
    fun `textzeilen sind keine kanalrahmen`() {
        assertFalse(IsoTp.looksLikeFrame("OK"))
        assertFalse(IsoTp.looksLikeFrame("ATZ"))
        assertFalse(IsoTp.looksLikeFrame("BUS A:"))
        assertFalse(IsoTp.looksLikeFrame("ELM327 v2.2"))
        assertFalse(IsoTp.looksLikeFrame("?"))
        assertFalse(IsoTp.looksLikeFrame(""))
        // ATDP-Ausgabe "00 00 00 00 00": die erste Kennung ist zu kurz
        assertFalse(IsoTp.looksLikeFrame("00 00 00 00 00 00 00 00"))
    }

    @Test
    fun `einzelrahmen gibt die nutzdaten ohne auffuellbytes`() {
        // Spannungswert 0x0687 = 1671 -> 1671 / 4 = 417,75 V
        val payload = IsoTp.Assembler().feed(frame("17FE007B 05 62 1E 3B 06 87 AA AA"))
            ?: error("Einzelrahmen sollte sofort eine Meldung liefern")
        assertArrayEquals(bytes(0x62, 0x1E, 0x3B, 0x06, 0x87), payload)
        val raw = ((payload[3].toInt() and 0xFF) shl 8) or (payload[4].toInt() and 0xFF)
        assertEquals(417.75, raw / 4.0, 0.0001)
    }

    @Test
    fun `mehrere rahmen werden zu einer meldung zusammengefuegt`() {
        // Mehrfachrahmen: 20 Byte = 22 F1 90 (Fahrgestellnummer) + 17 Zeichen
        val assembler = IsoTp.Assembler()

        assertNull(assembler.feed(frame("17FE007B 10 14 22 F1 90 4B 51 32")))
        assertNull(assembler.feed(frame("17FE007B 21 41 42 43 44 31 32 33")))
        val full = assembler.feed(frame("17FE007B 22 34 35 36 37 38 39 30"))

        assertEquals(20, full!!.size)
        val vin = String(full.copyOfRange(3, full.size), Charsets.US_ASCII)
        assertEquals("KQ2ABCD1234567890", vin)
    }

    @Test
    fun `flow-control-rahmen werden uebergangen`() {
        val assembler = IsoTp.Assembler()
        assertNull(assembler.feed(frame("17FE007B 30 00 00 55 55 55 55 55")))
    }

    @Test
    fun `aus der reihenfolge gefallene rahmen starten neu`() {
        val assembler = IsoTp.Assembler()
        assertNull(assembler.feed(frame("17FE007B 10 14 22 F1 90 4B 51 32")))
        // Consecutive Frame mit Folge 5 statt 1: gesammelter Ansatz verwirft
        assertNull(assembler.feed(frame("17FE007B 25 41 42 43 44 31 32 33")))
        // Danach ist der assembler wieder leer
        assertNull(assembler.feed(frame("17FE007B 22 34 35 36 37 38 39 30")))
    }

    @Test
    fun `abfrage-rahmen fuer eine DID sieht aus wie bei den community-skripten`() {
        assertEquals("0322028C55555555", IsoTp.didRequest(0x028C))
        assertEquals("03221E3B55555555", IsoTp.didRequest(0x1E3B))
        assertEquals("03221E4055555555", IsoTp.didRequest(0x1E40))
    }

    @Test
    fun `positive antwort auf service 22 wird erkannt`() {
        assertTrue(IsoTp.isPositiveDidAnswer(bytes(0x62, 0x1E, 0x3B)))
        // Negativantwort: 7F 22 11
        assertFalse(IsoTp.isPositiveDidAnswer(bytes(0x7F, 0x22, 0x11)))
        assertFalse(IsoTp.isPositiveDidAnswer(bytes(0x62, 0x1E)))
    }

    @Test
    fun `session-request als sauberer einzelrahmen ist die zweibyte-meldung 10 03`() {
        // 02 = Einzelrahmen mit Laenge 2, danach die Meldung 10 03.
        val payload = IsoTp.Assembler().feed(frame("00000000 02 10 03 55 55 55 55 55"))
            ?: error("Einzelrahmen sollte sofort eine Meldung liefern")
        assertArrayEquals(bytes(0x10, 0x03), payload)
    }

    @Test
    fun `die community-sessionvariante ist kein sauberer einzelrahmen`() {
        // "1003" wird vom ELM mit 00 auf acht Bytes gefuellt: First Frame mit
        // Laenge 3 und Nutzdaten 00 00 00 - der MEB-Diagnosekern duldet das.
        val payload = IsoTp.Assembler().feed(frame("00000000 10 03 00 00 00 00 00 00"))
            ?: error("First Frame sollte sofort eine Meldung liefern")
        assertArrayEquals(bytes(0x00, 0x00, 0x00), payload)
    }
}
