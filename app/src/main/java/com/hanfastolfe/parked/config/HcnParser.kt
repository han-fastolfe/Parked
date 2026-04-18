package com.hanfastolfe.parked.config

import android.util.Log
import com.hanfastolfe.parked.OrganizationConfig
import com.hanfastolfe.parked.ParkingLot
import com.hanfastolfe.parked.Site
import com.typesafe.config.Config
import com.typesafe.config.ConfigException
import com.typesafe.config.ConfigFactory

/**
 * HcnParser processes configuration in HOCON format.
 * It supports nested objects, variable substitution, and strict validation.
 */
object HcnParser {
  private val ALLOWED_VERSIONS = listOf("0.1.0")

  // Define the schema for required keys.
  // checkValid() uses these to enforce presence and type.
  private val ROOT_SCHEMA = ConfigFactory.parseString("""
        metadata {
            version = "string"
        }
        organization {
            name = "string"
            color = "string"
        }
        lots = {} 
    """)

  private val LOT_SCHEMA = ConfigFactory.parseString("""
        allowed_list = "string"
        visitor_list = "string"
        color = "string"
    """)

  fun parse(content: String, site: Site): OrganizationConfig? {
    return try {
      // 1. Parse and Resolve
      // resolve() handles ${references} and merges inherited structures
      val config = ConfigFactory.parseString(content).resolve()

      // 2. Validate Fixed Structure
      config.checkValid(ROOT_SCHEMA, "metadata", "organization")

      val version = config.getString("metadata.version")
      if (version !in ALLOWED_VERSIONS) {
        Log.e("HcnParser", "Unsupported config version: $version")
        return null
      }

      val org = config.getConfig("organization")
      val baseUrl = site.url.let { if (it.endsWith("/")) it else "$it/" }

      // Helper to resolve relative URLs
      fun resolveUrl(path: String?): String? {
        if (path.isNullOrBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        return baseUrl + path.removePrefix("/")
      }

      // 3. Process Dynamic Lots
      val parkingLots = mutableListOf<ParkingLot>()
      if (config.hasPath("lots")) {
        val lotsMap = config.getObject("lots")

        for (lotKey in lotsMap.keys) {
          // Use quoted path to handle keys with spaces like "Front Lot"
          val lotPath = "lots.\"$lotKey\""
          val lotConfig = config.getConfig(lotPath)

          // Validate required keys for this specific lot entry
          lotConfig.checkValid(LOT_SCHEMA)

          parkingLots.add(ParkingLot(
            name = lotKey,
            color = lotConfig.getString("color"),
            allowedPath = lotConfig.getString("allowed_list"),
            allowedListUrl = resolveUrl(lotConfig.getString("allowed_list"))!!,
            visitorPath = lotConfig.getString("visitor_list"),
            visitorListUrl = resolveUrl(lotConfig.getString("visitor_list"))!!,

            // Optional keys (not in LOT_SCHEMA)
            watchedPath = lotConfig.getOptionalString("watched_list"),
            watchedListUrl = resolveUrl(lotConfig.getOptionalString("watched_list")),
            logoPath = lotConfig.getOptionalString("logo"),
            logoUrl = resolveUrl(lotConfig.getOptionalString("logo"))
          ))
        }
      }

      // 4. Construct Organization Object
      OrganizationConfig(
        site = site,
        name = org.getString("name"),
        color = org.getString("color"),
        // Optional organization keys
        bannerPath = org.getOptionalString("banner"),
        bannerUrl = resolveUrl(org.getOptionalString("banner")),
        logoPath = org.getOptionalString("logo"),
        logoUrl = resolveUrl(org.getOptionalString("logo")),
        lots = parkingLots
      )

    } catch (e: ConfigException.ValidationFailed) {
      Log.e("HcnParser", "Config validation failed: ${e.message}")
      null
    } catch (e: ConfigException.Parse) {
      val line = e.origin()?.lineNumber() ?: -1
      Log.e("HcnParser", "Syntax error in HOCON at line $line: ${e.message}")
      null
    } catch (e: Exception) {
      Log.e("HcnParser", "Unexpected error: ${e.message}", e)
      null
    }
  }

  /**
   * Extension helper to safely read optional keys.
   */
  private fun Config.getOptionalString(path: String): String? {
    return if (this.hasPath(path)) this.getString(path) else null
  }
}