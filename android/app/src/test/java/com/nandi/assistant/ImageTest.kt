package com.nandi.assistant

import com.nandi.assistant.knowledge.embedding.Embedder
import com.nandi.assistant.knowledge.search.ImageSearcher
import com.nandi.assistant.knowledge.search.RetrievalTuning
import com.nandi.assistant.knowledge.store.MyObjectBox
import com.nandi.assistant.knowledge.store.ObjectBoxImageStore
import io.objectbox.BoxStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class ImageTest {
    @get:Rule val temporary = TemporaryFolder()

    private lateinit var box: BoxStore
    private lateinit var store: ObjectBoxImageStore

    private class FakeEmbedder(var onQuery: suspend () -> FloatArray) : Embedder {
        override val modelId = "test-model"
        override val dimensions = 768
        override suspend fun embedDocuments(texts: List<String>) = texts.map { FloatArray(768) }
        override suspend fun embedQuery(text: String) = onQuery()
    }

    private fun axis(i: Int) = FloatArray(768).also { it[i] = 1f }

    @Before fun open() {
        box = MyObjectBox.builder().directory(temporary.newFolder("db")).build()
        store = ObjectBoxImageStore(box, temporary.newFolder("images"))
    }

    @After fun close() {
        box.close()
    }

    private fun add(title: String, description: String, axis: Int? = null, sha: String = "sha-$title") =
        store.add(title, description, sha, ByteArray(8) { 1 }, if (axis == null) "" else "test-model", axis?.let(::axis))

    private fun searcher(embedder: FakeEmbedder, tuning: RetrievalTuning = RetrievalTuning()) =
        ImageSearcher(store, embedder) { tuning }

    // ---- store ----

    @Test fun addWritesTheFileAndDeleteRemovesRowAndFile() {
        val id = add("School", "School building", 0)
        assertTrue(store.fileOf(id).isFile)
        assertEquals(id, store.findBySha("sha-School")?.id)
        store.delete(id)
        assertFalse(store.fileOf(id).exists())
        assertNull(store.findBySha("sha-School"))
    }

    @Test fun switchedOffPicturesAreNotSearchable() {
        val on = add("School", "School building", 0)
        val off = add("Park", "City park", 1)
        store.setEnabled(off, false)
        assertEquals(listOf(on), store.searchable().map { it.id })
        assertEquals(listOf(on), store.nearest(axis(0), 5).map { it.image.id })
    }

    @Test fun aPictureWhoseFileIsGoneIsNotSearchable() {
        val id = add("School", "School building", 0)
        store.fileOf(id).delete()
        assertTrue(store.searchable().isEmpty())
    }

    @Test fun updateChangesTheTextAndVector() {
        val id = add("School", "School building", null)
        assertFalse(store.searchable().single().embedded)
        store.update(id, "College", "College campus", "test-model", axis(2))
        val image = store.searchable().single()
        assertEquals("College", image.title)
        assertTrue(image.embedded)
    }

    // ---- searcher ----

    @Test fun theNearestDescriptionWinsAndTheOthersAreNotShown() = runBlocking {
        val school = add("School", "School building front view", 0)
        add("Park", "City park with trees", 1)
        val found = searcher(FakeEmbedder { axis(0) }).find("show me school image")
        assertEquals(school, found?.id)
        assertEquals("School", found?.title)
        assertTrue(found!!.path.endsWith("$school.jpg"))
    }

    @Test fun aRequestFarFromEveryDescriptionShowsNothing() = runBlocking {
        add("School", "School building front view", 0)
        add("Park", "City park with trees", 1)
        assertNull(searcher(FakeEmbedder { axis(5) }).find("show me the moon"))
    }

    @Test fun keywordsFindThePictureWhenTheRequestCannotBeEmbedded() = runBlocking {
        add("School", "School building front view", 0)
        val park = add("Park", "City park with trees", 1)
        val found = searcher(FakeEmbedder { throw IOException("offline") }).find("show me park photo")
        assertEquals(park, found?.id)
    }

    @Test fun aPictureWithoutAVectorIsStillFoundByKeywords() = runBlocking {
        val school = add("School", "School building front view", null)
        assertEquals(school, searcher(FakeEmbedder { axis(0) }).find("school image")?.id)
    }

    @Test fun noPicturesMeansNoMatch() = runBlocking {
        assertNull(searcher(FakeEmbedder { axis(0) }).find("show me school image"))
    }

    @Test fun vectorsFromAnotherModelAreIgnored() = runBlocking {
        store.add("School", "School building", "sha-x", ByteArray(4), "old-model", axis(0))
        assertNull(searcher(FakeEmbedder { axis(0) }).find("zzz qqq"))
    }

    // ---- request wording ----

    @Test fun requestWordsAreStrippedFromTheSubject() {
        assertEquals("school", ImageSearcher.subjectOf("Show me the school image please"))
        assertEquals("school", ImageSearcher.subjectOf("school ki photo dikhao"))
    }

    @Test fun aRequestOfOnlyFillerKeepsTheWholeText() {
        assertNotNull(ImageSearcher.subjectOf("show me a picture").takeIf { it.isNotBlank() })
    }
}
