package com.shabeki.player

import com.shabeki.player.data.model.AuthorProfileState
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import com.shabeki.player.data.model.matchesAuthor
import com.shabeki.player.data.model.normalizeAuthorName
import com.shabeki.player.data.model.partitionAuthorBooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthorMatchTest {

    @Test
    fun normalizeAuthorNameStripsDiacriticsPunctuationAndCollapsesSpaces() {
        assertEquals("jose saramago", normalizeAuthorName("  José   Saramago  "))
        assertEquals("emile zola", normalizeAuthorName("Émile Zola"))
        assertEquals("gabriel garcia marquez", normalizeAuthorName("Gabriel García-Márquez"))
        assertEquals("j r r tolkien", normalizeAuthorName("J.R.R. Tolkien"))
        assertEquals("j r r tolkien", normalizeAuthorName("J. R. R. Tolkien"))
        assertEquals("dostoevsky fyodor", normalizeAuthorName("Dostoevsky, Fyodor"))
        assertEquals("", normalizeAuthorName("   "))
    }

    @Test
    fun normalizeAuthorNamePreservesBengaliVowelSignsAndVirama() {
        val normalized = normalizeAuthorName("  রবীন্দ্রনাথ  ঠাকুর  ")
        assertEquals("রবীন্দ্রনাথ ঠাকুর", normalized)
    }

    @Test
    fun matchesAuthorHandlesInvertedNames() {
        assertTrue(matchesAuthor("Dostoevsky, Fyodor", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("Fyodor Dostoevsky", "Dostoevsky, Fyodor"))
        assertTrue(matchesAuthor("Dostoevsky, Fyodor, 1821-1881", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("García Márquez, Gabriel", "Gabriel Garcia Marquez"))
        assertTrue(matchesAuthor("ঠাকুর, রবীন্দ্রনাথ", "রবীন্দ্রনাথ ঠাকুর"))
        assertTrue(matchesAuthor("Tolstoy, Leo, translator", "Leo Tolstoy"))
    }

    @Test
    fun matchesAuthorHandlesMiddleInitialsAndMiddleNames() {
        assertTrue(matchesAuthor("J. R. R. Tolkien", "J.R.R. Tolkien"))
        assertTrue(matchesAuthor("J.R.R. Tolkien", "J. R. R. Tolkien"))
        assertTrue(matchesAuthor("Tolkien, J. R. R.", "J.R.R. Tolkien"))
        assertTrue(matchesAuthor("JRR Tolkien", "J. R. R. Tolkien"))
        assertTrue(matchesAuthor("J. R. R. Tolkien", "John Ronald Reuel Tolkien"))
        assertTrue(matchesAuthor("Fyodor M. Dostoevsky", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("Fyodor Dostoevsky", "Fyodor Mikhailovich Dostoevsky"))
        assertTrue(matchesAuthor("F. Dostoevsky", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("E. A. Poe", "Edgar Allan Poe"))
        assertTrue(matchesAuthor("Arthur Conan Doyle", "Arthur Doyle"))
        assertTrue(matchesAuthor("J. K. Rowling", "J. K. L. Rowling"))
    }

    @Test
    fun matchesAuthorHandlesDiacritics() {
        assertTrue(matchesAuthor("José Saramago", "Jose Saramago"))
        assertTrue(matchesAuthor("Émile Zola", "Emile Zola"))
        assertTrue(matchesAuthor("Antonín Dvořák", "Antonin Dvorak"))
        assertTrue(matchesAuthor("François-René de Chateaubriand", "Francois Rene de Chateaubriand"))
    }

    @Test
    fun matchesAuthorHandlesMultiAuthorStrings() {
        assertTrue(matchesAuthor("Leo Tolstoy; Fyodor Dostoevsky", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("Tolstoy, Leo; Dostoevsky, Fyodor", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("Leo Tolstoy, Fyodor Dostoevsky", "Leo Tolstoy"))
        assertTrue(matchesAuthor("Leo Tolstoy, Fyodor Dostoevsky", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("Tolstoy, Leo, and Dostoevsky, Fyodor", "Fyodor Dostoevsky"))
        assertTrue(matchesAuthor("Jane Austen & Charles Dickens", "Charles Dickens"))
        assertTrue(matchesAuthor("Jane Austen and Charles Dickens", "Jane Austen"))
        assertTrue(matchesAuthor("Dostoevsky, Fyodor, Tolstoy, Leo", "Leo Tolstoy"))
        assertTrue(matchesAuthor("Virginia Woolf / E. M. Forster", "E.M. Forster"))
        assertTrue(matchesAuthor("Mark Twain (Samuel Clemens)", "Mark Twain"))
    }

    @Test
    fun matchesAuthorGuardsAgainstShortSubstringAndMismatchedFalsePositives() {
        assertFalse(matchesAuthor("", "Fyodor Dostoevsky"))
        assertFalse(matchesAuthor("Fyodor Dostoevsky", ""))
        assertFalse(matchesAuthor("   ", "   "))
        assertFalse(matchesAuthor("Fyodor Dostoevsky", "Dost"))
        assertFalse(matchesAuthor("Fyodor Dostoevsky", "Do"))
        assertFalse(matchesAuthor("Fyodor Dostoevsky", "Fyodor"))
        assertFalse(matchesAuthor("Dostoevsky, Fyodor", "Dostoevsky"))
        assertFalse(matchesAuthor("Edgar Allan Poe", "Po"))
        assertFalse(matchesAuthor("Edgar Allan Poe", "Poe"))
        assertFalse(matchesAuthor("Alice Walker", "Ali"))
        assertFalse(matchesAuthor("Jane Austen", "Ann"))
        assertFalse(matchesAuthor("Leo Tolstoy", "Leo"))
        assertFalse(matchesAuthor("Leo Tolstoy", "Tolstoyevsky"))
        assertFalse(matchesAuthor("Charles Dickens", "Dick"))
        assertFalse(matchesAuthor("Jane Austen", "John Austen"))
        assertFalse(matchesAuthor("Arthur Miller", "Henry Miller"))
        assertFalse(matchesAuthor("J. Smith", "M. Smith"))
        assertFalse(matchesAuthor("Fyodor A. Dostoevsky", "Fyodor B. Dostoevsky"))
        assertFalse(matchesAuthor("J. K. Rowling", "J. R. Rowling"))
        assertFalse(matchesAuthor("Stephen King", "King"))
        assertFalse(matchesAuthor("Homer", "Hom"))
        assertFalse(matchesAuthor("রবীন্দ্রনাথ ঠাকুর", "রবী"))
    }

    @Test
    fun matchesAuthorMatchesExactMononyms() {
        assertTrue(matchesAuthor("Homer", "Homer"))
        assertTrue(matchesAuthor("Plato", "plato"))
        assertTrue(matchesAuthor("Li", "Li"))
        assertTrue(matchesAuthor("রবীন্দ্রনাথ ঠাকুর", "রবীন্দ্রনাথ ঠাকুর"))
    }

    @Test
    fun partitionAuthorBooksDeduplicatesAndSplitsIntoDisjointBuckets() {
        val savedEbook = book("eb_1", "Crime and Punishment", BookMediaType.EBOOK)
        val savedEbookDup = book("eb_1", "Crime and Punishment (dup)", BookMediaType.EBOOK)
        val savedAudio = book("ab_1", "The Idiot", BookMediaType.AUDIOBOOK)
        val ebook2 = book("eb_2", "The Brothers Karamazov", BookMediaType.EBOOK)
        val ebook2Dup = book("eb_2", "The Brothers Karamazov (dup)", BookMediaType.EBOOK)
        val ebook3 = book("eb_3", "Demons", BookMediaType.EBOOK)
        val audio2 = book("ab_2", "Notes from Underground", BookMediaType.AUDIOBOOK)
        val audio2Dup = book("ab_2", "Notes from Underground (dup)", BookMediaType.AUDIOBOOK)

        val (inLibrary, ebooks, audiobooks) = partitionAuthorBooks(
            books = listOf(savedEbook, savedEbookDup, ebook2, ebook2Dup, savedAudio, ebook3, audio2, audio2Dup),
            savedIds = setOf("eb_1", "ab_1", "missing_id")
        )

        assertEquals(listOf("eb_1", "ab_1"), inLibrary.map { it.id })
        assertEquals("Crime and Punishment", inLibrary.first().title)
        assertEquals(listOf("eb_2", "eb_3"), ebooks.map { it.id })
        assertEquals(listOf("ab_2"), audiobooks.map { it.id })

        val state = AuthorProfileState(
            authorName = "Fyodor Dostoevsky",
            localBooks = inLibrary,
            ebooks = ebooks,
            audiobooks = audiobooks
        )
        assertEquals("Fyodor Dostoevsky", state.authorName)
        assertFalse(state.isLoading)
    }

    private fun book(id: String, title: String, mediaType: BookMediaType): BookItem = BookItem(
        id = id,
        title = title,
        author = "Fyodor Dostoevsky",
        mediaType = mediaType
    )
}
