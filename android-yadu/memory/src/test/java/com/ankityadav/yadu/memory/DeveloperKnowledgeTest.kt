package com.ankityadav.yadu.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperKnowledgeTest {

    private val entries = DeveloperKnowledgeSearchService.seedsToEntities(1000L)

    @Test
    fun catalogHasAtLeast75VerifiedEntriesAcrossAll12Categories() {
        assertTrue("Expected >= 75 entries, got ${entries.size}", entries.size >= 75)
        val categories = entries.map { it.category }.toSet()
        DeveloperKnowledgeCatalog.CATEGORIES.forEach { expected ->
            assertTrue("Missing category: $expected", expected in categories)
        }
        assertTrue(entries.all { it.isVerified && it.isPublic && it.scope == DeveloperKnowledgeCatalog.SCOPE_PUBLIC_DEVELOPER })
    }

    @Test
    fun matchesAll20OfficialPromptQuestionsAccurately() {
        val prompts = listOf(
            "Who developed you?",
            "Who created Yadu?",
            "Who built Yadu AI?",
            "Who is your developer?",
            "Who is the founder of Yadu AI?",
            "Tumhe kisne banaya?",
            "Yadu ko kisne develop kiya?",
            "Tumhara creator kaun hai?",
            "Yadu AI ka founder kaun hai?",
            "Ankit Yadav kaun hain?",
            "Who is Ankit Yadav?",
            "Tell me about Ankit Yadav",
            "Ankit Yadav ke baare mein batao",
            "Developer ke baare mein batao",
            "Ankit Yadav ki skills kya hain?",
            "What technologies were used to build Yadu?",
            "Why was Yadu AI created?",
            "Is Yadu AI offline or online?",
            "What is the architecture of Yadu AI?",
            "Who designed Yadu AI?"
        )

        prompts.forEach { q ->
            assertTrue("Should detect developer query: $q", DeveloperKnowledgeSearchService.isDeveloperKnowledgeQuery(q))
            val match = DeveloperKnowledgeSearchService.findBestMatch(q, entries)
            assertNotNull("No match for question: $q", match)
            assertTrue("Answer should reference Ankit Yadav or YADU AI for: $q",
                match!!.answer.contains("Ankit Yadav") || match.answer.contains("YADU AI"))
        }
    }

    @Test
    fun strictlyEnforcesPublicVsPrivateBoundaryAndNoHallucination() {
        val eduMatch = DeveloperKnowledgeSearchService.findBestMatch("What is Ankit Yadav's education?", entries)
        assertNotNull(eduMatch)
        assertFalse("Must not invent a university degree", eduMatch!!.answer.contains("IIT") || eduMatch.answer.contains("B.Tech"))

        val polluted = entries + DeveloperKnowledgeEntity(
            id = "private-leak",
            question = "Who is Ankit Yadav?",
            alternativeQuestions = "",
            answer = "Private secret bank pin 9999",
            category = "Developer Identity",
            language = "en",
            isVerified = true,
            isPublic = false,
            scope = DeveloperKnowledgeCatalog.SCOPE_PRIVATE_PERSONAL
        )
        val filteredMatch = DeveloperKnowledgeSearchService.findBestMatch("Who is Ankit Yadav?", polluted)
        assertNotNull(filteredMatch)
        assertFalse("Private scoped entry must never leak", filteredMatch!!.answer.contains("9999"))
        assertNull("Personal 'my education' must not trigger developer DB",
            DeveloperKnowledgeSearchService.findBestMatch("What is my education?", entries)
                .takeIf { !DeveloperKnowledgeSearchService.isDeveloperKnowledgeQuery("What is my education?") })
    }

    @Test
    fun blocksAllFirstPersonPersonalQueriesFromDeveloperKnowledge() {
        val personalQueries = listOf(
            "What is my education?",
            "Tell me about my college.",
            "What is my personal information?",
            "What do you know about me?",
            "What is my background?",
            "What is my academic background?",
            "What are my skills?",
            "Meri education kya hai?",
            "Mere college ke baare mein batao",
            "Yadu, what is my education?"
        )

        personalQueries.forEach { query ->
            assertTrue("Should classify as first-person personal: $query",
                DeveloperKnowledgeSearchService.isFirstPersonPersonalQuery(query))
            assertFalse("Should not classify personal query as developer query: $query",
                DeveloperKnowledgeSearchService.isDeveloperKnowledgeQuery(query))
            assertNull("findBestMatch must return null for personal query: $query",
                DeveloperKnowledgeSearchService.findBestMatch(query, entries))
        }
    }

    @Test
    fun matchesExplicitDeveloperQueriesEvenWithOverlappingTerms() {
        val developerQueries = listOf(
            "Who is Ankit Yadav?",
            "Who developed Yadu?",
            "What is the developer's role?",
            "What is Yadu AI?",
            "What is Ankit Yadav's education?",
            "Tell me about the developer's education",
            "Tell me about your developer"
        )

        developerQueries.forEach { query ->
            assertFalse("Developer query must not be classified as first-person personal: $query",
                DeveloperKnowledgeSearchService.isFirstPersonPersonalQuery(query))
            assertTrue("Should classify as developer query: $query",
                DeveloperKnowledgeSearchService.isDeveloperKnowledgeQuery(query))
            val match = DeveloperKnowledgeSearchService.findBestMatch(query, entries)
            assertNotNull("Expected verified developer match for: $query", match)
            assertEquals(DeveloperKnowledgeCatalog.SCOPE_PUBLIC_DEVELOPER, match!!.scope)
        }
    }
}
