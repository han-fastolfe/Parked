package com.hanfastolfe.parked.config

import com.hanfastolfe.parked.OrganizationConfig
import com.hanfastolfe.parked.ParkingLot
import com.hanfastolfe.parked.Site
import java.io.BufferedReader
import java.io.StringReader
import kotlin.random.Random

object IniParser {
    private val ALLOWED_VERSIONS = listOf("0.1.0")
    private const val DEFAULT_ALLOWED_CSV = "data:text/csv,plate%2Cnote"
    private const val DEFAULT_VISITOR_CSV = "data:text/csv,plate%2Cfrom%2Cto%2Cnote"

    private fun generateRandomColor(): String {
        return "#%06X".format(Random.nextInt(0xFFFFFF + 1))
    }

    private fun generateShadeOrTint(baseColor: String): String {
        val color = try {
            baseColor.removePrefix("#").toInt(16)
        } catch (e: Exception) {
            Random.nextInt(0xFFFFFF + 1)
        }
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF

        fun shift(c: Int): Int {
            val delta = Random.nextInt(-40, 41)
            return (c + delta).coerceIn(0, 255)
        }

        return "#%02X%02X%02X".format(shift(r), shift(g), shift(b))
    }

    fun parse(content: String, site: Site): OrganizationConfig? {
        val sections = mutableMapOf<String, MutableMap<String, String>>()
        var currentSectionName: String? = null

        val reader = BufferedReader(StringReader(content))
        reader.forEachLine { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith(";") && !trimmed.startsWith("#")) {
                if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                    currentSectionName = trimmed.substring(1, trimmed.length - 1).trim()
                    sections.getOrPut(currentSectionName.lowercase()) { mutableMapOf() }
                } else if (trimmed.contains("=")) {
                    val parts = trimmed.split("=", limit = 2)
                    val key = parts[0].trim().lowercase()
                    val value = parts[1].trim()
                    currentSectionName?.let {
                        sections[it.lowercase()]?.put(key, value)
                    }
                }
            }
        }

        // Base URL for resolving relative paths
        val baseUrl = site.url.let { if (it.endsWith("/")) it else "$it/" }

        fun resolveUrl(path: String?): String? {
            if (path == null || path.isBlank()) return null
            if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("data:")) return path
            return baseUrl + path.removePrefix("/")
        }

        // Validation
        val metadata = sections["metadata"] ?: return null
        val version = metadata["version"]
        if (version.isNullOrBlank() || version !in ALLOWED_VERSIONS) return null

        val orgSection = sections["organization"] ?: return null
        val orgName = orgSection["organization_name"]
        if (orgName.isNullOrBlank()) return null

        val orgColor = if (orgSection["organization_color"].isNullOrBlank()) {
            generateRandomColor()
        } else {
            orgSection["organization_color"]!!
        }

        val lots = mutableListOf<ParkingLot>()
        sections.forEach { (sectionKey, props) ->
            if (sectionKey != "metadata" && sectionKey != "organization") {
                // Determine the lot name: prefer 'lot_name' key, otherwise use the section header
                val rawName = props["lot_name"] ?: sectionKey
                val lotName = rawName.split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
                
                val allowed = props["allowed_list"]
                val visitors = props["visitor_list"] ?: props["visitors_list"]
                val watched = props["watched_list"]
                
                val lotColor = if (props["lot_color"].isNullOrBlank()) {
                    generateShadeOrTint(orgColor)
                } else {
                    props["lot_color"]!!
                }

                lots.add(ParkingLot(
                    name = lotName,
                    allowedListUrl = resolveUrl(allowed) ?: DEFAULT_ALLOWED_CSV,
                    visitorListUrl = resolveUrl(visitors) ?: DEFAULT_VISITOR_CSV,
                    watchedListUrl = resolveUrl(watched) ?: DEFAULT_ALLOWED_CSV,
                    logoUrl = resolveUrl(props["lot_logo"]),
                    allowedPath = allowed ?: "",
                    visitorPath = visitors ?: "",
                    watchedPath = watched ?: "",
                    logoPath = props["lot_logo"],
                    color = lotColor
                ))
            }
        }

        return OrganizationConfig(
            site = site,
            name = orgName,
            bannerUrl = resolveUrl(orgSection["organization_banner"]),
            logoUrl = resolveUrl(orgSection["organization_logo"]),
            bannerPath = orgSection["organization_banner"],
            logoPath = orgSection["organization_logo"],
            color = orgColor,
            lots = lots
        )
    }
}
