package com.hanfastolfe.parked

import com.hanfastolfe.parked.io.encodings.BOMUtils
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

object NetworkClient {
    private val client = OkHttpClient()

    sealed class NetworkResult {
        data class Success(val content: String) : NetworkResult()
        data class Failure(val message: String) : NetworkResult()
    }

    fun fetchFile(url: String, site: Site? = null): NetworkResult {
        val trimmedUrl = url.trim().replace(" ", "")
        val requestBuilder = try {
            Request.Builder().url(trimmedUrl)
        } catch (e: IllegalArgumentException) {
            return NetworkResult.Failure("Invalid URL format: ${e.message}")
        }
        
        if (site != null) {
            val credential = Credentials.basic(site.username, site.password)
            requestBuilder.header("Authorization", credential)
        }

        return try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return NetworkResult.Failure("Server returned code ${response.code}: ${response.message}")
                }
                
                val source = response.body.source()
                NetworkResult.Success(BOMUtils.decodeWithBom(source))
            }
        } catch (e: IOException) {
            NetworkResult.Failure("Network error: ${e.message}")
        } catch (e: Exception) {
            NetworkResult.Failure("Unexpected error: ${e.message}")
        }
    }

    data class FileMetadata(val contentLength: Long, val lastModified: String?)

    fun fetchMetadata(url: String, site: Site? = null): FileMetadata? {
        val trimmedUrl = url.trim().replace(" ", "")
        val requestBuilder = try {
            Request.Builder().url(trimmedUrl).head()
        } catch (e: IllegalArgumentException) {
            return null
        }

        if (site != null) {
            val credential = Credentials.basic(site.username, site.password)
            requestBuilder.header("Authorization", credential)
        }

        return try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val contentLength = response.header("Content-Length")?.toLongOrNull() ?: -1L
                val lastModified = response.header("Last-Modified")
                FileMetadata(contentLength, lastModified)
            }
        } catch (e: Exception) {
            null
        }
    }

    fun downloadImage(url: String, site: Site?, destinationFile: File): Boolean {
        val trimmedUrl = url.trim().replace(" ", "")
        val requestBuilder = try {
            Request.Builder().url(trimmedUrl)
        } catch (e: IllegalArgumentException) {
            return false
        }

        if (site != null) {
            val credential = Credentials.basic(site.username, site.password)
            requestBuilder.header("Authorization", credential)
        }

        return try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) return false
                response.body.byteStream().use { input ->
                    FileOutputStream(destinationFile).use { output ->
                        input.copyTo(output)
                    }
                }
                true
            }
        } catch (e: Exception) {
            false
        }
    }
}
