package org.wirca.arca.monitoring

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.context.support.StaticMessageSource
import org.wirca.arca.controller.csv
import org.wirca.arca.rca.StatusOfCause
import org.wirca.arca.rca.StatusOfCorrection

class MonitoringCsvFormatterTest {
    private val messages = StaticMessageSource().apply { setUseCodeAsDefaultMessage(true) }

    @Test
    fun `text that a spreadsheet would run as a formula is neutralized`() {
        assertEquals("\"'=HYPERLINK(1)\"", csv("=HYPERLINK(1)"))
        assertEquals("\"a=b\"", csv("a=b"))
    }

    @Test
    fun `formats combined causes and corrections with escaped values`() {
        val cause = MonitoringCauseRow(1, "Cause; \"one\"", "Case", 10, 2, StatusOfCause.DETECTED, 3, 1)
        val correction = MonitoringCorrectionRow(2, 1, "Fix", "line\nbreak", "Case", 10, 2, StatusOfCorrection.IDEA, 4)

        assertEquals(
            "monitoring.numberOfCorrections;monitoring.csv.causeAndCorrectionName;" +
                "monitoring.csv.relatedCaseAndCorrectionDescription;monitoring.status;monitoring.score;\n" +
                "1;\"Cause; \"\"one\"\"\";\"Case\";monitoring.statusCause.DETECTED;3;\n" +
                ";\"Fix\";\"line break\";monitoring.statusCorrection.IDEA;4;\n",
            MonitoringCsvFormatter(messages).format(true, true, listOf(cause), listOf(correction)).replace("\r\n", "\n"),
        )
    }
}
