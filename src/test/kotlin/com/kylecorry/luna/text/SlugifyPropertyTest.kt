package com.kylecorry.luna.text

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import kotlin.random.Random

/**
 * Turning text into a URL friendly slug.
 * Generated: text with upper case, accents, punctuation, other scripts and whitespace.
 */
class SlugifyPropertyTest {

    private fun Random.text(): String {
        val characters = "AbC09-  _!@#éÅçßΣ你好\t\n"
        return List(edgeCaseInt(0..79)) { characters.random(this) }.joinToString("")
    }

    @Test
    fun `a slug only contains lower case letters, digits and dashes`() {
        checkThat(everySample { text() }).satisfies { input ->
            Regex("[a-z0-9-]*").matches(input.slugify())
        }
    }

    @Test
    fun `slugifying a slug does not change it`() {
        checkThat(everySample { text() }).satisfies { input ->
            val slug = input.slugify()
            slug.slugify() == slug
        }
    }
}
