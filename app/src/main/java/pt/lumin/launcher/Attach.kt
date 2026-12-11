package pt.lumin.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/** Leitura de anexos: nome, texto simples e páginas de PDF (renderizadas para OCR). */
object Attach {
    fun displayName(ctx: Context, uri: Uri): String {
        if (uri.scheme == "content") runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) return it.getString(0) ?: "ficheiro"
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "ficheiro"
    }

    fun readText(ctx: Context, uri: Uri, max: Int = 8000): String =
        ctx.contentResolver.openInputStream(uri)?.use { ins ->
            val buf = ByteArray(max * 2)
            val n = ins.read(buf).coerceAtLeast(0)
            String(buf, 0, n, Charsets.UTF_8).take(max)
        }.orEmpty()

    /** Copia o PDF para a cache e renderiza as primeiras páginas. */
    fun pdfPages(ctx: Context, uri: Uri, maxPages: Int): List<Bitmap> {
        val tmp = File(ctx.cacheDir, "attach.pdf")
        ctx.contentResolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } } ?: return emptyList()
        val out = mutableListOf<Bitmap>()
        ParcelFileDescriptor.open(tmp, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { r ->
                for (i in 0 until minOf(maxPages, r.pageCount)) {
                    r.openPage(i).use { pg ->
                        val w = 1400; val h = (w.toFloat() * pg.height / pg.width).toInt().coerceAtMost(2600)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        out += bmp
                    }
                }
            }
        }
        return out
    }

    /** Guarda a miniatura da câmara na cache e devolve um Uri para a mostrar no chat. */
    fun saveCamera(ctx: Context, bmp: Bitmap): Uri {
        val f = File(ctx.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        return Uri.fromFile(f)
    }
}
