package com.example.okxkelly.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.core.content.FileProvider
import com.example.okxkelly.data.Backup
import com.example.okxkelly.data.model.Trade
import com.example.okxkelly.domain.PaperSession
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Closed trades, oldest first, with prices and ratios unrounded so a spreadsheet can recompute them. */
internal fun tradesCsv(session: PaperSession): String = buildString {
    val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    fun cell(millis: Long?) = millis?.let { time.format(Date(it)) }.orEmpty()
    append("pair,bar,strategy,entry_time,entry_price,exit_time,exit_price,net_percent,won\n")
    session.trades.asReversed().forEach { trade: Trade ->
        append(
            listOf(
                session.instId, session.bar, session.strategy.name, cell(trade.entryTime), trade.entryPrice,
                cell(trade.exitTime), trade.exitPrice ?: "", trade.profitRatio?.times(100) ?: "", trade.won ?: ""
            ).joinToString(",")
        )
        append('\n')
    }
}

/** Hands files to the Android share sheet. Call the write functions off the main thread. */
internal object Sharing {
    fun writeCsv(context: Context, session: PaperSession): File =
        file(context, "${session.instId}-${session.bar}-${session.id}.csv").apply { writeText(tradesCsv(session)) }

    fun writeImage(context: Context, session: PaperSession, image: Bitmap): File =
        file(context, "${session.instId}-${session.bar}-${session.id}.png").apply {
            outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }

    fun writeBackup(context: Context, backup: Backup): File =
        file(context, "kelly-quant-${SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())}.json").apply { writeText(backup.toJson()) }

    fun open(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, null))
    }

    private fun file(context: Context, name: String) = File(File(context.cacheDir, "shared").apply { mkdirs() }, name)
}
