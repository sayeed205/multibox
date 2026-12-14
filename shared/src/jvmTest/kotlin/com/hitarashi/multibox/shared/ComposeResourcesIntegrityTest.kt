package com.hitarashi.multibox.shared

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertTrue
import org.w3c.dom.Element

class ComposeResourcesIntegrityTest {

    @Test
    fun noDuplicateResourceIdsAcrossValuesFiles() {
        val composeResourcesDir = resolveComposeResourcesDir()
        val duplicates = mutableListOf<String>()
        val dbFactory = DocumentBuilderFactory.newInstance()

        composeResourcesDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("values") }
            ?.sortedBy { it.name }
            ?.forEach { valuesDir ->
                val seen = mutableMapOf<Pair<String, String>, String>()
                valuesDir.listFiles()
                    ?.filter { it.isFile && it.extension == "xml" }
                    ?.sortedBy { it.name }
                    ?.forEach { xmlFile ->
                        val doc = dbFactory.newDocumentBuilder().parse(xmlFile)
                        val root = doc.documentElement ?: return@forEach
                        val children = root.childNodes
                        for (i in 0 until children.length) {
                            val node = children.item(i) as? Element ?: continue
                            val name = node.getAttribute("name")
                            if (name.isBlank()) continue
                            val key = node.tagName to name
                            val previous = seen.putIfAbsent(key, xmlFile.name)
                            if (previous != null) {
                                duplicates += "${valuesDir.name}: ${node.tagName}:$name in $previous and ${xmlFile.name}"
                            }
                        }
                    }
            }

        assertTrue(
            duplicates.isEmpty(),
            "Duplicate ComposeResources entries found (causes runtime IllegalStateException):\n${duplicates.joinToString("\n")}"
        )
    }

    @Test
    fun noRawQuoteBackslashEscapesInComposeResources() {
        val composeResourcesDir = resolveComposeResourcesDir()
        val badLines = mutableListOf<String>()

        composeResourcesDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("values") }
            ?.sortedBy { it.name }
            ?.forEach { valuesDir ->
                valuesDir.listFiles()
                    ?.filter { it.isFile && it.extension == "xml" }
                    ?.sortedBy { it.name }
                    ?.forEach { xmlFile ->
                        xmlFile.readLines().forEachIndexed { idx, line ->
                            if (line.contains("\\'") || line.contains("\\\"")) {
                                badLines += "${valuesDir.name}/${xmlFile.name}:${idx + 1}: ${line.trim()}"
                            }
                        }
                    }
            }

        assertTrue(
            badLines.isEmpty(),
            "Raw quote escapes found in ComposeResources XML:\n${badLines.joinToString("\n")}"
        )
    }

    @Test
    fun noUnsupportedPrintfFormatSpecifiersInComposeResources() {
        val composeResourcesDir = resolveComposeResourcesDir()
        val badLines = mutableListOf<String>()
        val unsupported = Regex("""%\d+\$(?:\d*0\d+d|[+\-]?\.\d+f)""")

        composeResourcesDir.listFiles()
            ?.filter { it.isDirectory && it.name.startsWith("values") }
            ?.sortedBy { it.name }
            ?.forEach { valuesDir ->
                valuesDir.listFiles()
                    ?.filter { it.isFile && it.extension == "xml" }
                    ?.sortedBy { it.name }
                    ?.forEach { xmlFile ->
                        xmlFile.readLines().forEachIndexed { idx, line ->
                            if (unsupported.containsMatchIn(line)) {
                                badLines += "${valuesDir.name}/${xmlFile.name}:${idx + 1}: ${line.trim()}"
                            }
                        }
                    }
            }

        assertTrue(
            badLines.isEmpty(),
            "Compose Multiplatform resources do not format printf width/precision specifiers:\n${badLines.joinToString("\n")}"
        )
    }

    private fun resolveComposeResourcesDir(): File {
        val candidates = listOf(
            File("src/commonMain/composeResources"),
            File("shared/src/commonMain/composeResources")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate shared/src/commonMain/composeResources from ${File(".").absolutePath}")
    }
}
