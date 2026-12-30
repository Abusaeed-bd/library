package io.github.abusaeedbd.library

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.app.NotificationCompat
import androidx.core.content.res.ResourcesCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit

fun qrMatrix(text: String): BitMatrix =
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 2))

/* ---------- Printing QR labels: A4, five to a row ---------- */
fun labelsPdf(ctx: Context, books: List<Book>): ByteArray {
    val cols = 5; val rows = 6; val m = 28f; val w = (595 - 2 * m) / cols; val h = (842 - 2 * m) / rows
    val bold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(ctx, R.font.baloo_bold); textSize = 9f; textAlign = Paint.Align.CENTER }
    val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(ctx, R.font.baloo_medium); textSize = 8f; textAlign = Paint.Align.CENTER }
    val ink = Paint().apply { color = Color.BLACK }
    val cut = Paint().apply { color = Color.GRAY; style = Paint.Style.STROKE; strokeWidth = .5f; pathEffect = android.graphics.DashPathEffect(floatArrayOf(3f, 3f), 0f) }
    val pdf = PdfDocument()
    books.chunked(cols * rows).forEachIndexed { n, part ->
        val p = pdf.startPage(PdfDocument.PageInfo.Builder(595, 842, n + 1).create())
        part.forEachIndexed { i, b ->
            val x = m + i % cols * w; val y = m + i / cols * h; val q = qrMatrix(b.link); val side = 80f; val s = side / q.width
            p.canvas.drawRect(x, y, x + w, y + h, cut)
            for (a in 0 until q.width) for (c in 0 until q.height) if (q[a, c]) p.canvas.drawRect(RectF(x + (w - side) / 2 + a * s, y + 6 + c * s, x + (w - side) / 2 + (a + 1) * s + .05f, y + 6 + (c + 1) * s + .05f), ink)
            p.canvas.drawText(TextUtils.ellipsize(b.title, bold, w - 8, TextUtils.TruncateAt.END).toString(), x + w / 2, y + side + 20, bold)
            p.canvas.drawText(TextUtils.ellipsize(listOfNotNull(b.code, b.shelf).joinToString(" · "), small, w - 8, TextUtils.TruncateAt.END).toString(), x + w / 2, y + side + 33, small)
        }
        pdf.finishPage(p)
    }
    return ByteArrayOutputStream().also { pdf.writeTo(it); pdf.close() }.toByteArray()
}

fun printLabels(ctx: Context, books: List<Book>) {
    val pdf = labelsPdf(ctx, books)
    val adapter = object : PrintDocumentAdapter() {
        override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) =
            cb.onLayoutFinished(PrintDocumentInfo.Builder("library-labels.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount((books.size + 29) / 30).build(), old != new)
        override fun onWrite(pages: Array<out PageRange>?, out: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
            try { FileOutputStream(out.fileDescriptor).use { it.write(pdf) }; cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) } catch (e: Exception) { cb.onWriteFailed(e.message) }
        }
    }
    (ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager).print("library-labels", adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
}

/* ---------- Reminders for lent books ---------- */
class DueWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result { remind(applicationContext); return Result.success() }
}

fun scheduleReminders(ctx: Context) = WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("due", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<DueWorker>(1, TimeUnit.DAYS).build())

fun remind(ctx: Context): Int {
    val (me, books) = Store(ctx).loadList() ?: return 0
    if (!me.owner) return 0
    val nm = ctx.getSystemService(NotificationManager::class.java)
    if (!nm.areNotificationsEnabled()) return 0
    Lang.code = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("lang", "bn")!!
    nm.createNotificationChannel(NotificationChannel("due", t("Loan reminders"), NotificationManager.IMPORTANCE_DEFAULT))
    val tomorrow = LocalDate.now().plusDays(1).toString()
    val due = books.filter { it.out && it.due != null && it.due <= tomorrow }
    due.forEach { b ->
        val open = Intent(Intent.ACTION_VIEW, Uri.parse(b.link), ctx, MainActivity::class.java)
        nm.notify(b.id, 1, NotificationCompat.Builder(ctx, "due").setSmallIcon(R.drawable.ic_note).setColor(0xFFCF4147.toInt())
            .setContentTitle(t("Book due back")).setContentText(t("{a} should return \"{b}\"").replace("{a}", b.borrower ?: t("Someone")).replace("{b}", b.title))
            .setContentIntent(PendingIntent.getActivity(ctx, b.id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).setAutoCancel(true).build())
    }
    return due.size
}
