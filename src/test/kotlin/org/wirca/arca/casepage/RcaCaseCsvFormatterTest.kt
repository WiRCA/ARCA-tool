package org.wirca.arca.casepage

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.springframework.context.support.StaticMessageSource
import org.springframework.context.i18n.LocaleContextHolder
import org.wirca.arca.cause.Cause
import org.wirca.arca.cause.Relation
import org.wirca.arca.rcacase.RcaCase
import java.util.Locale

class RcaCaseCsvFormatterTest {
    @AfterEach
    fun resetLocale() {
        LocaleContextHolder.resetLocaleContext()
    }

    @Test
    fun `formats case causes children and relation ids`() {
        LocaleContextHolder.setLocale(Locale.ENGLISH)
        val messages = StaticMessageSource().apply {
            addMessage("rcaCase.csv.caseName", Locale.ENGLISH, "RCA case")
            addMessage("rcaCase.csv.causeID", Locale.ENGLISH, "Cause ID")
            addMessage("rcaCase.csv.causeName", Locale.ENGLISH, "Cause name")
            addMessage("rcaCase.csv.causedById", Locale.ENGLISH, "Sub causes")
            addMessage("rcaCase.csv.relations", Locale.ENGLISH, "Relations")
        }
        val parent = Cause(id = 1L, name = "Problem")
        val child = Cause(id = 2L, name = "Cause; \"quoted\"")
        val relation = Relation(id = 8L, causeFrom = child, causeTo = parent)
        parent.causeRelations.add(relation)
        child.effectRelations.add(relation)
        val rcaCase = RcaCase(
            id = 4L,
            caseName = "Example case",
            causes = linkedSetOf(parent, child),
        )

        val output = RcaCaseCsvFormatter(messages).format(rcaCase).replace("\r\n", "\n")

        assertEquals(
            "\"RCA case\";\"Example case\";\n\n" +
                "\"Cause ID\";\"Cause name\";\"Sub causes\";\"Relations\";\n" +
                "1;\"Problem\";\"2\";\"\";\n" +
                "2;\"Cause; \"\"quoted\"\"\";\"\";\"\";\n",
            output,
        )
    }
}
