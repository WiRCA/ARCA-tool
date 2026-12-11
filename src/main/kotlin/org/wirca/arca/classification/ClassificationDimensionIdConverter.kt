package org.wirca.arca.classification

import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter

@Converter
class ClassificationDimensionIdConverter :
    AttributeConverter<ClassificationDimensionId, Int> {

    override fun convertToDatabaseColumn(attribute: ClassificationDimensionId?): Int? =
        attribute?.dimensionId

    override fun convertToEntityAttribute(dbData: Int?): ClassificationDimensionId? =
        dbData?.let(ClassificationDimensionId::valueOf)
}
