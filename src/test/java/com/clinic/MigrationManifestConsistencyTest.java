package com.clinic;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MigrationManifestConsistencyTest {

    @Test
    void everySqlFileAppearsInComposeStartScriptAndReadmeInSameOrder() throws Exception {
        List<String> sqlFiles;
        try (Stream<Path> stream = Files.list(Path.of("sql"))) {
            sqlFiles = stream.map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".sql"))
                    .sorted()
                    .toList();
        }
        assertFalse(sqlFiles.isEmpty());

        List<String> composeOrder = composeOrder();
        List<String> scriptOrder = startScriptOrder();
        List<String> readmeOrder = readmeInitOrder();

        assertEquals(sqlFiles.size(), composeOrder.size(), "docker-compose 挂载的迁移数与 sql/ 不一致：" + composeOrder);
        assertEquals(new HashSet<>(sqlFiles), new HashSet<>(composeOrder), "docker-compose 存在遗漏或多余迁移");
        assertEquals(composeOrder, scriptOrder, "start-clinic.ps1 的迁移顺序与 docker-compose.yml 不一致");
        assertEquals(composeOrder, readmeOrder, "README 初始化顺序与 docker-compose.yml 不一致");
        assertTrue(composeOrder.containsAll(List.of(
                "m29_doctor_accounts.sql",
                "m30_admin_user_provisioning.sql",
                "m30_schedule_allday.sql",
                "m31_account_unique_keys.sql",
                "m32_medicine_seed_expansion.sql",
                "m33_role_permission_self_heal.sql",
                "m34_fee_integrity_and_demo_expansion.sql",
                "m35_prescription_exam_integrity.sql",
                "m36_patient_portal_consistency.sql",
                "m37_hospital_demo_identity.sql",
                "m38_hospital_name.sql",
                "m39_service_hours_wording.sql")));

        long m30Count = sqlFiles.stream().filter(name -> name.startsWith("m30_")).count();
        assertEquals(2, m30Count, "m30 命名已冻结，只允许 m30_admin_user_provisioning 与 m30_schedule_allday");
        assertEquals(List.of(
                        "m30_admin_user_provisioning.sql", "m30_schedule_allday.sql",
                        "m31_account_unique_keys.sql", "m32_medicine_seed_expansion.sql",
                        "m33_role_permission_self_heal.sql",
                        "m34_fee_integrity_and_demo_expansion.sql",
                        "m35_prescription_exam_integrity.sql",
                        "m36_patient_portal_consistency.sql",
                        "m37_hospital_demo_identity.sql",
                        "m38_hospital_name.sql",
                        "m39_service_hours_wording.sql"),
                composeOrder.subList(composeOrder.size() - 11, composeOrder.size()));
    }

    private List<String> composeOrder() throws Exception {
        String compose = Files.readString(Path.of("docker-compose.yml"));
        Pattern pattern = Pattern.compile(
                "\\./sql/([A-Za-z0-9_]+\\.sql):/docker-entrypoint-initdb\\.d/(\\d+)_[^\\s:]+\\.sql:ro");
        Matcher matcher = pattern.matcher(compose);
        List<PrefixEntry> entries = new ArrayList<>();
        Set<Integer> prefixes = new HashSet<>();
        while (matcher.find()) {
            int prefix = Integer.parseInt(matcher.group(2));
            assertTrue(prefixes.add(prefix), "docker-compose 初始化前缀重复：" + prefix);
            entries.add(new PrefixEntry(prefix, matcher.group(1)));
        }
        entries.sort(Comparator.comparingInt(PrefixEntry::prefix));
        return entries.stream().map(PrefixEntry::file).toList();
    }

    private List<String> startScriptOrder() throws Exception {
        String script = Files.readString(Path.of("start-clinic.ps1"));
        int start = script.indexOf("$migrations = @(");
        assertTrue(start >= 0, "start-clinic.ps1 缺少 $migrations 清单");
        int end = script.indexOf(")", start);
        String block = script.substring(start, end);
        Matcher matcher = Pattern.compile("\"([A-Za-z0-9_]+\\.sql)\"").matcher(block);
        List<String> files = new ArrayList<>();
        while (matcher.find()) {
            files.add(matcher.group(1));
        }
        return files;
    }

    private List<String> readmeInitOrder() throws Exception {
        List<String> lines = Files.readAllLines(Path.of("README.md"));
        String initLine = lines.stream()
                .filter(line -> line.startsWith("- 初始化顺序"))
                .findFirst()
                .orElseThrow(() -> new AssertionError("README 缺少「初始化顺序」清单"));
        Matcher matcher = Pattern.compile("sql/([A-Za-z0-9_]+\\.sql)").matcher(initLine);
        List<String> files = new ArrayList<>();
        while (matcher.find()) {
            files.add(matcher.group(1));
        }
        return files;
    }

    private record PrefixEntry(int prefix, String file) {
    }
}
