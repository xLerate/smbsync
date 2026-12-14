package com.modernsmbsync.data.smb

import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException

/** DCE/RPC + NDR byte fixtures for MS-SRVS NetrShareEnum level 1 (research R3). */
class SrvsvcClientTest {
    /** Replies to [NamedPipeTransport.transact] with the first queued PDU and to [read] with the next ones. */
    private class ScriptedPipe(vararg replies: ByteArray) : NamedPipeTransport {
        val replies = ArrayDeque(replies.toList())
        val sent = mutableListOf<ByteArray>()

        override fun transact(request: ByteArray): ByteArray {
            sent += request
            return replies.removeFirstOrNull() ?: throw IOException("no reply")
        }

        override fun read(): ByteArray = replies.removeFirstOrNull() ?: ByteArray(0)
    }

    private class Pdu {
        private val out = ByteArrayOutputStream()
        val size get() = out.size()

        fun u8(v: Int) = apply { out.write(v) }

        fun u16(v: Int) = apply { u8(v and 0xff).u8(v ushr 8 and 0xff) }

        fun u32(v: Long) = apply { u16((v and 0xffff).toInt()).u16((v ushr 16 and 0xffff).toInt()) }

        fun bytes(b: ByteArray) = apply { out.write(b) }

        fun align4() = apply { while (out.size() % 4 != 0) u8(0) }

        /** NDR conformant varying UTF-16LE string with terminator, followed by 4-byte alignment. */
        fun str(s: String, count: Int = s.length + 1) = apply {
            u32(count.toLong()).u32(0).u32(count.toLong())
            bytes((s + "\u0000").toByteArray(Charsets.UTF_16LE))
            align4()
        }

        fun build() = out.toByteArray()
    }

    private fun hex(s: String) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
        .map { it.toInt(16).toByte() }.toByteArray()

    private fun header(type: Int, flags: Int, length: Int, callId: Long) =
        Pdu().u8(5).u8(0).u8(type).u8(flags).bytes(hex("10 00 00 00")).u16(length).u16(0).u32(callId)

    private val ndr20 = hex("04 5d 88 8a eb 1c c9 11 9f e8 08 00 2b 10 48 60 02 00 00 00")

    private val bindAck = Pdu().also { body ->
        body.u16(4280).u16(4280).u32(0x12345)
        body.u16(13).bytes("\\PIPE\\srvsvc\u0000".toByteArray()).u8(0)
        body.u8(1).u8(0).u16(0).u16(0).u16(0).bytes(ndr20)
    }.build().let { header(12, 3, 16 + it.size, 1).bytes(it).build() }

    private fun bindNak() = header(13, 3, 16 + 4, 1).u16(2).u8(0).u8(0).build()

    private fun response(stub: ByteArray, flags: Int = 3, callId: Long = 2) =
        header(2, flags, 24 + stub.size, callId).u32(stub.size.toLong()).u16(0).u8(0).u8(0).bytes(stub).build()

    private fun fault(status: Long) = header(3, 3, 32, 2).u32(0).u16(0).u8(0).u8(0).u32(status).u32(0).build()

    private data class Entry(val name: String?, val type: Long, val remark: String?)

    private fun shareStub(
        entries: List<Entry>,
        count: Int = entries.size,
        werror: Long = 0,
        nameOverride: ((Pdu, String) -> Unit)? = null,
    ) = Pdu().apply {
        u32(1).u32(1).u32(0x20000)
        u32(count.toLong()).u32(0x20004)
        u32(count.toLong())
        var ref = 0x20008L
        entries.forEach { e ->
            u32(if (e.name != null) ref++ else 0).u32(e.type).u32(if (e.remark != null) ref++ else 0)
        }
        entries.forEach { e ->
            e.name?.let { if (nameOverride != null) nameOverride(this, it) else str(it) }
            e.remark?.let { str(it) }
        }
        u32(count.toLong())
        u32(0x30000).u32(0)
        u32(werror)
    }.build()

    private val shares = listOf(
        Entry("public", 0, "Family pics"),
        Entry("IPC$", 0x80000003, "IPC Service"),
        Entry("media", 0, ""),
    )

    private fun enumerate(vararg replies: ByteArray) =
        ScriptedPipe(bindAck, *replies).let { it to SrvsvcClient(it).netShareEnum("\\\\nas") }

    private fun SmbResult<*>.type() = (this as SmbResult.Err).type

    @Test
    fun bindRequestBytes() {
        val (pipe, _) = enumerate(response(shareStub(shares)))

        val expected = hex(
            """
            05 00 0b 03 10 00 00 00 48 00 00 00 01 00 00 00
            b8 10 b8 10 00 00 00 00 01 00 00 00
            00 00 01 00
            c8 4f 32 4b 70 16 d3 01 12 78 5a 47 bf 6e e1 88 03 00 00 00
            04 5d 88 8a eb 1c c9 11 9f e8 08 00 2b 10 48 60 02 00 00 00
            """,
        )
        assertArrayEquals(expected, pipe.sent[0])
    }

