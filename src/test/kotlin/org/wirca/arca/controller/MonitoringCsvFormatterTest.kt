package org.wirca.arca.controller

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.wirca.arca.rca.StatusOfCause
import org.wirca.arca.rca.StatusOfCorrection

class MonitoringCsvFormatterTest {
    @Test
    fun `formats combined causes and corrections with escaped values`() {
        val cause = MonitoringCauseRow(1, "Cause; \"one\"", "Case", 10, 2, StatusOfCause.DETECTED, 3, 1)
        val correction = MonitoringCorrectionRow(2, 1, "Fix", "line\nbreak", "Case", 10, 2, StatusOfCorrection.IDEA, 4)

        assertEquals(
            "Number of corrections;Cause and correction name;Related case and correction description;Status;Score\n" +
                "1;\"Cause; \"\"one\"\"\";\"Case\";DETECTED;3;\n" +
                ";\"Fix\";\"line break\";IDEA;4;\n",
            MonitoringCsvFormatter.format(true, true, listOf(cause), listOf(correction)).replace("\r\n", "\n"),
        )
    }
}
