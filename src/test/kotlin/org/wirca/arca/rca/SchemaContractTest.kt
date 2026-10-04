package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.nio.file.Path

class SchemaContractTest {

    @Test
    fun `production and test RCA migration trees define the same schema objects`() {
        val production = migrationText("production")
        val test = migrationText("test")

        listOf(
            "rcacase",
            "cause",
            "relation",
            "causelikes",
            "correction",
            "correctionlikes",
            "correctioncomments",
            "classification",
            "classificationpair",
            "cause_classificationpair",
            "dimension",
        ).forEach { table ->
            assertTrue(production.contains("`$table`"), "Production schema is missing $table")
            assertTrue(test.contains("`$table`"), "Test schema is missing $table")
        }

        assertTrue(production.contains("`caseTypeValue` SMALLINT"))
        assertTrue(production.contains("`companySizeValue` SMALLINT"))
        assertTrue(test.contains("`caseTypeValue` SMALLINT"))
        assertTrue(test.contains("`companySizeValue` SMALLINT"))
        assertTrue(production.contains("`causeFrom`"))
        assertTrue(production.contains("`causeTo`"))
        assertTrue(test.contains("`causeFrom`"))
        assertTrue(test.contains("`causeTo`"))
        assertTrue(production.contains("statusValue SMALLINT"))
        assertTrue(production.contains("xCoordinate INT"))
        assertTrue(production.contains("yCoordinate INT"))
        assertTrue(production.contains("`comment` TEXT NOT NULL"))
        assertTrue(production.contains("`description` TEXT NOT NULL"))
    }

    @Test
    fun `production and test RCA migrations differ only by database names`() {
        assertEquals(
            normalizeDatabaseNames(migrationText("production")),
            normalizeDatabaseNames(migrationText("test")),
        )
    }

    @Test
    fun `test coordinate migrations target the test database`() {
        val testMigration = migrationFile("test", "4.up.likes_comments_and_coordinates.sql")

        assertTrue(testMigration.contains("`wircatest`.`cause`"))
        assertFalse(testMigration.contains("`arcatool`.`cause`"))
    }

    private fun migrationText(environment: String): String =
        Files.walk(migrationDirectory(environment)).use { paths ->
            paths
                .filter { Files.isRegularFile(it) && it.toString().endsWith(".sql") }
                .sorted()
                .map { Files.readString(it) }
                .toList()
                .joinToString(separator = "\n")
        }

    private fun migrationFile(environment: String, fileName: String): String =
        Files.readString(migrationDirectory(environment).resolve(fileName))

    private fun migrationDirectory(environment: String): Path =
        Path.of("db", "migrate", environment)

    private fun normalizeDatabaseNames(text: String): String =
        text.replace("arcatooluser", "testuser")
            .replace("wircatestuser", "testuser")
            .replace("arcatool", "testdb")
            .replace("wircatest", "testdb")
            .replace("\r\n", "\n")
}
