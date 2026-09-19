package org.wirca.arca.rca

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

@Converter
class CompanySizeConverter : AttributeConverter<CompanySize, Int> {

    override fun convertToDatabaseColumn(attribute: CompanySize?): Int? =
        attribute?.value

    override fun convertToEntityAttribute(dbData: Int?): CompanySize? =
        dbData?.let(CompanySize::valueOf)
}
