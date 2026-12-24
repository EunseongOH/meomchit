package app.mumchit.core.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 내 정보 파일. 서버가 만든 zip에 이 휴대폰에만 있는 기록을 더해요. 기기 기록은 서버로 보내지 않아요. */
object ExportZip {
    const val PHONE_FILE = "phone.json"

    fun withPhoneRecords(serverZip: ByteArray, phone: BackupFile): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            ZipInputStream(ByteArrayInputStream(serverZip)).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    zip.putNextEntry(ZipEntry(entry.name))
                    input.copyTo(zip)
                    zip.closeEntry()
                }
            }
            zip.putNextEntry(ZipEntry(PHONE_FILE))
            zip.write(BackupCodec.toJson(phone).toByteArray())
            zip.closeEntry()
        }
        return out.toByteArray()
    }
}
