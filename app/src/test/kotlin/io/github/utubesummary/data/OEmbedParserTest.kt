package io.github.utubesummary.data

import io.github.utubesummary.data.provider.parseOEmbed
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class OEmbedParserTest {

    @Test
    fun `title and channel are read from the answer`() {
        val info = parseOEmbed("""{"title":" My video ","author_name":"Some channel","type":"video"}""")

        assertEquals("My video", info?.title)
        assertEquals("Some channel", info?.author)
    }

    @Test
    fun `a missing channel is allowed`() {
        assertNull(parseOEmbed("""{"title":"Only title"}""")?.author)
    }

    @Test
    fun `no title, no JSON or an empty answer give nothing`() {
        assertNull(parseOEmbed("""{"author_name":"x"}"""))
        assertNull(parseOEmbed("""{"title":"  "}"""))
        assertNull(parseOEmbed("Unauthorized"))
        assertNull(parseOEmbed(""))
    }
}
