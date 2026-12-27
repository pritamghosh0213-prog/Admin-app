package com.example.data

import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

data class RoutineBatchChange(
    val batch: BatchEntity,
    val oldSlots: List<ClassSlot>,
    val newSlots: List<ClassSlot>,
)

data class RoutineRowError(
    val rowNumber: Int,
    val rawText: String,
    val reason: String,
)

data class RoutineImportPreview(
    val changes: List<RoutineBatchChange>,
    val errors: List<RoutineRowError>,
)

object RoutineCsvParser {

    fun sampleCsv(): String = buildString {
        appendLine("Batch,Day,Start,End,Room")
        appendLine("Physics Class 12,Monday,17:00,18:30,Room 1")
        appendLine("Physics Class 12,Thu,5:00 PM,6:30 PM,Room 1")
        appendLine("Maths Class 10,Wed,15:30,17:00,Room 2")
        appendLine("Maths Class 10,Saturday,10:00 AM,11:30 AM,Room 2")
    }

    fun parseCsvText(
        csvText: String,
        batches: List<BatchEntity>,
    ): RoutineImportPreview {
        val cleaned = csvText.removePrefix("\uFEFF")
        val rawLines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) {
            return RoutineImportPreview(
                changes = emptyList(),
                errors = listOf(RoutineRowError(1, "", "The file is empty."))
            )
        }
        val rows = rawLines.map { splitCsvLine(it) }
        return buildPreviewFromRows(rows, batches)
    }

    /**
     * Parses basic single-sheet Excel (.xlsx) files via built-in ZipInputStream without extra libraries.
     */
    fun parseXlsxStream(
        inputStream: InputStream,
        batches: List<BatchEntity>,
    ): RoutineImportPreview {
        var sharedStringsXml = ""
        var sheetXml = ""
        runCatching {
            ZipInputStream(inputStream).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    val name = entry.name.lowercase(Locale.ROOT)
                    if (name == "xl/sharedstrings.xml") {
                        sharedStringsXml = zis.readBytes().toString(Charsets.UTF_8)
                    } else if (name == "xl/worksheets/sheet1.xml") {
                        sheetXml = zis.readBytes().toString(Charsets.UTF_8)
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        }.onFailure {
            return RoutineImportPreview(
                emptyList(),
                listOf(RoutineRowError(1, "", "Could not read Excel file. Please save as CSV or standard .xlsx."))
            )
        }
        if (sheetXml.isBlank()) {
            return RoutineImportPreview(
                emptyList(),
                listOf(RoutineRowError(1, "", "No worksheet found in this Excel file."))
            )
        }
        val sharedStrings = parseXlsxSharedStrings(sharedStringsXml)
        val rows = parseXlsxSheetRows(sheetXml, sharedStrings)
        return buildPreviewFromRows(rows, batches)
    }

    private fun parseXlsxSharedStrings(xml: String): List<String> {
        if (xml.isBlank()) return emptyList()
        val siRegex = Regex("<si[^>]*>(.*?)</si>", RegexOption.DOT_MATCHES_ALL)
        val tRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
        return siRegex.findAll(xml).map { siMatch ->
            tRegex.findAll(siMatch.groupValues[1])
                .joinToString("") { unescapeXml(it.groupValues[1]) }
        }.toList()
    }

    private fun parseXlsxSheetRows(sheetXml: String, sharedStrings: List<String>): List<List<String>> {
        val rowRegex = Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL)
        val cellRegex = Regex("<c([^>]*)>(.*?)</c>", RegexOption.DOT_MATCHES_ALL)
        val vRegex = Regex("<v[^>]*>(.*?)</v>", RegexOption.DOT_MATCHES_ALL)
        val tRegex = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL)
        val refRegex = Regex("r=\"([A-Z]+)\\d+\"")
        val typeRegex = Regex("t=\"([^\"]+)\"")

        val rows = mutableListOf<List<String>>()
        for (rowMatch in rowRegex.findAll(sheetXml)) {
            val cellsMap = sortedMapOf<Int, String>()
            for (cellMatch in cellRegex.findAll(rowMatch.groupValues[1])) {
                val attrs = cellMatch.groupValues[1]
                val body = cellMatch.groupValues[2]
                val colRef = refRegex.find(attrs)?.groupValues?.get(1) ?: ""
                val colIdx = columnLettersToIndex(colRef)
                val type = typeRegex.find(attrs)?.groupValues?.get(1) ?: ""
                val rawVal = vRegex.find(body)?.groupValues?.get(1)
                val inlineT = tRegex.find(body)?.groupValues?.get(1)
                val value = when {
                    type == "s" && rawVal != null -> sharedStrings.getOrNull(rawVal.toIntOrNull() ?: -1) ?: ""
                    type == "inlineStr" && inlineT != null -> unescapeXml(inlineT)
                    rawVal != null -> unescapeXml(rawVal)
                    else -> ""
                }
                cellsMap[colIdx] = value.trim()
            }
            if (cellsMap.isNotEmpty()) {
                val maxCol = cellsMap.keys.maxOrNull() ?: 0
                val rowList = (0..maxCol).map { cellsMap[it] ?: "" }
                if (rowList.any { it.isNotBlank() }) rows.add(rowList)
            }
        }
        return rows
    }

    private fun columnLettersToIndex(letters: String): Int {
        var idx = 0
        for (ch in letters.uppercase(Locale.ROOT)) {
            if (ch in 'A'..'Z') idx = idx * 26 + (ch - 'A' + 1)
        }
        return (idx - 1).coerceAtLeast(0)
    }

    private fun unescapeXml(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    sb.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
            i++
        }
        result.add(sb.toString().trim())
        return result
    }

    private fun buildPreviewFromRows(
        rows: List<List<String>>,
        batches: List<BatchEntity>,
    ): RoutineImportPreview {
        val activeBatches = batches.filter { !it.deleted }
        val batchByName = activeBatches.associateBy { it.name.trim().lowercase(Locale.ROOT) }
        val grouped = linkedMapOf<String, MutableList<ClassSlot>>()
        val errors = mutableListOf<RoutineRowError>()

        if (rows.isEmpty()) {
            return RoutineImportPreview(emptyList(), listOf(RoutineRowError(1, "", "No rows found.")))
        }

        // Detect header row
        val firstRow = rows.first().map { it.lowercase(Locale.ROOT).trim() }
        val hasHeader = firstRow.any { it == "batch" || it == "day" || it == "start" }
        val batchCol = if (hasHeader) firstRow.indexOfFirst { it.contains("batch") }.takeIf { it >= 0 } ?: 0 else 0
        val dayCol = if (hasHeader) firstRow.indexOfFirst { it.contains("day") }.takeIf { it >= 0 } ?: 1 else 1
        val startCol = if (hasHeader) firstRow.indexOfFirst { it.contains("start") }.takeIf { it >= 0 } ?: 2 else 2
        val endCol = if (hasHeader) firstRow.indexOfFirst { it.contains("end") }.takeIf { it >= 0 } ?: 3 else 3
        val roomCol = if (hasHeader) firstRow.indexOfFirst { it.contains("room") }.takeIf { it >= 0 } ?: 4 else 4
        val startIdx = if (hasHeader) 1 else 0

        for (i in startIdx until rows.size) {
            val cols = rows[i]
            val rowNum = i + 1
            val rawStr = cols.joinToString(", ")

            val batchName = cols.getOrNull(batchCol)?.trim().orEmpty()
            val dayRaw = cols.getOrNull(dayCol)?.trim().orEmpty()
            val startRaw = cols.getOrNull(startCol)?.trim().orEmpty()
            val endRaw = cols.getOrNull(endCol)?.trim().orEmpty()
            val room = cols.getOrNull(roomCol)?.trim().orEmpty()

            if (batchName.isBlank()) {
                errors.add(RoutineRowError(rowNum, rawStr, "Batch name is empty."))
                continue
            }
            val batch = batchByName[batchName.lowercase(Locale.ROOT)]
            if (batch == null) {
                errors.add(RoutineRowError(rowNum, rawStr, "Batch \"$batchName\" not found."))
                continue
            }
            val day = FormatUtils.normalizeDay(dayRaw)
            if (day == null) {
                errors.add(RoutineRowError(rowNum, rawStr, "Invalid day \"$dayRaw\". Use Mon–Sun or Monday–Sunday."))
                continue
            }
            val startNorm = FormatUtils.normalizeTime(startRaw)
            if (startNorm == null) {
                errors.add(RoutineRowError(rowNum, rawStr, "Invalid start time \"$startRaw\". Use e.g. 17:00 or 5:00 PM."))
                continue
            }
            val endNorm = FormatUtils.normalizeTime(endRaw)
            if (endNorm == null) {
                errors.add(RoutineRowError(rowNum, rawStr, "Invalid end time \"$endRaw\". Use e.g. 18:30 or 6:30 PM."))
                continue
            }
            val sMin = FormatUtils.timeToMinutes(startNorm) ?: 0
            val eMin = FormatUtils.timeToMinutes(endNorm) ?: 0
            if (eMin <= sMin) {
                errors.add(RoutineRowError(rowNum, rawStr, "End time must be after start time."))
                continue
            }
            grouped.getOrPut(batch.id) { mutableListOf() }
                .add(ClassSlot(day = day, startTime = startNorm, endTime = endNorm, room = room))
        }

        val batchById = activeBatches.associateBy { it.id }
        val changes = grouped.mapNotNull { (batchId, newSlots) ->
            val batch = batchById[batchId] ?: return@mapNotNull null
            val sortedSlots = newSlots.sortedWith(
                compareBy({ WEEK_DAYS.indexOf(it.day) }, { it.startTime })
            )
            RoutineBatchChange(
                batch = batch,
                oldSlots = batch.classSlots(),
                newSlots = sortedSlots,
            )
        }
        return RoutineImportPreview(changes = changes, errors = errors)
    }
}
