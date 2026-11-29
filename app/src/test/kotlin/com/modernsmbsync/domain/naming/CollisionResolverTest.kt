package com.modernsmbsync.domain.naming

import org.junit.Assert.assertEquals
import org.junit.Test

class CollisionResolverTest {
    @Test
    fun firstClaimantInSortedOrderKeepsTheSanitizedName() {
        assertEquals(
            mapOf("a:b.txt" to "a_b.txt", "a?b.txt" to "a_b_1.txt", "a*b.txt" to "a_b_2.txt", "b.txt" to "b.txt"),
            CollisionResolver.resolve(listOf("b.txt", "a?b.txt", "a:b.txt", "a*b.txt")),
        )
    }

    @Test
    fun suffixGoesBeforeTheExtensionOrAtTheEnd() {
        assertEquals(
            mapOf("a:b" to "a_b", "a?b" to "a_b_1"),
            CollisionResolver.resolve(listOf("a:b", "a?b")),
        )
    }

    @Test
    fun claimedSuffixIsSkippedCaseInsensitively() {
        assertEquals(
            mapOf("A_B_1.TXT" to "A_B_1.TXT", "a:b.txt" to "a_b.txt", "a?b.txt" to "a_b_2.txt"),
            CollisionResolver.resolve(listOf("a:b.txt", "a?b.txt", "A_B_1.TXT")),
        )
    }

    @Test
    fun namesDifferingOnlyInCaseCollide() {
        assertEquals(
            mapOf("README.md" to "README.md", "Readme.md" to "Readme_1.md"),
            CollisionResolver.resolve(listOf("Readme.md", "README.md")),
        )
    }

    @Test
    fun directoryNamesAreHandledTheSameWay() {
        assertEquals(
            mapOf("Photos:2024" to "Photos_2024", "Photos?2024" to "Photos_2024_1", "con" to "_con"),
            CollisionResolver.resolve(listOf("Photos?2024", "Photos:2024", "con")),
        )
    }

    @Test
    fun reservedPartSuffixGetsAnUnderscore() {
        assertEquals(
            mapOf("x.smbsync.part" to "x.smbsync.part_", "Y.SMBSYNC.PART" to "Y.SMBSYNC.PART_"),
            CollisionResolver.resolve(listOf("x.smbsync.part", "Y.SMBSYNC.PART")),
        )
    }

    @Test
    fun repeatedRunsGiveTheIdenticalMapping() {
        val names = listOf("a:b.txt", "a?b.txt", "a_b.txt", "A_B.TXT", "c|d", "c<d", "c_d_1")
        val first = CollisionResolver.resolve(names)
        repeat(5) { assertEquals(first, CollisionResolver.resolve(names.shuffled())) }
    }
}
