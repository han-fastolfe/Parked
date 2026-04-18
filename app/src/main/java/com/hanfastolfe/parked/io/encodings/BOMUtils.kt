package com.hanfastolfe.parked.io.encodings

import okio.BufferedSource
import okio.ByteString.Companion.decodeHex
import okio.buffer
import okio.source
import java.io.File
import java.io.FileInputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

object BOMUtils {
    private val BOM_UTF_8 = "EFBBBF".decodeHex()
    private val BOM_UTF_16_BE = "FEFF".decodeHex()
    private val BOM_UTF_16_LE = "FFFE".decodeHex()
    private val BOM_UTF_32_BE = "0000FEFF".decodeHex()
    private val BOM_UTF_32_LE = "FFFE0000".decodeHex()

    fun decodeWithBom(source: BufferedSource): String {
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
}
