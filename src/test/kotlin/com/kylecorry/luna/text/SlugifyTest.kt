package com.kylecorry.luna.text

import com.kylecorry.lynx.checkProperty
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SlugifyTest {
    @Test
    fun slugIsStableAndContainsOnlyAllowedCharacters() {
        val alphabet = "AbC09-  _!@#éÅçßΣ你好\t\n"
        val valid = Regex("[a-z0-9-]*")
        checkProperty(seed = 11, generate = {
            List(nextInt(80)) { alphabet.random(this) }.joinToString("")
        }) { input ->
            val slug = input.slugify()
            valid.matches(slug) && slug.slugify() == slug
        }
    }


    @ParameterizedTest
    @CsvSource(
        "Hello, hello",
        "Hello World, hello-world",
        "Hello World!, hello-world",
        "test123, test123",
        "test 123, test-123",
        "test 123 test, test-123-test",
        "test'something, testsomething",
        "Hello World! é, hello-world-e",
        "he?llo world, hello-world",
        "HELLO WORLD, hello-world",
        "  hello    world  , hello-world",
        "?, ",
        ", ",
        "áéíóů, aeiou",
    )
    fun testSlugify(input: String?, expected: String?) {
        val actual = input.orEmpty().slugify()
        assertEquals(expected.orEmpty(), actual)
    }

}