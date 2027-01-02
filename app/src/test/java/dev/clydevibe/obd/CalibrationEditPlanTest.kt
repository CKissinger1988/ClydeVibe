package dev.clydevibe.obd

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CalibrationEditPlanTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun integersMustMatchTheExactEncoding() {
        fun value(text: String, encoding: CalibrationRawTable.Encoding) = CalibrationEditPlan.value(text, encoding)
        val u8 = CalibrationRawTable.Encoding.U8
        val i8 = CalibrationRawTable.Encoding.I8
        val u32 = CalibrationRawTable.Encoding.U32_LE
        val i32 = CalibrationRawTable.Encoding.I32_BE
        assertEquals(255L, value("255", u8))
        assertNull(value("256", u8))
        assertNull(value("-1", u8))
        assertEquals(-128L, value("-128", i8))
        assertNull(value("-129", i8))
        assertEquals(4294967295L, value("4294967295", u32))
        assertNull(value("4294967296", u32))
        assertEquals(-2147483648L, value("-2147483648", i32))
        assertNull(value("2147483648", i32))
        listOf("1.5", "1e2", "0xff", "+1", "01", "", "99999999999999999999").forEach {
            assertNull(value(it, u8))
        }
    }

    @Test fun reviewBindsDigestLayoutSizeAndOriginalValuesWithoutWriting() {
        val file = temp.newFile("image.bin")
        val original = byteArrayOf(0, 0x12, 0x34, 0x56, 0x78)
        file.writeBytes(original)
        val hash = CalibrationFileAnalyzer.inspect(file).sha256
        val spec = CalibrationRawTable.Spec(1, 1, 2, CalibrationRawTable.Encoding.U16_BE)
        val table = CalibrationRawTable.inspect(file, hash, spec)
        val plan = CalibrationEditPlan.create(table, file.length())
        val edited = CalibrationEditPlan.add(plan, table, 0, 1, "65535")!!
        assertNull(CalibrationEditPlan.add(edited, table, 0, 1, "1"))
        assertNull(CalibrationEditPlan.add(plan, table, 0, 0, "4660"))
        assertNull(CalibrationEditPlan.add(plan, table, 1, 0, "1"))
        val report = CalibrationEditPlan.report(edited, table, file.length())
        assertTrue(report.contains("R1 C2 · 0x3 · 22136 [56 78] → 65535 [FF FF]"))
        assertTrue(report.contains(hash))
        assertTrue(report.contains("No image was modified"))
        assertArrayEquals(original, file.readBytes())
        assertThrows(IllegalArgumentException::class.java) { CalibrationEditPlan.report(edited, table, 4) }
        assertThrows(IllegalArgumentException::class.java) {
            CalibrationEditPlan.report(edited, table.copy(sha256 = "a".repeat(64)), file.length())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CalibrationEditPlan.report(edited, table.copy(spec = spec.copy(offset = 0)), file.length())
        }
        assertThrows(IllegalArgumentException::class.java) {
            CalibrationEditPlan.report(edited.copy(cells = listOf(edited.cells.single().copy(before = 1))), table, file.length())
        }
        file.writeBytes(byteArrayOf(1, 0x12, 0x34, 0x56, 0x78))
        assertThrows(IllegalArgumentException::class.java) { CalibrationRawTable.inspect(file, hash, spec) }
    }

    @Test fun littleEndianSignedProposalShowsExactBytes() {
        val file = temp.newFile("signed.bin").apply { writeBytes(byteArrayOf(1, 0)) }
        val hash = CalibrationFileAnalyzer.inspect(file).sha256
        val table = CalibrationRawTable.inspect(file, hash, CalibrationRawTable.Spec(0, 1, 1, CalibrationRawTable.Encoding.I16_LE))
        val plan = CalibrationEditPlan.add(CalibrationEditPlan.create(table, 2), table, 0, 0, "-2")!!
        assertTrue(CalibrationEditPlan.report(plan, table, 2).contains("1 [01 00] → -2 [FE FF]"))
    }
}
