package com.modernsmbsync.data.local

import com.modernsmbsync.fakes.FakeLocalFileRepository

class FakeLocalFileRepositoryTest : LocalFileRepositoryContract() {
    private val fake = FakeLocalFileRepository()
    private var next = 0

    override val repository: LocalFileRepository = fake
    override val unknownTreeUri = "content://fake/tree/unknown"

    override fun createTree(files: Map<String, String>, emptyDirs: List<String>): String =
        "content://fake/tree/t${next++}".also { fake.addTree(it, files, emptyDirs) }
}
