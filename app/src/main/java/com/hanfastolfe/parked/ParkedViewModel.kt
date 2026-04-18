package com.hanfastolfe.parked

import android.app.Application
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hanfastolfe.parked.io.encodings.BOMUtils
import com.hanfastolfe.parked.config.IniParser
import com.hanfastolfe.parked.config.HcnParser
import com.hanfastolfe.parked.config.CsvParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.*

class ParkedViewModel(application: Application) : AndroidViewModel(application) {
    private val dbHelper = DatabaseHelper(application)
    private val context = application.applicationContext
    
    val sites = mutableStateListOf<Pair<Int, Site>>()
    val organizations = mutableStateListOf<OrganizationConfig>()
    val isLoading = mutableStateOf(false)
    val isInitialLoading = mutableStateOf(true)
    val lastUpdated = mutableStateOf<Long?>(null)
    val lastRefreshSuccess = mutableStateOf<Boolean?>(null)
    val lastSearchResults = mutableStateListOf<MatchedPlate>()

    private val httpDateFormat = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss z", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("GMT")
    }

    init {
        loadSitesFromDatabase()
    }

    private fun loadSitesFromDatabase() {
        viewModelScope.launch {
            isInitialLoading.value = true
            val dbData = withContext(Dispatchers.IO) {
                dbHelper.getAllSitesWithConfig()
            }
            
            sites.clear()
            organizations.clear()
            
            dbData.forEach { (id, config) ->
                sites.add(id to config.site)
                organizations.add(config)
            }
            
            isInitialLoading.value = false
        }
    }

    private fun String.sha3_256(): String {
        return try {
            val digest = MessageDigest.getInstance("SHA3-256")
            val hash = digest.digest(this.toByteArray())
            hash.joinToString("") { "%02x".format(it) }
        } catch (e: Exception) {
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                val hash = digest.digest(this.toByteArray())
                hash.joinToString("") { "%02x".format(it) }
            } catch (e: Exception) {
                this.hashCode().toString()
            }
        }
    }

    private fun getCacheFileName(url: String, originalPath: String): String {
        val hash = url.sha3_256()
        val fileName = originalPath.substringAfterLast('/')
        return "$hash-$fileName"
    }

    suspend fun updateExistingSite(site: Site): String? {
        val confUrl = if (site.url.endsWith("/")) "${site.url}parked.conf" else "${site.url}/parked.conf"
        val iniUrl = if (site.url.endsWith("/")) "${site.url}config.ini" else "${site.url}/config.ini"
        val existingConfig = organizations.find { it.site.url == site.url }
        
        // Try parked.conf first
        val metadataConf = withContext(Dispatchers.IO) { NetworkClient.fetchMetadata(confUrl, site) }
        val remoteLastModifiedConf = metadataConf?.lastModified?.let {
            try { httpDateFormat.parse(it)?.time } catch (e: Exception) { null }
        }

        if (existingConfig != null && remoteLastModifiedConf != null && existingConfig.lastUpdated == remoteLastModifiedConf) {
            val updatedConfig = downloadAssets(existingConfig)
            withContext(Dispatchers.IO) {
                dbHelper.updateSiteByUrl(site, updatedConfig)
            }
            loadSitesFromDatabase()
            return null
        }

        val resultConf = withContext(Dispatchers.IO) { NetworkClient.fetchFile(confUrl, site) }
        if (resultConf is NetworkClient.NetworkResult.Success) {
            val parsedConfig = HcnParser.parse(resultConf.content, site)
            if (parsedConfig != null) {
                val configWithTimestamp = parsedConfig.copy(lastUpdated = remoteLastModifiedConf ?: System.currentTimeMillis())
                val config = downloadAssets(configWithTimestamp)
                withContext(Dispatchers.IO) {
                    dbHelper.updateSiteByUrl(site, config)
                }
                loadSitesFromDatabase()
                return null
            }
        }

        // Fallback to config.ini
        val metadataIni = withContext(Dispatchers.IO) { NetworkClient.fetchMetadata(iniUrl, site) }
        val remoteLastModifiedIni = metadataIni?.lastModified?.let {
            try { httpDateFormat.parse(it)?.time } catch (e: Exception) { null }
        }

        return when (val resultIni = withContext(Dispatchers.IO) { NetworkClient.fetchFile(iniUrl, site) }) {
            is NetworkClient.NetworkResult.Success -> {
                val parsedConfig = IniParser.parse(resultIni.content, site) ?: return "Failed to parse configuration"
                val configWithTimestamp = parsedConfig.copy(lastUpdated = remoteLastModifiedIni ?: System.currentTimeMillis())
                val config = downloadAssets(configWithTimestamp)
                withContext(Dispatchers.IO) {
                    dbHelper.updateSiteByUrl(site, config)
                }
                loadSitesFromDatabase()
                null
            }
            is NetworkClient.NetworkResult.Failure -> resultIni.message
        }
    }

    suspend fun tryAddSite(site: Site): String? {
        val sanitizedUrl = site.url.trim().replace(" ", "")
        val confUrl = if (sanitizedUrl.endsWith("/")) "${sanitizedUrl}parked.conf" else "$sanitizedUrl/parked.conf"
        val iniUrl = if (sanitizedUrl.endsWith("/")) "${sanitizedUrl}config.ini" else "$sanitizedUrl/config.ini"

        // Try parked.conf first
        val metadataConf = withContext(Dispatchers.IO) { NetworkClient.fetchMetadata(confUrl, site) }
        val remoteLastModifiedConf = metadataConf?.lastModified?.let {
            try { httpDateFormat.parse(it)?.time } catch (e: Exception) { null }
        }

        val resultConf = withContext(Dispatchers.IO) { NetworkClient.fetchFile(confUrl, site) }
        if (resultConf is NetworkClient.NetworkResult.Success) {
            val parsedConfig = HcnParser.parse(resultConf.content, site)
            if (parsedConfig != null) {
                val configWithTimestamp = parsedConfig.copy(lastUpdated = remoteLastModifiedConf ?: System.currentTimeMillis())
                val config = downloadAssets(configWithTimestamp)
                withContext(Dispatchers.IO) {
                    dbHelper.insertSite(site, config)
                }
                loadSitesFromDatabase()
                return null
            }
        }

        // Fallback to config.ini
        val metadataIni = withContext(Dispatchers.IO) { NetworkClient.fetchMetadata(iniUrl, site) }
        val remoteLastModifiedIni = metadataIni?.lastModified?.let {
            try { httpDateFormat.parse(it)?.time } catch (e: Exception) { null }
        }

        return when (val resultIni = withContext(Dispatchers.IO) { NetworkClient.fetchFile(iniUrl, site) }) {
            is NetworkClient.NetworkResult.Success -> {
                val parsedConfig = IniParser.parse(resultIni.content, site) ?: return "Failed to parse configuration"
                val configWithTimestamp = parsedConfig.copy(lastUpdated = remoteLastModifiedIni ?: System.currentTimeMillis())
                val config = downloadAssets(configWithTimestamp)
                withContext(Dispatchers.IO) {
                    dbHelper.insertSite(site, config)
                }
                loadSitesFromDatabase()
                null
            }
            is NetworkClient.NetworkResult.Failure -> resultIni.message
        }
    }

    private suspend fun downloadAssets(config: OrganizationConfig): OrganizationConfig {
        return withContext(Dispatchers.IO) {
            var updatedBannerFile = config.localBannerFile
            val updatedBannerUpdated = config.bannerUrl?.let { url ->
                val fileName = getCacheFileName(url, config.bannerPath!!)
                val file = File(context.filesDir, fileName)
                updatedBannerFile = fileName
                val metadata = NetworkClient.fetchMetadata(url, config.site)
                if (file.exists() && metadata != null && file.length() == metadata.contentLength) {
                    config.bannerUpdated
                } else {
                    if (NetworkClient.downloadImage(url, config.site, file)) System.currentTimeMillis() else config.bannerUpdated
                }
            }
            
            var updatedLogoFile = config.localLogoFile
            val updatedLogoUpdated = config.logoUrl?.let { url ->
                val fileName = getCacheFileName(url, config.logoPath!!)
                val file = File(context.filesDir, fileName)
                updatedLogoFile = fileName
                val metadata = NetworkClient.fetchMetadata(url, config.site)
                if (file.exists() && metadata != null && file.length() == metadata.contentLength) {
                    config.logoUpdated
                } else {
                    if (NetworkClient.downloadImage(url, config.site, file)) System.currentTimeMillis() else config.logoUpdated
                }
            }
            
            val updatedLots = config.lots.map { lot ->
                var lotLogoFile = lot.localLogoFile
                val lotLogoUpdated = lot.logoUrl?.let { url ->
                    val fileName = getCacheFileName(url, lot.logoPath!!)
                    val file = File(context.filesDir, fileName)
                    lotLogoFile = fileName
                    val metadata = NetworkClient.fetchMetadata(url, config.site)
                    if (file.exists() && metadata != null && file.length() == metadata.contentLength) {
                        lot.logoUpdated
                    } else {
                        if (NetworkClient.downloadImage(url, config.site, file)) System.currentTimeMillis() else lot.logoUpdated
                    }
                }
                
                var allowedFile = lot.localAllowedFile
                val allowedUpdated = lot.allowedListUrl.let { url ->
                    val fileName = getCacheFileName(url, lot.allowedPath)
                    val file = File(context.filesDir, fileName)
                    allowedFile = fileName
                    val metadata = NetworkClient.fetchMetadata(url, config.site)
                    if (file.exists() && metadata != null && file.length() == metadata.contentLength) {
                        lot.allowedUpdated
                    } else {
                        if (NetworkClient.downloadImage(url, config.site, file)) System.currentTimeMillis() else lot.allowedUpdated
                    }
                }

                var visitorFile = lot.localVisitorFile
                val visitorUpdated = lot.visitorListUrl.let { url ->
                    val fileName = getCacheFileName(url, lot.visitorPath)
                    val file = File(context.filesDir, fileName)
                    visitorFile = fileName
                    val metadata = NetworkClient.fetchMetadata(url, config.site)
                    if (file.exists() && metadata != null && file.length() == metadata.contentLength) {
                        lot.visitorUpdated
                    } else {
                        if (NetworkClient.downloadImage(url, config.site, file)) System.currentTimeMillis() else lot.visitorUpdated
                    }
                }

                var watchedFile = lot.localWatchedFile
                val watchedUpdated = lot.watchedListUrl?.let { url ->
                    val fileName = getCacheFileName(url, lot.watchedPath!!)
                    val file = File(context.filesDir, fileName)
                    watchedFile = fileName
                    val metadata = NetworkClient.fetchMetadata(url, config.site)
                    if (file.exists() && metadata != null && file.length() == metadata.contentLength) {
                        lot.watchedUpdated
                    } else {
                        if (NetworkClient.downloadImage(url, config.site, file)) System.currentTimeMillis() else lot.watchedUpdated
                    }
                }

                lot.copy(
                    allowedUpdated = allowedUpdated,
                    visitorUpdated = visitorUpdated,
                    watchedUpdated = watchedUpdated,
                    logoUpdated = lotLogoUpdated,
                    localAllowedFile = allowedFile,
                    localVisitorFile = visitorFile,
                    localWatchedFile = watchedFile,
                    localLogoFile = lotLogoFile
                )
            }

            config.copy(
                bannerUpdated = updatedBannerUpdated,
                logoUpdated = updatedLogoUpdated,
                lots = updatedLots,
                localBannerFile = updatedBannerFile,
                localLogoFile = updatedLogoFile
            )
        }
    }

    fun refreshSingleSite(site: Site) {
        viewModelScope.launch {
            isLoading.value = true
            val success = refreshSiteInternal(site)
            if (success) {
                lastUpdated.value = System.currentTimeMillis()
            }
            isLoading.value = false
        }
    }
    
    fun deleteSite(id: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            dbHelper.deleteSite(id)
            withContext(Dispatchers.Main) {
                loadSitesFromDatabase()
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            isLoading.value = true
            val results = sites.map { (_, site) ->
                async { refreshSiteInternal(site) }
            }.awaitAll()
            
            val allSuccess = results.all { it }
            lastRefreshSuccess.value = if (sites.isEmpty()) null else allSuccess
            lastUpdated.value = if (sites.isEmpty()) null else System.currentTimeMillis()
            isLoading.value = false
        }
    }

    private suspend fun refreshSiteInternal(site: Site): Boolean {
        val confUrl = if (site.url.endsWith("/")) "${site.url}parked.conf" else "${site.url}/parked.conf"
        val iniUrl = if (site.url.endsWith("/")) "${site.url}config.ini" else "${site.url}/config.ini"
        val existingConfig = organizations.find { it.site.url == site.url }
        
        // Try parked.conf first
        val metadataConf = withContext(Dispatchers.IO) { NetworkClient.fetchMetadata(confUrl, site) }
        val remoteLastModifiedConf = metadataConf?.lastModified?.let {
            try { httpDateFormat.parse(it)?.time } catch (e: Exception) { null }
        }

        if (existingConfig != null && remoteLastModifiedConf != null && existingConfig.lastUpdated == remoteLastModifiedConf) {
            val updatedConfig = downloadAssets(existingConfig)
            withContext(Dispatchers.IO) {
                dbHelper.updateConfigOnly(site.url, updatedConfig)
            }
            withContext(Dispatchers.Main) {
                val index = organizations.indexOfFirst { it.site.url == site.url }
                if (index != -1) {
                    organizations[index] = updatedConfig
                }
            }
            return true
        }

        val resultConf = withContext(Dispatchers.IO) { NetworkClient.fetchFile(confUrl, site) }
        if (resultConf is NetworkClient.NetworkResult.Success) {
            val parsedConfig = HcnParser.parse(resultConf.content, site)
            if (parsedConfig != null) {
                val configWithTimestamp = parsedConfig.copy(lastUpdated = remoteLastModifiedConf ?: System.currentTimeMillis())
                val config = downloadAssets(configWithTimestamp)
                withContext(Dispatchers.IO) {
                    dbHelper.updateConfigOnly(site.url, config)
                }
                withContext(Dispatchers.Main) {
                    val index = organizations.indexOfFirst { it.site.url == site.url }
                    if (index != -1) {
                        organizations[index] = config
                    } else {
                        organizations.add(config)
                    }
                }
                return true
            }
        }

        // Fallback to config.ini
        val metadataIni = withContext(Dispatchers.IO) { NetworkClient.fetchMetadata(iniUrl, site) }
        val remoteLastModifiedIni = metadataIni?.lastModified?.let {
            try { httpDateFormat.parse(it)?.time } catch (e: Exception) { null }
        }

        val resultIni = withContext(Dispatchers.IO) { NetworkClient.fetchFile(iniUrl, site) }
        
        return when (resultIni) {
            is NetworkClient.NetworkResult.Success -> {
                val parsedConfig = IniParser.parse(resultIni.content, site) ?: return false
                val configWithTimestamp = parsedConfig.copy(lastUpdated = remoteLastModifiedIni ?: System.currentTimeMillis())
                val config = downloadAssets(configWithTimestamp)
                withContext(Dispatchers.IO) {
                    dbHelper.updateConfigOnly(site.url, config)
                }
                withContext(Dispatchers.Main) {
                    val index = organizations.indexOfFirst { it.site.url == site.url }
                    if (index != -1) {
                        organizations[index] = config
                    } else {
                        organizations.add(config)
                    }
                }
                true
            }
            is NetworkClient.NetworkResult.Failure -> false
        }
    }

    suspend fun fetchAllowedPlates(lot: ParkingLot, site: Site): List<AllowedPlate> {
        return withContext(Dispatchers.IO) {
            val fileName = lot.localAllowedFile ?: getCacheFileName(lot.allowedListUrl, lot.allowedPath)
            val file = File(context.filesDir, fileName)
            val content = if (file.exists()) {
                BOMUtils.readFileWithBom(file)
            } else null
            if (content != null) {
                CsvParser.parseAllowed(content)
            } else {
                when (val result = NetworkClient.fetchFile(lot.allowedListUrl, site)) {
                    is NetworkClient.NetworkResult.Success -> CsvParser.parseAllowed(result.content)
                    else -> emptyList()
                }
            }
        }
    }

    suspend fun fetchVisitorPlates(lot: ParkingLot, site: Site): List<VisitorPlate> {
        return withContext(Dispatchers.IO) {
            val fileName = lot.localVisitorFile ?: getCacheFileName(lot.visitorListUrl, lot.visitorPath)
            val file = File(context.filesDir, fileName)
            val content = if (file.exists()) BOMUtils.readFileWithBom(file) else null
            if (content != null) {
                CsvParser.parseVisitors(content)
            } else {
                when (val result = NetworkClient.fetchFile(lot.visitorListUrl, site)) {
                    is NetworkClient.NetworkResult.Success -> CsvParser.parseVisitors(result.content)
                    else -> emptyList()
                }
            }
        }
    }

    suspend fun fetchWatchedPlates(lot: ParkingLot, site: Site): List<AllowedPlate> {
        val url = lot.watchedListUrl ?: return emptyList()
        return withContext(Dispatchers.IO) {
            val fileName = lot.localWatchedFile ?: getCacheFileName(url, lot.watchedPath!!)
            val file = File(context.filesDir, fileName)
            val content = if (file.exists()) BOMUtils.readFileWithBom(file) else null
            if (content != null) {
                CsvParser.parseAllowed(content)
            } else {
                when (val result = NetworkClient.fetchFile(url, site)) {
                    is NetworkClient.NetworkResult.Success -> CsvParser.parseAllowed(result.content)
                    else -> emptyList()
                }
            }
        }
    }

    fun getLocalFile(fileName: String?, subDir: String? = null): File? {
        if (fileName == null) return null
        val directory = if (subDir != null) File(context.filesDir, subDir) else context.filesDir
        if (!directory.exists()) directory.mkdirs()
        return File(directory, fileName)
    }

    fun getLocalFileIfDownloaded(fileName: String?, subDir: String? = null): File? {
        val file = getLocalFile(fileName, subDir)
        return if (file?.exists() == true) file else null
    }
}
