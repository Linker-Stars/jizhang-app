package com.liuchang.jizhang.data.export

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.liuchang.jizhang.data.Tx
import com.liuchang.jizhang.data.db.TransactionWithCategory
import com.liuchang.jizhang.util.DateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CsvExporter {

    /** UTF-8 BOM：不带的话 Excel 打开中文表头是乱码 */
    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
    private val fileStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA)

    /** @return 成功返回显示给用户的文件名/完整路径，失败返回 null */
    suspend fun export(context: Context, rows: List<TransactionWithCategory>): String? =
        withContext(Dispatchers.IO) {
            val fileName = "钞能力账单_" + fileStamp.format(Date()) + ".csv"
            val csv = buildCsv(rows)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    writeViaMediaStore(context, fileName, csv)
                    fileName
                } else {
                    writeToAppDir(context, fileName, csv)
                }
            } catch (e: Exception) {
                null
            }
        }

    private fun buildCsv(rows: List<TransactionWithCategory>): ByteArray {
        val sb = StringBuilder()
        sb.appendLine("日期时间,类型,分类,金额(元),备注")
        for (r in rows) {
            sb.append(escape(DateUtils.formatDateTime(r.date))).append(',')
            sb.append(escape(if (r.type == Tx.INCOME) "收入" else "支出")).append(',')
            sb.append(escape(r.categoryName)).append(',')
            sb.append(String.format(Locale.CHINA, "%.2f", r.amountCents / 100.0)).append(',')
            sb.append(escape(r.note)).append('\n')
        }
        return sb.toString().toByteArray(Charsets.UTF_8)
    }

    /** CSV 字段转义：含逗号/引号/换行时加引号包裹，内部引号翻倍 */
    private fun escape(field: String): String {
        val needsQuote = field.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuote) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }

    /** API 29+：经 MediaStore 写入公共下载目录（IS_PENDING 流程） */
    private fun writeViaMediaStore(context: Context, fileName: String, csv: ByteArray) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "text/csv")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("MediaStore insert failed")
        resolver.openOutputStream(uri)?.use { os ->
            os.write(BOM)
            os.write(csv)
        } ?: throw IllegalStateException("openOutputStream failed")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }

    /** API < 29：应用专属外部目录，无需权限，返回完整路径 */
    private fun writeToAppDir(context: Context, fileName: String, csv: ByteArray): String {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        val file = File(dir, fileName)
        file.outputStream().use { os ->
            os.write(BOM)
            os.write(csv)
        }
        return file.absolutePath
    }
}
