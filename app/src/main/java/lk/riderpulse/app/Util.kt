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

    // Label photos taken when scanning a parcel. They stay on the phone as proof.
    fun newScan(ctx: Context): File {
        val dir = File(ctx.getExternalFilesDir(null), "labels")
        dir.mkdirs()
        return File(dir, "label_" + System.currentTimeMillis() + ".jpg")
    }

    // Send photos straight to WhatsApp (falls back to the share sheet if WhatsApp is not installed)
    fun shareWhatsApp(ctx: Context, paths: List<String>) {
        val uris = ArrayList<Uri>(paths.filter { File(it).exists() }.map { uri(ctx, File(it)) })
        if (uris.isEmpty()) return
        fun build(): Intent {
            val i = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = "image/jpeg"
                    putExtra(Intent.EXTRA_STREAM, uris[0])
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "image/jpeg"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            return i
        }
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            try {
                ctx.startActivity(build().setPackage(pkg))
                return
            } catch (e: ActivityNotFoundException) {
            }
        }
        ctx.startActivity(Intent.createChooser(build(), "Share photos"))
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
    val phone2: String = "",
    val address: String = "",
    val cod: Long = 0L,
    // Phone numbers seen on the label that belong to the sender. They are remembered and ignored next time.
    val senderPhones: List<String> = emptyList()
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

// Reads the label text. Only the "DELIVER TO" / "Name" block is used, sender and seller details are ignored.
// Ported from the first RiderPulse app, which was tuned on real labels.
object LabelParser {
    private val sellerPhones = listOf("0740388757", "0714722171", "0769208850")
    // Mobile (with or without the leading 0) and 10-digit landlines like 034 2209265
    private val phoneRe = Regex("""(?<!\d)(?:0?7\d{8}|0[1-689]\d{8})(?!\d)""")
    // Money: 1,750.00 / 1 750.00 / 1.750.00 / 1400 (OCR often turns the comma into a space or dot)
    private const val AMT = """(\d{1,3}(?:,\d{3})+|\d{1,3}[ .]\d{3}(?=[.,]\d{2}\b)|\d+)(?:[.,]\d{1,2})?"""
    private val amountRe = Regex(AMT)
    private val bigAmountRe = Regex("""\d{1,3}(?:[, ]\d{3})+(?:\.\d{1,2})?|\d{3,6}\.\d{2}""")
    private val sellerRe = Regex("""(?i)click\s*mart|imart|quick\s*start|imperial|express|solutions|\bpvt\b|\bltd\b|photoshop|javana|\bfrom\b""")
    private val codRe = Regex("""(?i)c[o0][dp]\s*-?\s*(\d{4,})""")
    private val orderRe = Regex("""(?i)order\s*(?:id|no\.?)\s*[:.\-#]*\s*(\d{4,})""")
    private val grandRe = Regex("""(?i)grand\s*total\D{0,8}($AMT)""")
    private val valueRe = Regex("""(?i)value[\s:\-]*(?:rs\.?\s*)?($AMT)""")
    private val rsRe = Regex("""(?i)rs\.?\s*($AMT)""")
    private val endRe = Regex("""(?i)^(delivery\s*branch|r?etails|billing|value\b|tracking|return\b|details|item\b|order\s*total|delivery\s*cost|grand|weight|from\s*:?\s*$|barcode)""")
    private val nameLineRe = Regex("""(?i)^name\s*:?$""")
    private val deliverToRe = Regex("""(?i)^deliver\s*to\s*:?$""")
    private val toColonEndRe = Regex("""(?i)(^|\s)to\s*:\s*$""")
    private val toColonRe = Regex("""(?i)^to\s*:\s*\S""")
    private val toPrefixRe = Regex("""(?i)^to\s*:\s*""")
    private val fromSideRe = Regex("""(?i)^from\s*:?\s*($|[^a-z])|\bfrom\s*:""")
    private val labelWordsRe = Regex("""(?i)\b(tel|tp|contacts?|mobile|phone)\b\s*:?""")
    private val totalsRe = Regex("""(?i)\b(delivery\s*cost|order\s*total|grand\s*total|discount|paid)\b.*$""")
    private val nameAddrPrefixRe = Regex("""(?i)^\s*(name|address)\b\s*:?""")
    private val sellerNamesRe = Regex("""(?i)\b(imart\s+solutions|click\s*mart|quick\s*start)\b""")
    private val junkRe = Regex("""[^\p{L}\p{N}/\-\s.,#()]""")
    private val spacesRe = Regex("""\s+""")
    private val trimRe = Regex("""^[\s,.:;&-]+|[\s,.:;&-]+$""")
    private val branchRe = Regex("""(?i)branch\s*:|branch$""")
    // Company (sender) address printed on labels, never a customer address
    private val companyAddrRe = Regex("""(?i)(no\.?\s*36\s*,?\s*)?\bosis\s*(building|bldg)?\s*,?\s*(yakkala\s*(road|rd)\.?)?\s*,?\s*(gampaha)?""")
    private val companyTailRe = Regex("""(?i)^\s*(no\.?\s*36\s*,?\s*)?yakkala\s*(road|rd)\.?\s*,?\s*gampaha\s*\.?\s*$""")
    private val codKeyRe = Regex("""(?i)cod\s*-?\s*\d+""")

