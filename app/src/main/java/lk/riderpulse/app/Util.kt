package lk.riderpulse.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

object AdIds {
    // Google test ids. Replace with your own AdMob ids before real release.
    const val BANNER = "ca-app-pub-3940256099942544/6300978111"
}

object Files {
    private fun safe(s: String): String = s.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun waybillsRoot(ctx: Context): File = File(ctx.getExternalFilesDir(null), "waybills")

    fun newWaybill(ctx: Context, status: String, orderId: String): File {
        val dir = File(waybillsRoot(ctx), Status.label(status))
        dir.mkdirs()
        return File(dir, safe(orderId) + "_" + System.currentTimeMillis() + ".jpg")
    }

    fun newScan(ctx: Context): File {
        val dir = File(ctx.cacheDir, "scans")
        dir.mkdirs()
        return File(dir, "scan_" + System.currentTimeMillis() + ".jpg")
    }

    fun uri(ctx: Context, f: File): Uri =
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)

    fun sharePhoto(ctx: Context, path: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, uri(ctx, File(path)))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Share waybill"))
    }

    fun backupZip(ctx: Context): File? {
        val root = waybillsRoot(ctx)
        if (!root.exists()) return null
        val out = File(ctx.cacheDir, "RiderPulse_waybills_" + LocalDate.now() + ".zip")
        ZipOutputStream(FileOutputStream(out)).use { zip ->
            root.walkTopDown().filter { it.isFile }.forEach { f ->
                zip.putNextEntry(ZipEntry(f.relativeTo(root).path))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return out
    }

    fun shareZip(ctx: Context, zip: File) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri(ctx, zip))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Back up waybills"))
    }
}

object Actions {
    fun dial(ctx: Context, phone: String) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone)))
        } catch (e: ActivityNotFoundException) {
        }
    }

    fun whatsapp(ctx: Context, phone: String) {
        val digits = phone.filter { it.isDigit() }
        val number = if (digits.startsWith("0")) "94" + digits.drop(1) else digits
        try {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + number)))
        } catch (e: ActivityNotFoundException) {
        }
    }
}

object Images {
    fun load(path: String, target: Int): ImageBitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(path, opts) ?: return null
            val degrees = when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                6 -> 90f
                3 -> 180f
                8 -> 270f
                else -> 0f
            }
            val out: Bitmap = if (degrees != 0f) {
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(degrees) }, true)
            } else {
                bmp
            }
            out.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }
}

data class ParsedLabel(
    val orderId: String = "",
    val customer: String = "",
    val phone: String = "",
    val address: String = "",
    val cod: Long = 0L
)

object Ocr {
    suspend fun read(ctx: Context, uri: Uri): String = suspendCoroutine { cont ->
        try {
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            val image = InputImage.fromFilePath(ctx, uri)
            recognizer.process(image)
                .addOnSuccessListener { cont.resume(it.text) }
                .addOnFailureListener { cont.resume("") }
        } catch (e: Exception) {
            cont.resume("")
        }
    }
}

// Picks the receiver's details out of the label text and ignores the sender / return-to block.
object LabelParser {
    private val phoneRx = Regex("""(?:\+94|0)[\s-]?7\d[\s-]?\d{3}[\s-]?\d{4}""")
    private val codRx = Regex("""(?i)(?:cod|cash\s*on\s*delivery|collect)[^0-9\n]{0,25}([0-9][0-9,]*(?:\.[0-9]+)?)""")
    private val rsRx = Regex("""(?i)(?:rs\.?|lkr)\s*([0-9][0-9,]*(?:\.[0-9]+)?)""")
    private val orderRx = Regex("""(?i)(?:order|waybill|awb|tracking|ref)[\s\w]{0,6}?[:#\-]\s*([A-Za-z0-9][A-Za-z0-9-]{5,})""")
    private val longRx = Regex("""\b[A-Z]{0,4}[0-9]{7,}\b""")

    private fun isReceiver(low: String): Boolean =
        low.startsWith("to:") || low.startsWith("to ") || low.startsWith("consignee") ||
            low.startsWith("receiver") || low.startsWith("deliver to") || low.startsWith("ship to")

    private fun isSender(low: String): Boolean =
        low.startsWith("sender") || low.startsWith("from") || low.startsWith("return") ||
            low.contains("return to") || low.startsWith("shipper") || low.startsWith("seller")

    fun parse(raw: String): ParsedLabel {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val kept = ArrayList<String>()
        var skip = 0
        for (line in lines) {
            val low = line.lowercase()
            if (isReceiver(low)) skip = 0
            if (isSender(low)) {
                skip = 4
                continue
            }
            if (skip > 0) {
                skip--
                continue
            }
            kept.add(line)
        }
        val text = kept.joinToString("\n")

        val phone = phoneRx.find(text)?.value?.filter { it.isDigit() || it == '+' }.orEmpty()
        val cod = (codRx.find(text) ?: rsRx.find(text))
            ?.groupValues?.get(1)?.replace(",", "")?.toDoubleOrNull()?.toLong() ?: 0L
        val orderId = orderRx.find(text)?.groupValues?.get(1) ?: longRx.find(text)?.value ?: ""

        var name = ""
        var start = 0
        val ri = kept.indexOfFirst { isReceiver(it.lowercase()) }
        if (ri >= 0) {
            val rest = kept[ri].substringAfter(':', "").trim()
            if (rest.isNotEmpty()) {
                name = rest
                start = ri + 1
            } else if (ri + 1 < kept.size) {
                name = kept[ri + 1]
                start = ri + 2
            }
        }
        val address = kept.drop(start)
            .filter { !phoneRx.containsMatchIn(it) && !codRx.containsMatchIn(it) && !rsRx.containsMatchIn(it) && !orderRx.containsMatchIn(it) }
            .take(3)
            .joinToString(", ")

        return ParsedLabel(orderId = orderId, customer = name, phone = phone, address = address, cod = cod)
    }
}
