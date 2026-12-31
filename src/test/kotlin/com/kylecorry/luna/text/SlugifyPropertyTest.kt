package com.kylecorry.luna.text

import com.kylecorry.lynx.anyString
import com.kylecorry.lynx.checkThat
import org.junit.jupiter.api.Test

/**
 * Turning text into a URL friendly slug.
 * Generated: text with upper case, accents, punctuation, other scripts and whitespace.
 */
class SlugifyPropertyTest {

    private fun anyText() = anyString(0..79, "AbC09-  _!@#éÅçßΣ你好\t\n".map { it.toString() })

    @Test
    fun `a slug only contains lower case letters, digits and dashes`() {
        checkThat(anyText()).satisfies { input ->
            Regex("[a-z0-9-]*").matches(input.slugify())
        }
    }

    @Test
    fun `slugifying a slug does not change it`() {
        checkThat(anyText()).satisfies { input ->
            val slug = input.slugify()
            slug.slugify() == slug
        }
    }
}
