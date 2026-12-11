package org.wirca.arca.rca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.datasource.DriverManagerDataSource
import java.time.LocalDateTime
import java.util.UUID

class CorrectionCommentHydrationTest {

    @Test
    fun `loading a case hydrates corrections comments and correction likes`() {
        val jdbc = JdbcTemplate(DriverManagerDataSource().apply {
            setDriverClassName("org.h2.Driver")
            url = "jdbc:h2:mem:corrections-${UUID.randomUUID()};MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=false"
            username = "sa"
            password = ""
        })
        jdbc.execute("CREATE TABLE rcacase (id BIGINT PRIMARY KEY, URLHash VARCHAR(255), importId BIGINT, problemId BIGINT, ownerId BIGINT, name VARCHAR(255), companyName VARCHAR(255), caseTypeValue SMALLINT, companySizeValue SMALLINT, isMultinational BOOLEAN, isCasePublic BOOLEAN, anonymousEditing BOOLEAN NOT NULL DEFAULT FALSE, caseGoals TEXT NOT NULL, companyProducts TEXT NOT NULL, description TEXT NOT NULL, created TIMESTAMP NOT NULL, updated TIMESTAMP NOT NULL)")
        jdbc.execute("CREATE TABLE cause (id BIGINT PRIMARY KEY, name VARCHAR(255), creatorId BIGINT, rcaCaseId BIGINT, updated TIMESTAMP, statusValue SMALLINT, xCoordinate INT, yCoordinate INT)")
        jdbc.execute("CREATE TABLE relation (id BIGINT PRIMARY KEY, causeFrom BIGINT, causeTo BIGINT)")
        jdbc.execute("CREATE TABLE causelikes (id BIGINT PRIMARY KEY, causeId BIGINT, userId BIGINT)")
        jdbc.execute("CREATE TABLE classification (id BIGINT PRIMARY KEY, name VARCHAR(255), explanation VARCHAR(255), abbreviation VARCHAR(255), rcaCaseId BIGINT, creatorId BIGINT, updated TIMESTAMP, classificationDimension INT, cause_id BIGINT)")
        jdbc.execute("CREATE TABLE classificationpair (id BIGINT PRIMARY KEY, parent_id BIGINT, child_id BIGINT)")
        jdbc.execute("CREATE TABLE cause_classificationpair (cause_id BIGINT, classifications_id BIGINT)")
        jdbc.execute("CREATE TABLE correction (id BIGINT PRIMARY KEY, causeId BIGINT NOT NULL, name VARCHAR(255) NOT NULL, description TEXT NOT NULL, statusValue SMALLINT NOT NULL)")
        jdbc.execute("CREATE TABLE correctioncomments (id BIGINT PRIMARY KEY, correctionId BIGINT, userId BIGINT, comment TEXT NOT NULL, tag SMALLINT, created TIMESTAMP, updated TIMESTAMP)")
        jdbc.execute("CREATE TABLE correctionlikes (id BIGINT PRIMARY KEY, correctionId BIGINT, userId BIGINT)")

        val timestamp = LocalDateTime.of(2026, 9, 19, 17, 0)
        jdbc.update("INSERT INTO rcacase VALUES (1, 'correction', NULL, 10, 1, 'Case', 'Company', 1, 1, false, true, false, 'Goal', 'Product', 'Description', ?, ?)", timestamp, timestamp)
        jdbc.update("INSERT INTO cause VALUES (10, 'Cause', 1, 1, ?, 1, 100, 100)", timestamp)
        jdbc.update("INSERT INTO correction VALUES (20, 10, 'Fix', 'Description', 3)")
        jdbc.update("INSERT INTO correctioncomments VALUES (30, 20, 7, 'Good fix', 3, ?, ?)", timestamp, timestamp)
        jdbc.update("INSERT INTO correctionlikes VALUES (40, 20, 8)")

        val loaded = RcaCaseRepository(jdbc).getRcaCase("correction")!!
        val correction = loaded.causes.single().corrections.single()

        assertEquals(StatusOfCorrection.IMPLEMENTED, correction.getStatus())
        assertEquals(listOf(8L), correction.likes)
        assertEquals("Good fix", correction.comments.single().comment)
        assertEquals(CommentType.POSITIVE, correction.comments.single().getType())
    }
}
