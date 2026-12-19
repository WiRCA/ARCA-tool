package org.wirca.arca.rcacase

import jakarta.persistence.Column
import jakarta.persistence.Convert
import jakarta.persistence.Lob
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.wirca.arca.cause.Comment
import org.wirca.arca.cause.Correction

class RcaCaseEnumConverterTest {

    @Test
    fun `case type and company size persist legacy integer values`() {
        val caseTypeConverter = RcaCaseTypeConverter()
        val companySizeConverter = CompanySizeConverter()

        assertEquals(1, caseTypeConverter.convertToDatabaseColumn(RcaCaseType.SOFT))
        assertEquals(2, caseTypeConverter.convertToDatabaseColumn(RcaCaseType.HR))
        assertEquals(3, caseTypeConverter.convertToDatabaseColumn(RcaCaseType.OTHER))
        assertEquals(RcaCaseType.HR, caseTypeConverter.convertToEntityAttribute(2))
        assertEquals(RcaCaseType.OTHER, caseTypeConverter.convertToEntityAttribute(99))

        assertEquals(1, companySizeConverter.convertToDatabaseColumn(CompanySize.TEN))
        assertEquals(3, companySizeConverter.convertToDatabaseColumn(CompanySize.HUNDRED))
        assertEquals(5, companySizeConverter.convertToDatabaseColumn(CompanySize.MORE))
        assertEquals(CompanySize.HUNDRED, companySizeConverter.convertToEntityAttribute(3))
        assertEquals(CompanySize.MORE, companySizeConverter.convertToEntityAttribute(99))

        assertEquals(
            RcaCaseTypeConverter::class.java,
            RcaCase::class.java.getDeclaredField("caseTypeValue").getAnnotation(Convert::class.java).converter.java,
        )
        assertEquals(
            CompanySizeConverter::class.java,
            RcaCase::class.java.getDeclaredField("companySizeValue").getAnnotation(Convert::class.java).converter.java,
        )
    }

    @Test
    fun `long case and correction text fields retain the migration text type`() {
        assertEquals("text", columnDefinition(RcaCase::class.java, "caseGoals"))
        assertEquals("text", columnDefinition(RcaCase::class.java, "description"))
        assertEquals("text", columnDefinition(RcaCase::class.java, "companyProducts"))
        assertEquals("text", columnDefinition(Correction::class.java, "description"))
        assertEquals("text", columnDefinition(Comment::class.java, "comment"))
        assertNull(RcaCase::class.java.getDeclaredField("caseGoals").getAnnotation(Lob::class.java))
        assertNull(RcaCase::class.java.getDeclaredField("companyProducts").getAnnotation(Lob::class.java))
    }

    private fun columnDefinition(type: Class<*>, fieldName: String): String =
        type.getDeclaredField(fieldName).getAnnotation(Column::class.java).columnDefinition
}
