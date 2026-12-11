package pt.lumin.launcher

import java.io.File
import java.util.zip.ZipFile

object TaskArchive {
    fun valid(file: File): Boolean = runCatching {
        val header = ByteArray(8)
        java.io.DataInputStream(file.inputStream()).use { it.readFully(header) }
        val pk = byteArrayOf(80, 75, 3, 4)
        val regular = header.size >= 4 && header.copyOfRange(0, 4).contentEquals(pk)
        val prefixed = header.size == 8 && header.take(4).all { it == 0.toByte() } && header.copyOfRange(4, 8).contentEquals(pk)
        // Não abrimos com ZipFile: em alguns Android (ex.: One UI 7/8) o ZipFile recusa os .task do MediaPipe
        // (zip com prefixo de 4 bytes) e o modelo bom era apagado. O MediaPipe valida-o ao carregar.
        (regular || prefixed) && file.length() > 50L * 1024 * 1024
    }.getOrDefault(false)
}
