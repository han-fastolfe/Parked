package com.hanfastolfe.parked

import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.BufferedSource
import okio.ByteString.Companion.decodeHex
import okio.buffer
import okio.source
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

object NetworkClient {
    private val client = OkHttpClient()

    private val BOM_UTF_8 = "EFBBBF".decodeHex()
    private val BOM_UTF_16_BE = "FEFF".decodeHex()
    private val BOM_UTF_16_LE = "FFFE".decodeHex()
    private val BOM_UTF_32_BE = "0000FEFF".decodeHex()
    private val BOM_UTF_32_LE = "FFFE0000".decodeHex()

    sealed class NetworkResult {
        data class Success(val content: String) : NetworkResult()
        data class Failure(val message: String) : NetworkResult()
    }

    private fun decodeWithBom(source: BufferedSource): String {
        if (source.rangeEquals(0, BOM_UTF_32_BE)) {
            source.skip(BOM_UTF_32_BE.size.toLong())
            return source.readString(Charset.forName("UTF-32BE"))
        }
        if (source.rangeEquals(0, BOM_UTF_32_LE)) {
            source.skip(BOM_UTF_32_LE.size.toLong())
            return source.readString(Charset.forName("UTF-32LE"))
        }
        if (source.rangeEquals(0, BOM_UTF_16_BE)) {
            source.skip(BOM_UTF_16_BE.size.toLong())
            return source.readString(StandardCharsets.UTF_16BE)
        }
        if (source.rangeEquals(0, BOM_UTF_16_LE)) {
            source.skip(BOM_UTF_16_LE.size.toLong())
            return source.readString(StandardCharsets.UTF_16LE)
        }
        if (source.rangeEquals(0, BOM_UTF_8)) {
            source.skip(BOM_UTF_8.size.toLong())
            return source.readString(StandardCharsets.UTF_8)
        }
        
        return source.readString(StandardCharsets.UTF_8)
    }

    fun readFileWithBom(file: File): String? {
        return try {
            FileInputStream(file).source().buffer().use { source ->
                decodeWithBom(source)
            }
        } catch (e: Exception) {
            null
        }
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
                NetworkResult.Success(decodeWithBom(source))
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
