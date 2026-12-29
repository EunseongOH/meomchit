package app.mumchit.core.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupCodecTest {
    @Test fun `백업은 gzip으로 담았다가 그대로 꺼내요`() {
        val file = BackupCodec.fromEntities(
            apps = listOf(RestrictedAppEntity(pkg = "insta", label = "인스타그램", addedAt = 1, sourceEnglish = true, packsOff = "korean", rule = RestrictedAppEntity.RULE_TIME, timeMin = 40)),
            attempts = listOf(
                AttemptEntity("1", "insta", 10, "2026-12-18", "GAVE_UP"),
                AttemptEntity("2", "insta", 20, "2026-12-19", "PASSED", emergencyReason = "other", reasonNote = "택배 확인", passMinutes = 15),
                AttemptEntity("3", "insta", 30, "2026-12-19", "PENDING"),
            ),
            windows = listOf(TimeWindowEntity(id = 5, pkg = "insta", days = 31, startMin = 1320, endMin = 420)),
            sentences = listOf(SentenceEntity("s", "지금 이게 제일 중요해?", createdAt = 2)),
            settings = Settings(dayStartMin = 180, emergencyPerDay = 1, strictMode = true, sentencePacks = setOf("world", "basic")),
            now = 99,
            snoozes = listOf(SnoozeEntity("z", 40, "2026-12-19", "1h", until = 3_600_040, endedAt = 50, reason = "work")),
        )
        val back = BackupCodec.decode(BackupCodec.encode(file))
        assertEquals(file, back)
        assertEquals(2, back.attempts.size) // PENDING은 빼요
        assertEquals(2, back.dayCount)
        assertEquals("택배 확인" to 15, back.attempts.last().let { it.reasonNote to it.passMinutes })
        assertEquals("1h", back.snoozes.single().option)
        assertEquals(180, back.dayStartMin)
        assertEquals(true, back.apps.single().sourceEnglish)
        assertEquals(listOf("basic", "world"), back.sentencePacks)
        assertEquals("korean", back.apps.single().packsOff)
        assertEquals(40, back.apps.single().timeMin)
    }

    @Test fun `영어 문장 모음이 없던 때의 백업도 읽어요`() {
        val file = BackupCodec.fromEntities(listOf(RestrictedAppEntity(pkg = "a", label = "A", addedAt = 1)),
            emptyList(), emptyList(), emptyList(), Settings(), now = 1)
        val old = BackupCodec.toJson(file).replace(",\"sourceEnglish\":false", "").replace(",\"packsOff\":null", "").replace(",\"sentencePacks\":null", "")
        assertEquals(false, "sourceEnglish" in old || "packsOff" in old || "sentencePacks" in old)
        val gz = ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(old.toByteArray()) } }.toByteArray()
        assertEquals(file, BackupCodec.decode(gz))
    }

    @Test fun `쉬기 기록과 쓴 이유가 없던 때의 백업도 읽어요`() {
        val file = BackupCodec.fromEntities(emptyList(), listOf(AttemptEntity("1", "a", 10, "2026-12-18", "PASSED")), emptyList(), emptyList(), Settings(), now = 1)
        val old = BackupCodec.toJson(file).replace(",\"reasonNote\":null,\"passMinutes\":null", "").replace(",\"snoozes\":[]", "")
        assertEquals(false, "reasonNote" in old || "passMinutes" in old || "snoozes" in old)
        val gz = ByteArrayOutputStream().also { out -> java.util.zip.GZIPOutputStream(out).use { it.write(old.toByteArray()) } }.toByteArray()
        assertEquals(file, BackupCodec.decode(gz))
    }

    @Test fun `내 정보 파일은 서버 파일에 휴대폰 기록을 더해요`() {
        val server = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { it.putNextEntry(ZipEntry("account.json")); it.write("{}".toByteArray()); it.closeEntry() }
        }.toByteArray()
        val phone = BackupCodec.fromEntities(emptyList(), listOf(AttemptEntity("1", "insta", 10, "2026-12-18", "GAVE_UP")),
            emptyList(), emptyList(), Settings(), now = 99)
        val files = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(ExportZip.withPhoneRecords(server, phone))).use { zip ->
            while (true) { val e = zip.nextEntry ?: break; files[e.name] = zip.readBytes().decodeToString() }
        }
        assertEquals(setOf("account.json", ExportZip.PHONE_FILE), files.keys)
        assertEquals("{}", files["account.json"])
        assertEquals(BackupCodec.toJson(phone), files[ExportZip.PHONE_FILE])
    }
}
