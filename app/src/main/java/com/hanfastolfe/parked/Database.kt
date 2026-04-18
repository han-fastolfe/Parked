package com.hanfastolfe.parked

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DatabaseHelper(context: Context) : SQLiteOpenHelper(context, "parked.db", null, 11) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE lot_management (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                url TEXT NOT NULL UNIQUE,
                username TEXT NOT NULL,
                password TEXT NOT NULL,
                organization_name TEXT,
                organization_color TEXT,
                organization_banner TEXT,
                organization_logo TEXT,
                last_updated INTEGER,
                organization_banner_updated INTEGER,
                organization_logo_updated INTEGER,
                organization_banner_file TEXT,
                organization_logo_file TEXT
            )
        """.trimIndent())
        
        db.execSQL("""
            CREATE TABLE parking_lots (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                site_id INTEGER,
                name TEXT,
                allowed_list TEXT,
                visitor_list TEXT,
                watched_list TEXT,
                lot_logo TEXT,
                color TEXT,
                allowed_list_updated INTEGER,
                visitor_list_updated INTEGER,
                watched_list_updated INTEGER,
                lot_logo_updated INTEGER,
                local_allowed_file TEXT,
                local_visitor_file TEXT,
                local_watched_file TEXT,
                local_logo_file TEXT,
                FOREIGN KEY(site_id) REFERENCES lot_management(id) ON DELETE CASCADE
            )
        """.trimIndent())
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 11) {
            db.execSQL("DROP TABLE IF EXISTS parking_lots")
            db.execSQL("DROP TABLE IF EXISTS lot_management")
            onCreate(db)
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    fun insertSite(site: Site, config: OrganizationConfig): Long {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val values = ContentValues().apply {
                put("url", site.url)
                put("username", site.username)
                put("password", site.password)
                put("organization_name", config.name)
                put("organization_color", config.color)
                put("organization_banner", config.bannerPath)
                put("organization_logo", config.logoPath)
                put("last_updated", config.lastUpdated)
                put("organization_banner_updated", config.bannerUpdated)
                put("organization_logo_updated", config.logoUpdated)
                put("organization_banner_file", config.localBannerFile)
                put("organization_logo_file", config.localLogoFile)
            }
            val siteId = db.insert("lot_management", null, values)
            
            config.lots.forEach { lot ->
                val lotValues = ContentValues().apply {
                    put("site_id", siteId)
                    put("name", lot.name)
                    put("allowed_list", lot.allowedPath)
                    put("visitor_list", lot.visitorPath)
                    put("watched_list", lot.watchedPath)
                    put("lot_logo", lot.logoPath)
                    put("color", lot.color)
                    put("allowed_list_updated", lot.allowedUpdated)
                    put("visitor_list_updated", lot.visitorUpdated)
                    put("watched_list_updated", lot.watchedUpdated)
                    put("lot_logo_updated", lot.logoUpdated)
                    put("local_allowed_file", lot.localAllowedFile)
                    put("local_visitor_file", lot.localVisitorFile)
                    put("local_watched_file", lot.localWatchedFile)
                    put("local_logo_file", lot.localLogoFile)
                }
                db.insert("parking_lots", null, lotValues)
            }
            db.setTransactionSuccessful()
            siteId
        } finally {
            db.endTransaction()
        }
    }

    fun getAllSitesWithConfig(): List<Pair<Int, OrganizationConfig>> {
        val db = readableDatabase
        val cursor = db.query("lot_management", null, null, null, null, null, null)
        val results = mutableListOf<Pair<Int, OrganizationConfig>>()
        while (cursor.moveToNext()) {
            val id = cursor.getInt(cursor.getColumnIndexOrThrow("id"))
            val url = cursor.getString(cursor.getColumnIndexOrThrow("url"))
            val username = cursor.getString(cursor.getColumnIndexOrThrow("username"))
            val password = cursor.getString(cursor.getColumnIndexOrThrow("password"))
            val name = cursor.getString(cursor.getColumnIndexOrThrow("organization_name"))
            val color = cursor.getString(cursor.getColumnIndexOrThrow("organization_color"))
            val bannerPath = cursor.getString(cursor.getColumnIndexOrThrow("organization_banner"))
            val logoPath = cursor.getString(cursor.getColumnIndexOrThrow("organization_logo"))
            val lastUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("last_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("last_updated"))
            val bannerUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("organization_banner_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("organization_banner_updated"))
            val logoUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("organization_logo_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("organization_logo_updated"))
            val localBanner = cursor.getString(cursor.getColumnIndexOrThrow("organization_banner_file"))
            val localLogo = cursor.getString(cursor.getColumnIndexOrThrow("organization_logo_file"))
            
            val site = Site(url, username, password)
            val lots = getLotsForSite(id, url)
            
            results.add(id to OrganizationConfig(
                site = site,
                name = name,
                bannerUrl = resolveUrl(url, bannerPath),
                logoUrl = resolveUrl(url, logoPath),
                bannerPath = bannerPath,
                logoPath = logoPath,
                color = color,
                lots = lots,
                lastUpdated = lastUpdated,
                bannerUpdated = bannerUpdated,
                logoUpdated = logoUpdated,
                localBannerFile = localBanner,
                localLogoFile = localLogo
            ))
        }
        cursor.close()
        return results
    }

    private fun resolveUrl(baseUrl: String, path: String?): String? {
        if (path == null || path.isBlank()) return null
        if (path.startsWith("http://") || path.startsWith("https://")) return path
        val base = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return base + path.removePrefix("/")
    }

    private fun getLotsForSite(siteId: Int, siteUrl: String): List<ParkingLot> {
        val db = readableDatabase
        val cursor = db.query("parking_lots", null, "site_id=?", arrayOf(siteId.toString()), null, null, null)
        val lots = mutableListOf<ParkingLot>()
        while (cursor.moveToNext()) {
            val name = cursor.getString(cursor.getColumnIndexOrThrow("name"))
            val allowedPath = cursor.getString(cursor.getColumnIndexOrThrow("allowed_list"))
            val visitorPath = cursor.getString(cursor.getColumnIndexOrThrow("visitor_list"))
            val watchedPath = cursor.getString(cursor.getColumnIndexOrThrow("watched_list"))
            val logoPath = cursor.getString(cursor.getColumnIndexOrThrow("lot_logo"))
            
            lots.add(ParkingLot(
                name = name,
                allowedListUrl = resolveUrl(siteUrl, allowedPath)!!,
                visitorListUrl = resolveUrl(siteUrl, visitorPath)!!,
                watchedListUrl = resolveUrl(siteUrl, watchedPath),
                logoUrl = resolveUrl(siteUrl, logoPath),
                allowedPath = allowedPath,
                visitorPath = visitorPath,
                watchedPath = watchedPath,
                logoPath = logoPath,
                color = cursor.getString(cursor.getColumnIndexOrThrow("color")),
                allowedUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("allowed_list_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("allowed_list_updated")),
                visitorUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("visitor_list_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("visitor_list_updated")),
                watchedUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("watched_list_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("watched_list_updated")),
                logoUpdated = if (cursor.isNull(cursor.getColumnIndexOrThrow("lot_logo_updated"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("lot_logo_updated")),
                localAllowedFile = cursor.getString(cursor.getColumnIndexOrThrow("local_allowed_file")),
                localVisitorFile = cursor.getString(cursor.getColumnIndexOrThrow("local_visitor_file")),
                localWatchedFile = cursor.getString(cursor.getColumnIndexOrThrow("local_watched_file")),
                localLogoFile = cursor.getString(cursor.getColumnIndexOrThrow("local_logo_file"))
            ))
        }
        cursor.close()
        return lots
    }

    fun deleteSite(id: Int) {
        writableDatabase.delete("lot_management", "id=?", arrayOf(id.toString()))
    }
    
    fun updateSiteByUrl(site: Site, config: OrganizationConfig) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("username", site.username)
                put("password", site.password)
                put("organization_name", config.name)
                put("organization_color", config.color)
                put("organization_banner", config.bannerPath)
                put("organization_logo", config.logoPath)
                put("last_updated", config.lastUpdated)
                put("organization_banner_updated", config.bannerUpdated)
                put("organization_logo_updated", config.logoUpdated)
                put("organization_banner_file", config.localBannerFile)
                put("organization_logo_file", config.localLogoFile)
            }
            db.update("lot_management", values, "url=?", arrayOf(site.url))
            
            val cursor = db.query("lot_management", arrayOf("id"), "url=?", arrayOf(site.url), null, null, null)
            if (cursor.moveToFirst()) {
                val siteId = cursor.getInt(0)
                db.delete("parking_lots", "site_id=?", arrayOf(siteId.toString()))
                config.lots.forEach { lot ->
                    val lotValues = ContentValues().apply {
                        put("site_id", siteId)
                        put("name", lot.name)
                        put("allowed_list", lot.allowedPath)
                        put("visitor_list", lot.visitorPath)
                        put("watched_list", lot.watchedPath)
                        put("lot_logo", lot.logoPath)
                        put("color", lot.color)
                        put("allowed_list_updated", lot.allowedUpdated)
                        put("visitor_list_updated", lot.visitorUpdated)
                        put("watched_list_updated", lot.watchedUpdated)
                        put("lot_logo_updated", lot.logoUpdated)
                        put("local_allowed_file", lot.localAllowedFile)
                        put("local_visitor_file", lot.localVisitorFile)
                        put("local_watched_file", lot.localWatchedFile)
                        put("local_logo_file", lot.localLogoFile)
                    }
                    db.insert("parking_lots", null, lotValues)
                }
            }
            cursor.close()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateConfigOnly(url: String, config: OrganizationConfig) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put("organization_name", config.name)
                put("organization_color", config.color)
                put("organization_banner", config.bannerPath)
                put("organization_logo", config.logoPath)
                put("last_updated", config.lastUpdated)
                put("organization_banner_updated", config.bannerUpdated)
                put("organization_logo_updated", config.logoUpdated)
                put("organization_banner_file", config.localBannerFile)
                put("organization_logo_file", config.localLogoFile)
            }
            db.update("lot_management", values, "url=?", arrayOf(url))
            
            val cursor = db.query("lot_management", arrayOf("id"), "url=?", arrayOf(url), null, null, null)
            if (cursor.moveToFirst()) {
                val siteId = cursor.getInt(0)
                db.delete("parking_lots", "site_id=?", arrayOf(siteId.toString()))
                config.lots.forEach { lot ->
                    val lotValues = ContentValues().apply {
                        put("site_id", siteId)
                        put("name", lot.name)
                        put("allowed_list", lot.allowedPath)
                        put("visitor_list", lot.visitorPath)
                        put("watched_list", lot.watchedPath)
                        put("lot_logo", lot.logoPath)
                        put("color", lot.color)
                        put("allowed_list_updated", lot.allowedUpdated)
                        put("visitor_list_updated", lot.visitorUpdated)
                        put("watched_list_updated", lot.watchedUpdated)
                        put("lot_logo_updated", lot.logoUpdated)
                        put("local_allowed_file", lot.localAllowedFile)
                        put("local_visitor_file", lot.localVisitorFile)
                        put("local_watched_file", lot.localWatchedFile)
                        put("local_logo_file", lot.localLogoFile)
                    }
                    db.insert("parking_lots", null, lotValues)
                }
            }
            cursor.close()
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}
