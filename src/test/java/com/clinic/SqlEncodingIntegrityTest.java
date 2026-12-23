package com.clinic;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SqlEncodingIntegrityTest {

    @Test
    void allSqlMigrationsAreStrictUtf8WithoutMojibakeSeedText() throws Exception {
        List<Path> migrations;
        try (Stream<Path> stream = Files.list(Path.of("sql"))) {
            migrations = stream
                    .filter(path -> path.getFileName().toString().endsWith(".sql"))
                    .sorted()
                    .toList();
        }

        assertTrue(migrations.size() >= 27, "SQL 迁移文件数量异常");
        assertTrue(migrations.stream().anyMatch(path -> path.getFileName().toString().equals("m28_mojibake_fix.sql")));
        assertTrue(migrations.stream().anyMatch(path -> path.getFileName().toString().equals("m29_doctor_accounts.sql")));
        assertTrue(migrations.stream().anyMatch(path -> path.getFileName().toString().equals("m32_medicine_seed_expansion.sql")));
        assertTrue(migrations.stream().anyMatch(path -> path.getFileName().toString().equals("m33_role_permission_self_heal.sql")));
        assertTrue(migrations.stream().anyMatch(path -> path.getFileName().toString().equals("m34_fee_integrity_and_demo_expansion.sql")));
        assertTrue(migrations.stream().anyMatch(path -> path.getFileName().toString().equals("m35_prescription_exam_integrity.sql")));

        String leadChars = "ãäåæçèé";
        for (Path migration : migrations) {
            String text = decodeStrictUtf8(migration);
            assertFalse(text.contains("\uFFFD"), migration + " 包含 Unicode 替换字符");
            for (int index = 0; index < leadChars.length(); index++) {
                String marker = String.valueOf(leadChars.charAt(index));
                assertFalse(text.contains(marker), migration + " 疑似包含双重编码特征字符: " + marker);
            }
        }

        String m28 = decodeStrictUtf8(Path.of("sql", "m28_mojibake_fix.sql"));
        assertTrue(m28.contains("CONVERT(CAST(CONVERT("));
        assertTrue(m28.contains("M28_REVERSIBLE_PREVIEW"));
        assertTrue(m28.contains("M28_REVERSIBLE_REMAINING"));
        String m29 = decodeStrictUtf8(Path.of("sql", "m29_doctor_accounts.sql"));
        assertTrue(m29.contains("M29_DOCTOR_ACCOUNT_SUMMARY"));
        assertTrue(m29.contains("'doctor', '医生'"));
        assertTrue(m29.contains("ROW_NUMBER() OVER"));
        String m32 = decodeStrictUtf8(Path.of("sql", "m32_medicine_seed_expansion.sql"));
        assertTrue(m32.contains("M32_MEDICINE_EXPANSION"));
        assertTrue(m32.contains("manufacturer"));
        String m33 = decodeStrictUtf8(Path.of("sql", "m33_role_permission_self_heal.sql"));
        assertTrue(m33.contains("M33_ROLE_PERMISSION_REPAIR"));
        assertTrue(m33.contains("customized"));
        String m34 = decodeStrictUtf8(Path.of("sql", "m34_fee_integrity_and_demo_expansion.sql"));
        assertTrue(m34.contains("M34_FEE_AND_DEMO_EXPANSION"));
        assertTrue(m34.contains("SET @m34_anchor_date = DATE_SUB(CURDATE(),INTERVAL 1 DAY)"));
        String m35 = decodeStrictUtf8(Path.of("sql", "m35_prescription_exam_integrity.sql"));
        assertTrue(m35.contains("M35_PRESCRIPTION_EXAM_INTEGRITY"));
        assertTrue(m35.contains("result_unit"));
    }

    private String decodeStrictUtf8(Path path) throws CharacterCodingException {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (Exception exception) {
            throw new AssertionError("无法读取 SQL 文件: " + path, exception);
        }
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
    }
}
