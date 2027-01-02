package dev.clydevibe.obd

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Data-only proposals. No image writer, checksum algorithm or vehicle transport is provided. */
internal object CalibrationEditPlan {
    data class Cell(val row: Int, val column: Int, val before: Long, val after: Long)
    data class Plan(val sha256: String, val size: Long, val spec: CalibrationRawTable.Spec, val cells: List<Cell>)

    fun range(encoding: CalibrationRawTable.Encoding): LongRange = when (encoding) {
        CalibrationRawTable.Encoding.U8 -> 0L..255L
        CalibrationRawTable.Encoding.I8 -> -128L..127L
        CalibrationRawTable.Encoding.U16_LE, CalibrationRawTable.Encoding.U16_BE -> 0L..65535L
        CalibrationRawTable.Encoding.I16_LE, CalibrationRawTable.Encoding.I16_BE -> -32768L..32767L
        CalibrationRawTable.Encoding.U32_LE, CalibrationRawTable.Encoding.U32_BE -> 0L..4294967295L
        CalibrationRawTable.Encoding.I32_LE, CalibrationRawTable.Encoding.I32_BE -> -2147483648L..2147483647L
    }

    fun value(text: String, encoding: CalibrationRawTable.Encoding): Long? {
        val raw = text.trim()
        if (!raw.matches(Regex("-?(0|[1-9][0-9]{0,9})"))) return null
        return raw.toLongOrNull()?.takeIf { it in range(encoding) }
    }

    fun create(table: CalibrationRawTable.Table, size: Long): Plan {
        require(table.sha256.matches(Regex("[a-f0-9]{64}")) && size > 0)
        require(validTable(table) && fits(table.spec, size))
        return Plan(table.sha256, size, table.spec, emptyList())
    }

    private fun fits(spec: CalibrationRawTable.Spec, size: Long): Boolean =
        size in 1..(128L * 1024 * 1024) && spec.offset >= 0 &&
            spec.offset <= size - spec.rows.toLong() * spec.columns * spec.encoding.bytes

    private fun validTable(table: CalibrationRawTable.Table): Boolean {
        val spec = table.spec
        return spec.offset >= 0 && spec.rows in 1..32 && spec.columns in 1..16 &&
            table.values.size == spec.rows && table.values.all { row ->
                row.size == spec.columns && row.all { it in range(spec.encoding) }
            }
    }

    fun add(plan: Plan, table: CalibrationRawTable.Table, row: Int, column: Int, text: String): Plan? {
        if (!matches(plan, table) || row !in 0 until plan.spec.rows || column !in 0 until plan.spec.columns ||
            plan.cells.size >= plan.spec.rows * plan.spec.columns ||
            plan.cells.any { it.row == row && it.column == column }) return null
        val after = value(text, plan.spec.encoding) ?: return null
        val before = table.values[row][column]
        if (before == after) return null
        return plan.copy(cells = plan.cells + Cell(row, column, before, after))
    }

    fun matches(plan: Plan, table: CalibrationRawTable.Table): Boolean =
        validTable(table) && plan.sha256 == table.sha256 && plan.spec == table.spec &&
            plan.cells.all { it.row in 0 until table.spec.rows && it.column in 0 until table.spec.columns &&
                table.values[it.row][it.column] == it.before && it.after in range(table.spec.encoding) && it.before != it.after } &&
            plan.cells.map { it.row to it.column }.distinct().size == plan.cells.size

    private fun bytes(value: Long, encoding: CalibrationRawTable.Encoding): String {
        require(value in range(encoding))
        val buffer = ByteBuffer.allocate(encoding.bytes)
            .order(if (encoding.name.endsWith("_LE")) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN)
        when (encoding.bytes) {
            1 -> buffer.put(value.toByte())
            2 -> buffer.putShort(value.toShort())
            4 -> buffer.putInt(value.toInt())
        }
        return buffer.array().joinToString(" ") { "%02X".format(it.toInt() and 255) }
    }

    /** Caller must inspect the file again and check its size before presenting or exporting. */
    fun report(plan: Plan, table: CalibrationRawTable.Table, size: Long): String {
        require(size == plan.size && fits(plan.spec, size) && matches(plan, table) && plan.cells.isNotEmpty())
        val spec = plan.spec
        return buildString {
            appendLine("PROPOSED RAW TABLE EDITS · DATA ONLY")
            appendLine("Image SHA-256: ${plan.sha256}")
            appendLine("Image size: ${plan.size} bytes")
            appendLine("File offset: 0x${spec.offset.toString(16).uppercase()} · ${spec.rows} × ${spec.columns} · ${spec.encoding.title}")
            appendLine("Coordinates are one-based. Offsets are file offsets.")
            plan.cells.sortedWith(compareBy<Cell> { it.row }.thenBy { it.column }).forEach { cell ->
                val offset = spec.offset + (cell.row.toLong() * spec.columns + cell.column) * spec.encoding.bytes
                appendLine("R${cell.row + 1} C${cell.column + 1} · 0x${offset.toString(16).uppercase()} · " +
                    "${cell.before} [${bytes(cell.before, spec.encoding)}] → ${cell.after} [${bytes(cell.after, spec.encoding)}]")
            }
            append("Proposal only. No image was modified. No ECU flashing, map validation, checksum verification or correction was performed. These values have no verified physical units or safety limits.")
        }
    }
}
