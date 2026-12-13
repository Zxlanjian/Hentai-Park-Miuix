package com.hentaipark.hentai_park.miuix.data

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 本地章节导出：CBZ（zip）与 PDF。 */
class ExportService(@Suppress("unused") private val context: Context) {

    fun exportCbz(files: List<File>, output: OutputStream): Int {
        require(files.isNotEmpty()) { "没有可导出的图片" }
        ZipOutputStream(output.buffered()).use { zip ->
            files.forEachIndexed { index, file ->
                val name = "%04d.%s".format(index + 1, file.extension.lowercase().ifBlank { "jpg" })
                zip.putNextEntry(ZipEntry(name))
                file.inputStream().use { input -> input.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return files.size
    }

    fun exportPdf(files: List<File>, output: OutputStream): Int {
        require(files.isNotEmpty()) { "没有可导出的图片" }
        val document = PdfDocument()
        var pages = 0
        try {
            files.forEach { file ->
                val bitmap = BitmapFactory.decodeFile(file.absolutePath)
                if (bitmap != null) {
                    val info = PdfDocument.PageInfo.Builder(bitmap.width, bitmap.height, pages + 1).create()
                    val page = document.startPage(info)
                    page.canvas.drawBitmap(bitmap, 0f, 0f, null)
                    document.finishPage(page)
                    bitmap.recycle()
                    pages++
                }
            }
            if (pages == 0) error("图片解码失败")
            document.writeTo(output)
        } finally {
            document.close()
        }
        return pages
    }
}
