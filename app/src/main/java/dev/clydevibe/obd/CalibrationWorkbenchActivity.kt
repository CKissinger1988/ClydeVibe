package dev.clydevibe.obd

import android.app.Activity
import dev.clydevibe.voice.WorkbenchWakeNavigation
import android.app.AlertDialog
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors

/**
 * Read-only calibration image inspector. It never writes a binary to an ECU
 * and does not guess map definitions or checksum algorithms.
 */
class CalibrationWorkbenchActivity : Activity() {
    private val workbenchWake = WorkbenchWakeNavigation(this)
    private data class SelectedFile(val file: File, val displayName: String, val info: CalibrationFileAnalyzer.FileInfo)

    private val worker = Executors.newSingleThreadExecutor()
    private var original: SelectedFile? = null
    private var modified: SelectedFile? = null
    private lateinit var status: TextView
    private lateinit var details: TextView
    private lateinit var compareButton: Button
    private lateinit var reportButton: Button
    private lateinit var tableButton: Button
    private var pickingSlot = "original"

    override fun onResume() { super.onResume(); workbenchWake.resume() }

    override fun onPause() { workbenchWake.pause(); super.onPause() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = 0xFF10151D.toInt()
        window.navigationBarColor = 0xFF10151D.toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(16))
            setBackgroundColor(0xFF0B0F14.toInt())
        }
        root.addView(TextView(this).apply {
            text = "CALIBRATION FILE WORKBENCH"
            textSize = 12f
            letterSpacing = .08f
            setTextColor(0xFF83CFFF.toInt())
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Inspect and compare ECU/TCU calibration images or propose raw table edits as a data-only report. Images are never modified here."
            textSize = 13f
            setTextColor(0xFF9BAABD.toInt())
            setPadding(0, dp(8), 0, dp(12))
        })
        status = TextView(this).apply {
            text = "Load an original image and an optional modified image."
            textSize = 13f
            setTextColor(0xFFFFC66D.toInt())
            setPadding(dp(10), dp(10), dp(10), dp(10))
            setBackgroundColor(0xFF18222E.toInt())
        }
        root.addView(status)
        root.addView(button("Load original calibration…") { chooseFile("original") })
        root.addView(button("Load modified calibration…") { chooseFile("modified") })
        compareButton = button("Compare images") { compareImages() }.apply { isEnabled = false }
        root.addView(compareButton)
        tableButton = button("Inspect raw numeric table…") { selectTableFile() }.apply { isEnabled = false }
        root.addView(tableButton)
        reportButton = button("Export inspection report…") { exportReport() }.apply { isEnabled = false }
        root.addView(reportButton)
        details = TextView(this).apply {
            text = "File metadata, hashes, headers, and comparison results will appear here."
            textSize = 12f
            setTextColor(0xFFE1E8F0.toInt())
            setPadding(dp(12), dp(14), dp(12), dp(14))
            setBackgroundColor(0xFF111A24.toInt())
        }
        val scroll = ScrollView(this)
        scroll.addView(details)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(TextView(this).apply {
            text = "SAFETY: No ECU/TCU writes, flashing, checksum correction, immobilizer changes, emissions defeat, or safety-system changes are performed here. Vehicle programming requires a validated vehicle/ECU profile, compatible interface, trusted definitions, verified backup, stable power, and a recovery path."
            textSize = 11f
            setTextColor(0xFFFFC66D.toInt())
            setPadding(dp(4), dp(10), dp(4), dp(4))
        })
        setContentView(root)
    }

    private fun chooseFile(slot: String) {
        pickingSlot = slot
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, if (slot == "original") 201 else 202)
    }

    @Deprecated("Uses Storage Access Framework document picker")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val slot = if (requestCode == 201) "original" else if (requestCode == 202) "modified" else return
        importFile(data.data!!, slot)
    }

    private fun importFile(uri: Uri, slot: String) {
        status.text = "Importing $slot calibration image…"
        worker.execute {
            try {
                val displayName = queryDisplayName(uri) ?: "$slot-image.bin"
                val directory = File(filesDir, "calibration").apply { mkdirs() }
                val target = File(directory, "$slot-image.bin")
                val temporary = File(directory, "$slot-image.importing")
                val input = contentResolver.openInputStream(uri) ?: error("The selected document could not be opened")
                var total = 0L
                input.use { source ->
                    FileOutputStream(temporary).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val count = source.read(buffer)
                            if (count < 0) break
                            total += count
                            require(total <= MAX_FILE_BYTES) { "Calibration image exceeds the 128 MB inspection limit" }
                            output.write(buffer, 0, count)
                        }
                    }
                }
                Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                val info = CalibrationFileAnalyzer.inspect(target)
                val selected = SelectedFile(target, displayName, info)
                runOnUiThread {
                    if (slot == "original") original = selected else modified = selected
                    status.text = "$displayName imported · ${info.sizeBytes} bytes"
                    renderFileDetails()
                    compareButton.isEnabled = original != null && modified != null
                    reportButton.isEnabled = true
                    tableButton.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Import failed: ${e.message ?: e.javaClass.simpleName}" }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) cursor.getString(0) else null
        } finally {
            cursor?.close()
        }
    }

    private fun renderFileDetails() {
        val parts = mutableListOf<String>()
        original?.let { parts += formatFile("ORIGINAL", it) }
        modified?.let { parts += formatFile("MODIFIED", it) }
        details.text = parts.joinToString("\n\n") + "\n\nLoad both files to compare their contents."
    }

    private fun formatFile(label: String, selected: SelectedFile): String = buildString {
        appendLine("$label")
        appendLine("Name: ${selected.displayName}")
        appendLine("Size: ${selected.info.sizeBytes} bytes")
        appendLine("SHA-256: ${selected.info.sha256}")
        appendLine("First bytes: ${selected.info.headerHex.ifBlank { "(empty)" }}")
        appendLine("ASCII preview: ${selected.info.printableHeader}")
        selected.info.firmwareRecord?.let { record ->
            appendLine("Container format: ${record.format}")
            appendLine("Record validation: ${if (record.valid) "VALID" else "INVALID"}")
            appendLine("Records: ${record.recordCount} · data bytes: ${record.dataBytes} · segments: ${record.segmentCount}")
            val range = if (record.startAddress != null && record.endAddress != null) {
                "0x${record.startAddress.toString(16).uppercase()}–0x${record.endAddress.toString(16).uppercase()}"
            } else "(no data records)"
            appendLine("Address range: $range")
            record.entryPoint?.let { appendLine("Entry point: 0x${it.toString(16).uppercase()}") }
            if (record.overlapBytes > 0) appendLine("Overlapping data: ${record.overlapBytes} bytes")
            record.error?.let { appendLine("Parser warning: $it") }
        }
    }

    private fun selectTableFile() {
        val files = listOfNotNull(original?.let { "Original" to it }, modified?.let { "Modified" to it })
        val a = original
        val b = modified
        val canCompare = a != null && b != null && a.info.firmwareRecord == null && b.info.firmwareRecord == null
        val labels = files.map { "${it.first} · ${it.second.displayName}" } +
            if (canCompare) listOf("Compare both using the same raw layout") else emptyList()
        AlertDialog.Builder(this).setTitle("Select imported image")
            .setItems(labels.toTypedArray()) { _, index ->
                if (index == files.size && canCompare && a != null && b != null) configureRawTable(a, b)
                else files.getOrNull(index)?.second?.let { configureRawTable(it) }
            }.setNegativeButton("Cancel", null).show()
    }

    private fun configureRawTable(selected: SelectedFile, comparison: SelectedFile? = null, initial: CalibrationRawTable.Spec? = null) {
        if (selected.info.firmwareRecord != null || comparison?.info?.firmwareRecord != null) {
            status.text = "Raw numeric tables require a binary image, not an Intel HEX or S-record container."
            return
        }
        val options = CalibrationRawTable.Encoding.entries
        fun field(hintText: String, initial: String) = EditText(this).apply {
            hint = hintText
            setSingleLine(true)
            setText(initial)
            filters = arrayOf(android.text.InputFilter.LengthFilter(20))
        }
        val offset = field("File byte offset (decimal or 0x…)", initial?.offset?.toString().orEmpty())
        val rows = field("Rows (1–32)", initial?.rows?.toString() ?: "4")
        val columns = field("Columns (1–16)", initial?.columns?.toString() ?: "4")
        val encoding = Spinner(this).apply {
            adapter = ArrayAdapter(this@CalibrationWorkbenchActivity, android.R.layout.simple_spinner_dropdown_item,
                options.map { it.title })
            if (initial != null) setSelection(options.indexOf(initial.encoding))
        }
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), 0, dp(14), 0)
            addView(offset); addView(rows); addView(columns); addView(encoding)
        }
        val dialog = AlertDialog.Builder(this).setTitle("Define raw table")
            .setMessage("Supply the exact byte offset and layout from your own verified definition. This is an unscaled read-only byte interpretation, not an identified ECU map or programming address.")
            .setView(form).setNegativeButton("Cancel", null).setPositiveButton("Inspect", null)
            .setNeutralButton("Layouts", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                val spec = CalibrationRawTable.spec(offset.text.toString(), rows.text.toString(), columns.text.toString(),
                    options[encoding.selectedItemPosition])
                dialog.dismiss()
                manageRawLayouts(selected, comparison, spec)
            }
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val spec = CalibrationRawTable.spec(offset.text.toString(), rows.text.toString(), columns.text.toString(),
                    options[encoding.selectedItemPosition])
                if (spec == null) {
                    offset.error = "Enter valid bounds and dimensions."
                    return@setOnClickListener
                }
                dialog.dismiss()
                if (comparison == null) inspectRawTable(selected, spec)
                else compareRawTables(selected, comparison, spec)
            }
        }
        dialog.show()
    }

    private fun manageRawLayouts(selected: SelectedFile, comparison: SelectedFile?, spec: CalibrationRawTable.Spec?) {
        val prefs = getSharedPreferences("calibration_raw_layouts", MODE_PRIVATE)
        fun records() = CalibrationLayoutStore.decode(prefs.getString("records", null))
        val saved = records()
        if (saved == null) {
            status.text = "Stored raw layouts are unavailable and were preserved."
            return
        }
        val image = CalibrationLayoutStore.Image(selected.info.sha256, selected.info.sizeBytes)
        val other = comparison?.let { CalibrationLayoutStore.Image(it.info.sha256, it.info.sizeBytes) }
        val matching = CalibrationLayoutStore.matching(saved, image, other)
        fun back() = configureRawTable(selected, comparison, spec)
        fun store(next: List<CalibrationLayoutStore.Definition>): Boolean =
            records() == saved && runCatching { prefs.edit().putString("records", CalibrationLayoutStore.encode(next)).commit() }.getOrDefault(false)

        AlertDialog.Builder(this).setTitle("Saved raw layouts")
            .setMessage("Layouts are local, owner-defined and bound to the exact imported image or pair. They do not establish map semantics, units, or a valid ECU address.")
            .setNegativeButton("Back") { _, _ -> back() }
            .setPositiveButton("Save entered layout") { _, _ ->
                if (spec == null) {
                    status.text = "Enter a valid raw layout before saving."
                    back()
                } else {
                    val name = EditText(this).apply { hint = "Nonsecret layout name"; setSingleLine(true); filters = arrayOf(android.text.InputFilter.LengthFilter(80)); isSaveEnabled = false }
                    AlertDialog.Builder(this).setTitle("Save exact image-bound layout")
                        .setMessage("Image SHA-256: ${image.sha256}" + (other?.let { "\nComparison SHA-256: ${it.sha256}" } ?: "") +
                            "\nOffset ${spec.offset}, ${spec.rows} × ${spec.columns}, ${spec.encoding.title}")
                        .setView(name).setNegativeButton("Back") { _, _ -> back() }
                        .setPositiveButton("Save") { _, _ ->
                            val next = CalibrationLayoutStore.add(saved, CalibrationLayoutStore.Definition(name.text.toString().trim(), image, other, spec))
                            status.text = if (next != null && store(next)) "Raw layout saved." else "Invalid, duplicate, full or changed layout store."
                            back()
                        }.show()
                }
            }
            .setNeutralButton("Load / remove") { _, _ ->
                if (saved.isEmpty()) { status.text = "No retained layouts."; back() }
                else AlertDialog.Builder(this).setTitle("Choose saved layout")
                    .setItems(saved.map { "${it.name} · ${it.image.sha256.take(12)}" + if (it in matching) " · exact match" else " · other image" }.toTypedArray()) { _, index ->
                        val row = saved[index]
                        val review = AlertDialog.Builder(this).setTitle(row.name)
                            .setMessage("Image SHA-256: ${row.image.sha256}\nOffset ${row.spec.offset}, ${row.spec.rows} × ${row.spec.columns}, ${row.spec.encoding.title}" +
                                if (row in matching) "\nExact image binding matches. Inspection still rechecks digest." else "\nDifferent image binding; cannot load here.")
                            .setNegativeButton("Back") { _, _ -> manageRawLayouts(selected, comparison, spec) }
                            .setNeutralButton("Remove") { _, _ ->
                                AlertDialog.Builder(this).setTitle("Remove saved layout?")
                                    .setMessage("Delete the local definition only. No image is changed.")
                                    .setNegativeButton("Cancel") { _, _ -> manageRawLayouts(selected, comparison, spec) }
                                    .setPositiveButton("Remove") { _, _ ->
                                        status.text = if (store(saved.filterIndexed { i, _ -> i != index })) "Layout removed." else "Layout store changed or could not be saved."
                                        back()
                                    }.show()
                            }
                        if (row in matching) review.setPositiveButton("Review layout") { _, _ ->
                            if (records() == saved) configureRawTable(selected, comparison, row.spec) else back()
                        }
                        review.show()
                    }.setNegativeButton("Back") { _, _ -> back() }.show()
            }.show()
    }

    private fun inspectRawTable(selected: SelectedFile, spec: CalibrationRawTable.Spec) {
        status.text = "Checking image digest and reading raw table…"
        worker.execute {
            val result = runCatching { CalibrationRawTable.inspect(selected.file, selected.info.sha256, spec) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (selected !== original && selected !== modified) {
                    status.text = "Imported image changed. Select it again."
                    return@runOnUiThread
                }
                result.onSuccess { table ->
                    val report = buildString {
                        appendLine("RAW NUMERIC TABLE · unscaled")
                        appendLine("Image SHA-256: ${table.sha256}")
                        appendLine("File offset: 0x${spec.offset.toString(16).uppercase()} · ${spec.encoding.title} · ${spec.rows} × ${spec.columns}")
                        appendLine("Not an identified map, ECU address, or verified calibration definition.")
                        table.values.forEachIndexed { index, row ->
                            appendLine("0x%08X  ".format(spec.offset + index.toLong() * spec.columns * spec.encoding.bytes) +
                                row.joinToString(" ") { "%11d".format(it) })
                        }
                    }
                    val view = TextView(this).apply {
                        text = report; textSize = 11f; typeface = android.graphics.Typeface.MONOSPACE
                        setTextIsSelectable(true); setPadding(dp(12), dp(10), dp(12), dp(10))
                    }
                    AlertDialog.Builder(this).setTitle("Raw table · unscaled")
                        .setView(ScrollView(this).apply { addView(HorizontalScrollView(this@CalibrationWorkbenchActivity).apply { addView(view) }) })
                        .setNegativeButton("Close", null)
                        .setNeutralButton("Heatmap") { _, _ -> showRawHeatmap(table.values, report, "Raw values") }
                        .setPositiveButton("Actions") { _, _ ->
                            AlertDialog.Builder(this).setTitle("Raw table actions")
                                .setItems(arrayOf("Add table to inspection report", "Propose data-only edits")) { _, action ->
                                    if (action == 0) details.text = details.text.toString() + "\n\n" + report
                                    else editRawTable(selected, table, CalibrationEditPlan.create(table, selected.info.sizeBytes))
                                }.setNegativeButton("Cancel", null).show()
                        }.show()
                    status.text = "Table decoded from digest-matched image."
                }.onFailure { status.text = "Raw table unavailable: ${it.message ?: "invalid image or layout"}" }
            }
        }
    }

    private fun editRawTable(selected: SelectedFile, table: CalibrationRawTable.Table, plan: CalibrationEditPlan.Plan) {
        if (selected !== original && selected !== modified) {
            status.text = "Imported image changed. Inspect the table again."
            return
        }
        val labels = listOf("Add a cell proposal", "Review and export proposal") +
            plan.cells.map { "Remove R${it.row + 1} C${it.column + 1}: ${it.before} → ${it.after}" }
        AlertDialog.Builder(this).setTitle("Raw edit proposal · ${plan.cells.size} cell(s)")
            .setMessage("Data only. No image changes, verified units or safety limits.")
            .setItems(labels.toTypedArray()) { _, index ->
                when (index) {
                    0 -> editRawCell(selected, table, plan)
                    1 -> if (plan.cells.isEmpty()) {
                        status.text = "Add at least one changed cell first."
                        editRawTable(selected, table, plan)
                    } else verifyEditPlan(selected, plan, false)
                    else -> {
                        val cell = plan.cells[index - 2]
                        AlertDialog.Builder(this).setTitle("Remove proposed cell?")
                            .setMessage("R${cell.row + 1} C${cell.column + 1}: ${cell.before} → ${cell.after}")
                            .setNegativeButton("Cancel") { _, _ -> editRawTable(selected, table, plan) }
                            .setPositiveButton("Remove") { _, _ ->
                                editRawTable(selected, table, plan.copy(cells = plan.cells.filterIndexed { i, _ -> i != index - 2 }))
                            }.show()
                    }
                }
            }.setNegativeButton("Discard", null).show()
    }

    private fun editRawCell(selected: SelectedFile, table: CalibrationRawTable.Table, plan: CalibrationEditPlan.Plan) {
        fun field(label: String, initial: String) = EditText(this).apply {
            hint = label
            setSingleLine(true)
            setText(initial)
            filters = arrayOf(android.text.InputFilter.LengthFilter(12))
        }
        val row = field("Row (1-based)", "1")
        val column = field("Column (1-based)", "1")
        val value = field("New raw integer", "")
        val form = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), 0, dp(16), 0)
            addView(row); addView(column); addView(value)
        }
        val range = CalibrationEditPlan.range(plan.spec.encoding)
        val dialog = AlertDialog.Builder(this).setTitle("Propose raw cell")
            .setMessage("${plan.spec.rows} × ${plan.spec.columns} · ${plan.spec.encoding.title}\nInteger range: ${range.first} to ${range.last}")
            .setView(form).setNegativeButton("Back") { _, _ -> editRawTable(selected, table, plan) }
            .setPositiveButton("Add", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val r = row.text.toString().toIntOrNull()
                val c = column.text.toString().toIntOrNull()
                val next = if (r == null || c == null || r !in 1..plan.spec.rows || c !in 1..plan.spec.columns) null
                    else CalibrationEditPlan.add(plan, table, r - 1, c - 1, value.text.toString())
                if (next == null) value.error = "Use an in-range integer and a distinct, changed cell."
                else {
                    dialog.dismiss()
                    editRawTable(selected, table, next)
                }
            }
        }
        dialog.show()
    }

    private fun verifyEditPlan(selected: SelectedFile, plan: CalibrationEditPlan.Plan, exporting: Boolean) {
        status.text = "Rechecking image digest and proposed layout…"
        worker.execute {
            val result = runCatching {
                require(selected.file.length() == plan.size) { "Image size changed." }
                val fresh = CalibrationRawTable.inspect(selected.file, plan.sha256, plan.spec)
                val report = CalibrationEditPlan.report(plan, fresh, selected.file.length())
                fresh to report
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (selected !== original && selected !== modified) {
                    status.text = "Imported image changed. Proposal discarded."
                    return@runOnUiThread
                }
                result.onSuccess { (fresh, report) ->
                    status.text = "Proposal verified against the imported image digest."
                    if (exporting) {
                        details.text = details.text.toString() + "\n\n" + report
                        exportTextReport(report)
                    } else {
                        val view = TextView(this).apply {
                            text = report
                            textSize = 12f
                            typeface = android.graphics.Typeface.MONOSPACE
                            setTextIsSelectable(true)
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                        }
                        AlertDialog.Builder(this).setTitle("Review proposed edits")
                            .setView(ScrollView(this).apply { addView(view) })
                            .setNegativeButton("Back") { _, _ -> editRawTable(selected, fresh, plan) }
                            .setPositiveButton("Export report") { _, _ -> verifyEditPlan(selected, plan, true) }
                            .show()
                    }
                }.onFailure { status.text = "Proposal rejected: ${it.message ?: "image or layout changed"}" }
            }
        }
    }

    private fun compareRawTables(a: SelectedFile, b: SelectedFile, spec: CalibrationRawTable.Spec) {
        status.text = "Verifying both image digests and decoding the same raw layout…"
        worker.execute {
            val result = runCatching {
                val before = CalibrationRawTable.inspect(a.file, a.info.sha256, spec)
                val after = CalibrationRawTable.inspect(b.file, b.info.sha256, spec)
                CalibrationTableSummary.compare(before, after)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (original !== a || modified !== b) {
                    status.text = "Imported images changed. Select the layout again."
                    return@runOnUiThread
                }
                result.onSuccess { comparison ->
                    val report = buildString {
                        appendLine("RAW NUMERIC DELTAS · modified minus original")
                        appendLine("Original SHA-256: ${a.info.sha256}")
                        appendLine("Modified SHA-256: ${b.info.sha256}")
                        appendLine("File offset: 0x${spec.offset.toString(16).uppercase()} · ${spec.encoding.title} · ${spec.rows} × ${spec.columns}")
                        appendLine("${comparison.changed}/${comparison.total} raw cells changed. Range: ${comparison.range.low} to ${comparison.range.high}.")
                        appendLine("Same byte layout only; no units, map identity, inferred thresholds or verified programming addresses.")
                        comparison.deltas.forEachIndexed { index, row ->
                            appendLine("0x%08X  ".format(spec.offset + index.toLong() * spec.columns * spec.encoding.bytes) +
                                row.joinToString(" ") { "%12d".format(it) })
                        }
                    }
                    val view = TextView(this).apply {
                        text = report; textSize = 11f; typeface = android.graphics.Typeface.MONOSPACE
                        setTextIsSelectable(true); setPadding(dp(12), dp(10), dp(12), dp(10))
                    }
                    AlertDialog.Builder(this).setTitle("Raw table comparison · read-only")
                        .setView(ScrollView(this).apply { addView(HorizontalScrollView(this@CalibrationWorkbenchActivity).apply { addView(view) }) })
                        .setNegativeButton("Close", null)
                        .setNeutralButton("Heatmap") { _, _ -> showRawHeatmap(comparison.deltas, report, "Raw deltas") }
                        .setPositiveButton("Add to report") { _, _ -> details.text = details.text.toString() + "\n\n" + report }
                        .show()
                    status.text = "Compared two digest-matched raw layouts."
                }.onFailure { status.text = "Raw table comparison unavailable: ${it.message ?: "invalid image or layout"}" }
            }
        }
    }

    private fun showRawHeatmap(values: List<List<Long>>, report: String, title: String) {
        val range = CalibrationTableSummary.range(values)
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        body.addView(TextView(this).apply {
            text = "Raw range: ${range.low} to ${range.high}. Dark to light represents numeric order only, not safety or recommended values. Row/column indexes are one-based."
            textSize = 12f
        })
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        values.forEachIndexed { r, row ->
            grid.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                row.forEachIndexed { c, value ->
                    val intensity = (65 + range.fraction(value) * 180).toInt()
                    addView(TextView(this@CalibrationWorkbenchActivity).apply {
                        text = "${r + 1}:${c + 1}\n$value"
                        textSize = 11f
                        typeface = android.graphics.Typeface.MONOSPACE
                        gravity = android.view.Gravity.CENTER
                        setTextColor(if (intensity > 117) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                        setBackgroundColor(android.graphics.Color.rgb(intensity, intensity, intensity))
                        contentDescription = "Row ${r + 1}, column ${c + 1}, raw value $value"
                    }, LinearLayout.LayoutParams(dp(126), dp(56)).apply { setMargins(dp(1), dp(1), dp(1), dp(1)) })
                }
            })
        }
        body.addView(HorizontalScrollView(this).apply { addView(grid) })
        AlertDialog.Builder(this).setTitle("$title · heatmap")
            .setView(ScrollView(this).apply { addView(body) })
            .setNegativeButton("Close", null)
            .setPositiveButton("Add to report") { _, _ -> details.text = details.text.toString() + "\n\n" + report }
            .show()
    }

    private fun compareImages() {
        val a = original ?: return
        val b = modified ?: return
        status.text = "Comparing calibration images…"
        worker.execute {
            try {
                val result = CalibrationFileAnalyzer.compare(a.file, b.file)
                val summary = buildString {
                    appendLine("BYTE-LEVEL COMPARISON")
                    appendLine("Identical: ${result.identical}")
                    appendLine("Original size: ${result.originalSize} bytes")
                    appendLine("Modified size: ${result.modifiedSize} bytes")
                    appendLine("Different byte positions: ${result.differentByteCount}")
                    append("First difference offset: ${result.firstDifferenceOffset?.let { "0x%X".format(it) } ?: "none"}")
                }
                runOnUiThread {
                    details.text = listOf(details.text.toString(), summary).joinToString("\n\n")
                    status.text = if (result.identical) "Calibration images are byte-identical." else "Comparison complete · ${result.differentByteCount} differing byte positions"
                    reportButton.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Comparison failed: ${e.message ?: e.javaClass.simpleName}" }
            }
        }
    }

    private fun exportReport() {
        exportTextReport(details.text.toString())
    }

    private fun exportTextReport(report: String) {
        if (report.isBlank()) return
        try {
            val file = File(cacheDir, "calibration-inspection-${System.currentTimeMillis()}.txt")
            file.writeText(report)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share, "Export calibration report"))
        } catch (e: Exception) {
            status.text = "Could not export report: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun button(label: String, click: () -> Unit) = Button(this).apply {
        text = label
        textSize = 12f
        isAllCaps = false
        setOnClickListener { click() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        worker.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val MAX_FILE_BYTES = 128L * 1024L * 1024L
    }
}
