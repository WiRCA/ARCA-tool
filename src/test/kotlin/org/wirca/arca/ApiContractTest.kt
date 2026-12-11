package org.wirca.arca

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.core.io.ClassPathResource
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import org.yaml.snakeyaml.Yaml

/**
 * The JSON API that the application serves is exactly the one in openapi.yaml. The generated interfaces keep most of
 * it in line already; this also covers the hand-written event stream and catches endpoints added outside the spec.
 */
class ApiContractTest : FullApplicationTest() {
    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private lateinit var handlerMapping: RequestMappingHandlerMapping

    @Test
    fun `every operation of the spec is served and every API endpoint is in the spec`() {
        assertEquals(specOperations(), servedOperations())
    }

    @Test
    fun `Swagger UI and the spec are served only when switched on`() {
        val visitor = Browser()
        visitor.get("/swagger-ui/index.html").andExpect(status().isNotFound)
        visitor.get("/openapi/openapi.yaml").andExpect(status().isNotFound)
    }

    private fun specOperations(): Set<String> {
        val spec = ClassPathResource("openapi/openapi.yaml").inputStream.use { Yaml().load<Map<String, Any>>(it) }
        @Suppress("UNCHECKED_CAST")
        val paths = spec.getValue("paths") as Map<String, Map<String, Any>>
        return paths.flatMap { (path, operations) ->
            operations.keys.filter { it in HTTP_METHODS }.map { "${it.uppercase()} $path" }
        }.toSortedSet()
    }

    private fun servedOperations(): Set<String> =
        handlerMapping.handlerMethods.keys.flatMap { info ->
            val paths = info.pathPatternsCondition?.patternValues.orEmpty().filter { it.startsWith("/api/") }
            paths.flatMap { path -> info.methodsCondition.methods.map { "${it.name} $path" } }
        }.toSortedSet()

    private companion object {
        val HTTP_METHODS = setOf("get", "put", "post", "delete", "patch", "head", "options", "trace")
    }
}