    @Test
    fun netShareEnumLevel1RequestBytes() {
        val (pipe, _) = enumerate(response(shareStub(shares)))

        val expected = hex(
            """
            05 00 00 03 10 00 00 00 54 00 00 00 02 00 00 00
            3c 00 00 00 00 00 0f 00
            00 00 02 00 06 00 00 00 00 00 00 00 06 00 00 00
            5c 00 5c 00 6e 00 61 00 73 00 00 00
            01 00 00 00 01 00 00 00 04 00 02 00 00 00 00 00 00 00 00 00
            ff ff ff ff 08 00 02 00 00 00 00 00
            """,
        )
        assertArrayEquals(expected, pipe.sent[1])
    }

    @Test
    fun responseIsDecoded() {
        val (_, result) = enumerate(response(shareStub(shares)))

        assertEquals(
            SmbResult.Ok(
                listOf(
                    RawShare("public", 0, "Family pics"),
                    RawShare("IPC$", 0x80000003.toInt(), "IPC Service"),
                    RawShare("media", 0, ""),
                ),
            ),
            result,
        )
    }

    @Test
    fun nullRemarkIsEmpty() {
        val (_, result) = enumerate(response(shareStub(listOf(Entry("x", 0, null)))))

        assertEquals(SmbResult.Ok(listOf(RawShare("x", 0, ""))), result)
    }

    @Test
    fun emptyListHasNullBuffer() {
        val stub = Pdu().u32(1).u32(1).u32(0x20000).u32(0).u32(0).u32(0).u32(0).u32(0).build()

        assertEquals(SmbResult.Ok(emptyList<RawShare>()), enumerate(response(stub)).second)
    }

    @Test
    fun fragmentedResponseIsReassembled() {
        val stub = shareStub(shares)
        val cut = 37
        val first = response(stub.copyOfRange(0, cut), flags = 1)
        val last = response(stub.copyOfRange(cut, stub.size), flags = 2)

        assertEquals(3, (enumerate(first, last).second as SmbResult.Ok).value.size)
    }

    @Test
    fun bindNakIsUnknown() {
        val pipe = ScriptedPipe(bindNak())

        assertEquals(SmbErrorType.UNKNOWN, SrvsvcClient(pipe).netShareEnum("\\\\nas").type())
        assertEquals(1, pipe.sent.size)
    }

    @Test
    fun faultAccessDeniedIsAccessDenied() {
        assertEquals(SmbErrorType.ACCESS_DENIED, enumerate(fault(5)).second.type())
    }

    @Test
    fun otherFaultIsUnknown() {
        assertEquals(SmbErrorType.UNKNOWN, enumerate(fault(0x1c010002)).second.type())
    }

    @Test
    fun werrorAccessDeniedIsAccessDenied() {
        assertEquals(SmbErrorType.ACCESS_DENIED, enumerate(response(shareStub(emptyList(), werror = 5))).second.type())
    }

    @Test
    fun malformedResponsesAreUnknownAndNeverThrow() {
        val good = response(shareStub(shares))
        val cases = mapOf(
            "garbage" to hex("de ad be ef"),
            "empty" to ByteArray(0),
            "frag length too big" to good.copyOf().also { it[8] = 0xff.toByte() },
            "frag length too small" to good.copyOf().also { it[8] = 4 },
            "truncated stub" to response(shareStub(shares).copyOfRange(0, 40)),
            "wrong call id" to response(shareStub(shares), callId = 9),
            "big-endian drep" to good.copyOf().also { it[4] = 0 },
            "count over 10,000" to response(shareStub(emptyList(), count = 10_001)),
            "string over 256 chars" to response(shareStub(listOf(Entry("a".repeat(257), 0, null)))),
            "string count lies" to response(
                shareStub(listOf(Entry("abc", 0, null))) { pdu, s -> pdu.str(s, count = 4_000) },
            ),
            "missing last fragment" to response(shareStub(shares), flags = 1),
        )
        cases.forEach { (name, reply) ->
            val result = runCatching { enumerate(reply).second }
            assertEquals(name, SmbErrorType.UNKNOWN, result.getOrThrow().type())
        }
    }

    @Test
    fun malformedBindAckIsUnknown() {
        val rejected = bindAck.copyOf().also { it[44] = 2 }
        val pipe = ScriptedPipe(rejected)

        assertEquals(SmbErrorType.UNKNOWN, SrvsvcClient(pipe).netShareEnum("\\\\nas").type())
        assertEquals(SmbErrorType.UNKNOWN, SrvsvcClient(ScriptedPipe(bindAck.copyOf(20))).netShareEnum("x").type())
    }
}
