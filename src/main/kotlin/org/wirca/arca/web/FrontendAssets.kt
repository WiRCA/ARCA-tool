/*
 * Copyright (C) 2011 - 2013 by Eero Laukkanen, Risto Virtanen, Jussi Patana,
 * Juha Viljanen, Joona Koistinen, Pekka Rihtniemi, Mika Kekäle, Roope Hovi,
 * Mikko Valjus, Timo Lehtinen, Jaakko Harjuhahto, Jonne Viitanen, Jari Jaanto,
 * Toni Sevenius, Anssi Matti Helin, Jerome Saarinen, Markus Kere
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */

package org.wirca.arca.web

import org.springframework.core.io.ClassPathResource
import org.springframework.stereotype.Component
import tools.jackson.databind.json.JsonMapper

/** The addresses of the files that a page of `frontend/` needs. */
data class FrontendEntry(val script: String, val stylesheets: List<String>)

/**
 * Finds the files that Vite has built from `frontend/`. Their names change with their content, so that browsers can
 * keep them for good; the manifest of the build tells the present names. Templates use this as `@frontendAssets`.
 */
@Component
class FrontendAssets(private val jsonMapper: JsonMapper) {
    private val manifest by lazy {
        ClassPathResource("public/app/.vite/manifest.json").inputStream.use(jsonMapper::readTree)
    }

    /** [name] is the directory of the page in `frontend/src`. */
    fun entry(name: String): FrontendEntry {
        val entry = manifest.path("src/$name/main.tsx")
        check(entry.isObject) { "The frontend build has no page $name" }
        return FrontendEntry(
            script = "/app/" + entry.path("file").asString(),
            stylesheets = stylesheets("src/$name/main.tsx").map { "/app/$it" },
        )
    }

    /** Also those of the parts that the page shares with others, which come first. */
    private fun stylesheets(file: String): List<String> {
        val chunk = manifest.path(file)
        return (chunk.path("imports").toList().flatMap { stylesheets(it.asString()) } + chunk.path("css").toList().map { it.asString() }).distinct()
    }
}
