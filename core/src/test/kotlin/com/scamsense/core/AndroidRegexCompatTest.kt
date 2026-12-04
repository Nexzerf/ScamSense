package com.scamsense.core

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Android runs regexes on ICU, not the JDK engine, and ICU rejects some JDK-only syntax.
 * The JVM unit tests cannot see that, and it once broke the AI checker on phones
 * (`(?U)` in UnigramTokenizer made the class fail to load), so main code must not use it.
 */
class AndroidRegexCompatTest {
    @Test fun mainCodeAvoidsJdkOnlyRegexSyntax() {
        val bad = listOf("(?U)", "UNICODE_CHARACTER_CLASS", "\\p{java", "\\p{Is")
        val hits = File("src/main/kotlin").walk().filter { it.extension == "kt" }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                bad.firstOrNull { it in line }?.let { "${f.name}:${i + 1}: $it" }
            }
        }.toList()
        assertTrue("JDK-only regex syntax (fails on Android):\n" + hits.joinToString("\n"), hits.isEmpty())
    }
}
