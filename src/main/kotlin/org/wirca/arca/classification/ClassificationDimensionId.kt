/*
 *  Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 *  Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 *  Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 *  Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 *  Permission is hereby granted, free of charge, to any person obtaining a copy
 *  of this software and associated documentation files (the "Software"), to deal
 *  in the Software without restriction, including without limitation the rights
 *  to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 *  copies of the Software, and to permit persons to whom the Software is
 *  furnished to do so, subject to the following conditions:
 *
 *  The above copyright notice and this permission notice shall be included in
 *  all copies or substantial portions of the Software.
 *
 *  THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 *  IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 *  FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 *  AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 *  LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 *  OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 *  THE SOFTWARE.
 */

package org.wirca.arca.classification

import com.fasterxml.jackson.annotation.JsonCreator

/**
 * The two dimensions of classifications, by the names used in JSON. The database stores [dimensionId]; the Play
 * version called these WHAT and WHERE.
 */
enum class ClassificationDimensionId(val dimensionId: Int) {
    CAUSE_CLASS(1),
    PROCESS_AREA(2),

    ;

    companion object {
        fun valueOf(dimensionId: Int): ClassificationDimensionId? =
            entries.firstOrNull { it.dimensionId == dimensionId }

        /** Accepts only the names in JSON; Jackson would otherwise also read a number as the position of a value. */
        @JvmStatic
        @JsonCreator
        fun fromJson(name: String): ClassificationDimensionId =
            entries.firstOrNull { it.name == name }
                ?: throw IllegalArgumentException("Unknown classification dimension '$name'")
    }
}

/** The dimension of the classification, for JSON. */
val Classification.dimension: ClassificationDimensionId
    get() = ClassificationDimensionId.valueOf(classificationDimension)
        ?: error("Classification $id has an unknown dimension $classificationDimension")
