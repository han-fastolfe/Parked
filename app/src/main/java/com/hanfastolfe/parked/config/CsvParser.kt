package com.hanfastolfe.parked.config

import com.hanfastolfe.parked.AllowedPlate
import com.hanfastolfe.parked.VisitorPlate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object CsvParser {
    private val VISITOR_DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'Z")

    private fun parseDate(dateStr: String): Long {
        if (dateStr.isBlank()) return 0L
        return try {
            ZonedDateTime.parse(dateStr, VISITOR_DATE_FORMATTER).toInstant().toEpochMilli()
        } catch (e: Exception) {
            try {
                ZonedDateTime.parse(dateStr).toInstant().toEpochMilli()
            } catch (e2: Exception) {
                0L
            }
        }
    }

    private fun String.splitCsv(): List<String> = 
        this.split(",").map { it.trim().removeSurrounding("\"") }

    fun parseAllowed(content: String): List<AllowedPlate> {
        val allLines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (allLines.isEmpty()) {
            return emptyList()
        }

        val headerIdx = allLines.indexOfFirst { it.contains("plate", ignoreCase = true) }
        if (headerIdx == -1) {
            return emptyList()
        }

        val header = allLines[headerIdx].splitCsv()
        val plateIdx = header.indexOfFirst { it.contains("plate", ignoreCase = true) }
        val noteIdx = header.indexOfFirst { it.contains("note", ignoreCase = true) }

        if (plateIdx == -1) {
            return emptyList()
        }

        return allLines.slice((headerIdx + 1) until allLines.size).map { line ->
            val parts = line.splitCsv()
            AllowedPlate(
                plate = parts.getOrNull(plateIdx) ?: "",
                note = if (noteIdx != -1) parts.getOrNull(noteIdx) ?: "" else ""
            )
        }
    }

    fun parseVisitors(content: String): List<VisitorPlate> {
        val allLines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (allLines.isEmpty()) {
            return emptyList()
        }

        val headerIdx = allLines.indexOfFirst { it.contains("plate", ignoreCase = true) }
        if (headerIdx == -1) {
            return emptyList()
        }

        val header = allLines[headerIdx].splitCsv()
        val plateIdx = header.indexOfFirst { it.contains("plate", ignoreCase = true) }
        val fromIdx = header.indexOfFirst { it.contains("from", ignoreCase = true) }
        val toIdx = header.indexOfFirst { it.contains("to", ignoreCase = true) }
        val noteIdx = header.indexOfFirst { it.contains("note", ignoreCase = true) }

        if (plateIdx == -1 || fromIdx == -1 || toIdx == -1) {
            return emptyList()
        }

        return allLines.slice((headerIdx + 1) until allLines.size).map { line ->
            val parts = line.splitCsv()
            VisitorPlate(
                plate = parts.getOrNull(plateIdx) ?: "",
                fromTimestamp = parseDate(parts.getOrNull(fromIdx) ?: ""),
                toTimestamp = parseDate(parts.getOrNull(toIdx) ?: ""),
                note = if (noteIdx != -1) parts.getOrNull(noteIdx) ?: "" else ""
            )
        }
    }
}