    private fun money(raw: String): Long? {
        val m = amountRe.find(raw) ?: return null
        val whole = m.groupValues[1].replace(Regex("[^0-9]"), "")
        val dec = m.value.substring(m.groupValues[1].length).replace(',', '.')
        return "$whole$dec".toDoubleOrNull()?.let { Math.round(it) }
    }

    private fun normPhone(m: String): String = if (m.length == 9) "0$m" else m

    private fun findPhones(s: String): List<String> =
        phoneRe.findAll(s).map { normPhone(it.value) }.distinct().toList()

    private fun letters(s: String): Int = s.count { it.isLetter() }

    // One record per COD number: "cod 1016385" and "COD-1016385" become the same "cod1016385"
    fun normCod(v: String): String {
        val s = v.trim()
        val m = codKeyRe.find(s)?.value ?: s
        return m.lowercase().replace(Regex("[^a-z0-9]"), "").take(30)
    }

    fun parse(txt: String, skipPhones: Set<String> = emptySet()): ParsedLabel {
        val t = txt.replace('\u00a0', ' ').replace("\u200b", "").replace("\r", "")
        val lines = t.split("\n").map { it.trim() }

        var cod = ""
        val c = codRe.find(t)
        if (c != null) {
            cod = "cod" + c.groupValues[1]
        } else {
            val m = orderRe.find(t)
            if (m != null) cod = "ord" + m.groupValues[1]
        }

        var v: String? = null
        val g = grandRe.find(t)
        if (g != null) {
            v = g.groupValues[1]
        } else {
            for (m in valueRe.findAll(t)) v = m.groupValues[1]
            if (v == null) {
                val m = rsRe.find(t)
                if (m != null) v = m.groupValues[1]
            }
        }
        var value = v?.let { money(it) } ?: 0L
        // A tiny value (like "1" from a quantity box) is almost surely a misread: look for a real amount
        if (value in 1..49) {
            val alt = bigAmountRe.find(t)?.value?.let { money(it) }
            if (alt != null && alt >= 50) value = alt
        }

        var first = ""
        var k = lines.indexOfFirst { nameLineRe.containsMatchIn(it) }
        if (k < 0) {
            k = lines.indexOfFirst { deliverToRe.containsMatchIn(it) || toColonEndRe.containsMatchIn(it) }
            if (k < 0) {
                k = lines.indexOfFirst { toColonRe.containsMatchIn(it) }
                if (k >= 0) first = lines[k].replace(toPrefixRe, "")
            }
        }
        var e = lines.size
        if (k >= 0) {
            for (i in k + 1 until lines.size) {
                if (endRe.containsMatchIn(lines[i])) {
                    e = i
                    break
                }
            }
        }
        val region: List<String> = if (k >= 0) {
            (if (first.isNotEmpty()) listOf(first) else emptyList()) + lines.subList(k + 1, e)
        } else {
            emptyList()
        }
        val fromSide = k >= 0 && lines.subList(0, k + 1).any { fromSideRe.containsMatchIn(it) }

        var phones: List<String> = emptyList()
        val found = ArrayList<String>()
        val keep = ArrayList<String>()
        var afterCompany = false
        for (l in region) {
            if (afterCompany && companyTailRe.containsMatchIn(l)) {
                afterCompany = false
                continue
            }
            afterCompany = false
            for (p in findPhones(l)) if (p !in found) found.add(p)
            val x = l.replace(phoneRe, " ")
                .replace(labelWordsRe, " ")
                .replace(totalsRe, "")
                .split("|")[0]
                .replace(nameAddrPrefixRe, "")
                .replace(sellerNamesRe, " ")
                .let { y ->
                    if (companyAddrRe.containsMatchIn(y)) {
                        afterCompany = true
                        y.replace(companyAddrRe, " ")
                    } else y
                }
                .replace(junkRe, " ")
                .replace(spacesRe, " ")
                .replace(trimRe, "")
            if (letters(x) < 3 || sellerRe.containsMatchIn(x) || branchRe.containsMatchIn(x)) continue
            keep.add(x)
        }

        var name = ""
        var addr = ""
        val nm = keep.indexOfFirst { line -> line.none { it.isDigit() } }
        if (nm >= 0) {
            name = keep[nm].take(40)
            val ad = keep.filterIndexed { i, x -> i != nm && (i > nm || x.any { it.isDigit() }) }.take(3)
            if (ad.isNotEmpty()) addr = ad.joinToString(", ").take(120)
        } else if (keep.isNotEmpty()) {
            addr = keep.take(3).joinToString(", ").take(120)
        }

        phones = if (k < 0) {
            findPhones(t)
        } else if (fromSide && found.size > 1) {
            found.takeLast(1)
        } else {
            found
        }
        val sender = findPhones(t).filter { it !in phones }
        // Learned sender phones only matter where sender and receiver blocks are mixed up.
        // A number inside the DELIVER TO / Name block is the customer's.
        val receiver = phones.filter { it !in sellerPhones && (k >= 0 && !fromSide || it !in skipPhones) }

        return ParsedLabel(
            orderId = cod,
            customer = name,
            phone = receiver.getOrNull(0) ?: "",
            phone2 = receiver.getOrNull(1) ?: "",
            address = addr,
            cod = value,
            senderPhones = sender
        )
    }
}
