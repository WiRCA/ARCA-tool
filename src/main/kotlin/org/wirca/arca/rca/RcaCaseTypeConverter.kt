package org.wirca.arca.rca

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

@Converter
class RcaCaseTypeConverter : AttributeConverter<RcaCaseType, Int> {

    override fun convertToDatabaseColumn(attribute: RcaCaseType?): Int? =
        attribute?.value

    override fun convertToEntityAttribute(dbData: Int?): RcaCaseType? =
        dbData?.let(RcaCaseType::valueOf)
}
