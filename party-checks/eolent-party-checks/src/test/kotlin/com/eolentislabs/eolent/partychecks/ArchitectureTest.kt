package com.eolentislabs.eolent.partychecks

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The layer rules of hub ADR 0009 for this repository, read from the sources and the Gradle files: what a layer may
 * import and which project may depend on which. The rules hold for every file there is, so they bite as soon as code
 * arrives.
 */
class ArchitectureTest {
    private val root: File =
        generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").isFile }

    private val layers = listOf("domain", "contracts", "application", "infrastructure", "api")

    private fun sources(layer: String): List<File> =
        File(root, "party-checks/eolent-party-checks-$layer/src/main").walkTopDown().filter { it.extension == "kt" }.toList()

    private fun imports(file: File): List<String> =
        file.readLines().filter { it.startsWith("import ") }.map { it.removePrefix("import ").substringBefore(" as ").trim() }

    private fun violations(
        layer: String,
        forbidden: (String) -> Boolean,
    ): List<String> =
        sources(layer).flatMap { file ->
            imports(file).filter(forbidden).map { "${file.relativeTo(root)}: import $it" }
        }

    private val own = "com.eolentislabs.eolent.partychecks"

    @Test
    fun `every layer the rules read is there`() {
        // Without this a misspelled path would make every rule below pass on nothing.
        assertEquals(emptyList(), layers.filterNot { File(root, "party-checks/eolent-party-checks-$it/build.gradle.kts").isFile })
    }

    @Test
    fun `every layer has sources, so a moved directory cannot switch its rules off`() {
        assertEquals(emptyList(), layers.filter { sources(it).isEmpty() })
    }

    @Test
    fun `the domain and the contracts declare no dependency at all`() {
        // Their build files name no library: no kernel, no Spring, nothing that could bring a framework in.
        for (layer in listOf("domain", "contracts")) {
            val text = File(root, "party-checks/eolent-party-checks-$layer/build.gradle.kts").readText()
            assertEquals(
                emptyList(),
                Regex("""(api|implementation|compileOnly|runtimeOnly)\(""").findAll(text).map { it.value }.toList(),
                layer,
            )
        }
    }

    @Test
    fun `every file declares the package of its layer`() {
        val wrong =
            layers.flatMap { layer ->
                sources(layer).filterNot { file ->
                    file.readLines().any { it.startsWith("package $own.$layer") }
                }
            }
        assertEquals(emptyList(), wrong.map { it.relativeTo(root).path })
    }

    @Test
    fun `the domain imports no framework and no other layer`() {
        assertEquals(emptyList(), violations("domain") { it.startsWith("com.eolentislabs.") && !it.startsWith("$own.domain") })
        // org.w3c and org.xml are the XML classes of the JDK itself, which read the ECB's file.
        val jdk = listOf("org.w3c.", "org.xml.")
        assertEquals(
            emptyList(),
            violations("domain") { name ->
                (name.startsWith("org.") && jdk.none { name.startsWith(it) }) || name.startsWith("jakarta.") || name.startsWith("tools.")
            },
        )
    }

    @Test
    fun `the contracts import nothing but their own package`() {
        assertEquals(emptyList(), violations("contracts") { it.startsWith("com.eolentislabs.") && !it.startsWith("$own.contracts") })
        assertEquals(emptyList(), violations("contracts") { it.startsWith("org.") || it.startsWith("jakarta.") || it.startsWith("tools.") })
    }

    @Test
    fun `the application layer imports no Spring, JPA, JDBC or web type and no outer layer`() {
        val outside = listOf("org.springframework.", "jakarta.", "javax.", "java.sql.", "org.hibernate.", "io.swagger.")
        assertEquals(emptyList(), violations("application") { name -> outside.any { name.startsWith(it) } })
        assertEquals(emptyList(), violations("application") { it.startsWith("$own.infrastructure") || it.startsWith("$own.api") })
    }

    @Test
    fun `the infrastructure layer does not reach into the api layer or the web`() {
        assertEquals(emptyList(), violations("infrastructure") { it.startsWith("$own.api") })
        assertEquals(
            emptyList(),
            violations("infrastructure") {
                // The clients of the sources call out with Spring's RestClient; nothing else of the web belongs here.
                (it.startsWith("org.springframework.web") && !it.startsWith("org.springframework.web.client.")) ||
                    it.startsWith("com.eolentislabs.eolent.web")
            },
        )
    }

    @Test
    fun `the api layer does not reach into the persistence classes`() {
        // The EntityManager is handed to the stores by the auto-configuration, which is all the api layer does with it.
        assertEquals(
            emptyList(),
            violations("api") {
                (it.startsWith("jakarta.persistence") && it != "jakarta.persistence.EntityManager") ||
                    it.startsWith("org.hibernate")
            },
        )
    }

    @Test
    fun `projects depend only inwards`() {
        val allowed =
            mapOf(
                "domain" to emptySet(),
                "contracts" to emptySet(),
                "application" to setOf("domain", "contracts"),
                "infrastructure" to setOf("application", "domain", "contracts"),
                "api" to setOf("infrastructure", "application", "domain", "contracts"),
            )
        for ((layer, may) in allowed) {
            val text = File(root, "party-checks/eolent-party-checks-$layer/build.gradle.kts").readText()
            val used = Regex("""project\(":party-checks:eolent-party-checks-([a-z]+)"\)""").findAll(text).map { it.groupValues[1] }.toSet()
            assertTrue(may.containsAll(used), "$layer depends on ${used - may}")
        }
    }
}
