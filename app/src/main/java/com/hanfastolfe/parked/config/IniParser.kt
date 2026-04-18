package com.hanfastolfe.parked.config

import com.hanfastolfe.parked.OrganizationConfig
import com.hanfastolfe.parked.ParkingLot
import com.hanfastolfe.parked.Site
import java.io.BufferedReader
import java.io.StringReader

object IniParser {
    private val ALLOWED_VERSIONS = listOf("0.1.0")

    fun parse(content: String, site: Site): OrganizationConfig? {
        val sections = mutableMapOf<String, MutableMap<String, String>>()
        var currentSectionName: String? = null

        val reader = BufferedReader(StringReader(content))
        reader.forEachLine { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith(";") && !trimmed.startsWith("#")) {
                if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                    currentSectionName = trimmed.substring(1, trimmed.length - 1).trim().lowercase()
                    sections.getOrPut(currentSectionName) { mutableMapOf() }
                } else if (trimmed.contains("=")) {
                    val parts = trimmed.split("=", limit = 2)
                    val key = parts[0].trim().lowercase()
                    val value = parts[1].trim()
                    currentSectionName?.let {
                        sections[it]?.put(key, value)
                    }
                }
            }
        }

        // Base URL for resolving relative paths
        val baseUrl = site.url.let { if (it.endsWith("/")) it else "$it/" }

        fun resolveUrl(path: String?): String? {
            if (path == null || path.isBlank()) return null
            if (path.startsWith("http://") || path.startsWith("https://")) return path
            return baseUrl + path.removePrefix("/")
        }

        // Validation
        val metadata = sections["metadata"] ?: return null
        val version = metadata["version"] ?: return null
        if (version !in ALLOWED_VERSIONS) return null

        val orgSection = sections["organization"] ?: return null
        val orgName = orgSection["organization_name"] ?: orgSection["organisation_name"] ?: return null

        val lots = mutableListOf<ParkingLot>()
        sections.forEach { (name, props) ->
            if (name != "metadata" && name != "organization") {
                val allowed = props["allowed_list"]
                val visitors = props["visitor_list"]
                if (allowed != null && visitors != null) {
                    lots.add(ParkingLot(
                        name = name.split(' ').joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } },
                        allowedListUrl = resolveUrl(allowed)!!,
                        visitorListUrl = resolveUrl(visitors)!!,
                        watchedListUrl = resolveUrl(props["watched_list"]),
                        logoUrl = resolveUrl(props["lot_logo"]),
                        allowedPath = allowed,
                        visitorPath = visitors,
                        watchedPath = props["watched_list"],
                        logoPath = props["lot_logo"],
                        color = props["lot_color"]
                    ))
                }
            }
        }

        return OrganizationConfig(
            site = site,
            name = orgName,
            bannerUrl = resolveUrl(orgSection["organization_banner"]),
            logoUrl = resolveUrl(orgSection["organization_logo"]),
            bannerPath = orgSection["organization_banner"],
            logoPath = orgSection["organization_logo"],
            color = orgSection["organization_color"],
            lots = lots
        )
    }
}
