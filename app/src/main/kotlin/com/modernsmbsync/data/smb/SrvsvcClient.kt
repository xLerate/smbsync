package com.modernsmbsync.data.smb

import com.modernsmbsync.domain.model.ShareInfo
import com.modernsmbsync.domain.model.SmbErrorType
import com.modernsmbsync.domain.model.SmbResult
import java.io.ByteArrayOutputStream

/** One message-mode pipe exchange: [transact] writes a PDU and returns the reply; [read] returns the next one. */
internal interface NamedPipeTransport {
    fun transact(request: ByteArray): ByteArray

    fun read(): ByteArray
}

/** A share as NetrShareEnum level 1 reports it; [type] holds the raw `STYPE_*` bits. */
data class RawShare(val name: String, val type: Int, val remark: String)

private const val STYPE_MASK = 0x0FFFFFFF
private const val STYPE_DISKTREE = 0
private const val MAX_REMARK_LENGTH = 120

/** FR-004: disk shares only, hidden (`$`) shares dropped, remarks shortened, sorted case-insensitively. */
fun List<RawShare>.visibleShares(): List<ShareInfo> = this
    .filter { (it.type and STYPE_MASK) == STYPE_DISKTREE && !it.name.endsWith("$") && it.name.isNotBlank() }
    .map { ShareInfo(it.name, it.remark.take(MAX_REMARK_LENGTH)) }
    .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })

/**
 * Minimal MS-SRVS client: DCE/RPC bind to `srvsvc` and NetrShareEnum (opnum 15) at level 1, NDR in pure Kotlin
 * (research R3). Malformed or unexpected replies yield [SmbErrorType.UNKNOWN]; only transport errors propagate.
 */
internal class SrvsvcClient(
    private val pipe: NamedPipeTransport,
    private val messages: SmbErrorMessages = SmbErrorMessages { it.name },
) {
    fun netShareEnum(serverName: String): SmbResult<List<RawShare>> {
        val bindReply = pipe.transact(bindPdu())
        decoding(err(SmbErrorType.UNKNOWN)) { checkBindAck(bindReply) }?.let { return it }

        var reply = pipe.transact(requestPdu(serverName))
        val stub = ByteArrayOutputStream()
        var fragments = 0
        while (true) {
            val current = reply
            val fragment = decoding<Fragment>(Fragment.Failed(SmbErrorType.UNKNOWN)) {
                parseResponse(current, first = fragments == 0)
            }
            when (fragment) {
                is Fragment.Failed -> return err(fragment.type)

                is Fragment.Data -> {
                    if (stub.size() + fragment.stub.size > MAX_STUB_BYTES) return err(SmbErrorType.UNKNOWN)
                    stub.write(fragment.stub)
                    if (fragment.last) break
                }
            }
            if (++fragments >= MAX_FRAGMENTS) return err(SmbErrorType.UNKNOWN)
            reply = pipe.read()
        }
        return decoding(err(SmbErrorType.UNKNOWN)) { decodeShares(stub.toByteArray()) }
    }

    private sealed interface Fragment {
        class Data(val stub: ByteArray, val last: Boolean) : Fragment

        class Failed(val type: SmbErrorType) : Fragment
    }

    private class Malformed : Exception()

    /** Runs a decoder; any decoding failure yields [malformed] instead of an exception. */
    private inline fun <T> decoding(malformed: T, block: () -> T): T = try {
        block()
    } catch (_: Malformed) {
        malformed
    } catch (_: RuntimeException) {
        malformed
    }

    private fun err(type: SmbErrorType) = SmbResult.Err(type, messages.messageFor(type))

    /** `null` when the bind was accepted. */
    private fun checkBindAck(bytes: ByteArray): SmbResult.Err? {
        val pdu = parseHeader(bytes, BIND_CALL_ID)
        if (pdu.type != PTYPE_BIND_ACK) return err(SmbErrorType.UNKNOWN)
        val r = Reader(bytes, HEADER_SIZE)
        r.u16()
        r.u16()
        r.u32()
        val secondaryAddressLength = r.u16()
        r.skip(secondaryAddressLength)
        r.align(4)
        val results = r.u8()
        r.skip(3)
        if (results < 1) throw Malformed()
        val result = r.u16()
        r.u16()
        val syntax = r.bytes(NDR_SYNTAX.size)
        return if (result == 0 && syntax.contentEquals(NDR_SYNTAX)) null else err(SmbErrorType.UNKNOWN)
    }

    private fun parseResponse(bytes: ByteArray, first: Boolean): Fragment {
        val pdu = parseHeader(bytes, REQUEST_CALL_ID)
        return when (pdu.type) {
            PTYPE_RESPONSE -> {
                if (first != (pdu.flags and PFC_FIRST_FRAG != 0)) throw Malformed()
                if (bytes.size < HEADER_SIZE + 8) throw Malformed()
                Fragment.Data(bytes.copyOfRange(HEADER_SIZE + 8, bytes.size), pdu.flags and PFC_LAST_FRAG != 0)
            }

            PTYPE_FAULT -> {
                val status = Reader(bytes, HEADER_SIZE + 8).u32()
                Fragment.Failed(if (status == NCA_ACCESS_DENIED) SmbErrorType.ACCESS_DENIED else SmbErrorType.UNKNOWN)
            }

            else -> throw Malformed()
        }
    }

    private class Header(val type: Int, val flags: Int)

    private fun parseHeader(bytes: ByteArray, callId: Long): Header {
        if (bytes.size < HEADER_SIZE) throw Malformed()
        val r = Reader(bytes, 0)
        val version = r.u8()
        val minor = r.u8()
        val type = r.u8()
        val flags = r.u8()
        val dataRepresentation = r.u8()
        r.skip(3)
        val fragmentLength = r.u16()
        val authLength = r.u16()
        val id = r.u32()
        val valid = version == 5 && minor == 0 && dataRepresentation == DREP_LITTLE_ENDIAN_ASCII &&
            fragmentLength == bytes.size && authLength == 0 && id == callId
        if (!valid) throw Malformed()
        return Header(type, flags)
    }

    private fun decodeShares(stub: ByteArray): SmbResult<List<RawShare>> {
        val r = Reader(stub, 0)
        if (r.u32() != LEVEL_1 || r.u32() != LEVEL_1) throw Malformed()
        val shares = mutableListOf<RawShare>()
        if (r.u32() != 0L) {
            val entries = r.count()
            val buffer = r.u32()
            if (buffer == 0L) {
                if (entries != 0) throw Malformed()
            } else {
                if (r.count() != entries) throw Malformed()
                val headers = List(entries) { Triple(r.u32(), r.u32(), r.u32()) }
                for ((namePointer, type, remarkPointer) in headers) {
                    val name = if (namePointer != 0L) r.string() else ""
                    val remark = if (remarkPointer != 0L) r.string() else ""
                    shares += RawShare(name, type.toInt(), remark)
                }
            }
        }
        r.u32()
        if (r.u32() != 0L) r.u32()
        return when (r.u32()) {
            WERR_OK, WERR_MORE_DATA -> SmbResult.Ok(shares)
            WERR_ACCESS_DENIED -> err(SmbErrorType.ACCESS_DENIED)
            else -> err(SmbErrorType.UNKNOWN)
        }
    }

    /** Bounds-checked little-endian NDR reader; alignment is relative to the start of [bytes]. */
    private class Reader(private val bytes: ByteArray, private var position: Int) {
        private fun need(n: Int) {
            if (n < 0 || position + n > bytes.size) throw Malformed()
        }

        fun u8(): Int {
            need(1)
            return bytes[position++].toInt() and 0xff
        }

        fun u16(): Int = u8() or (u8() shl 8)

        fun u32(): Long = u16().toLong() or (u16().toLong() shl 16)

        fun count(): Int = u32().also { if (it > MAX_ENTRIES) throw Malformed() }.toInt()

        fun skip(n: Int) {
            need(n)
            position += n
        }

        fun bytes(n: Int): ByteArray {
            need(n)
            return bytes.copyOfRange(position, position + n).also { position += n }
        }

        fun align(n: Int) {
            val padding = (n - position % n) % n
            skip(padding.coerceAtMost(bytes.size - position))
        }

        /** Conformant varying UTF-16LE string. */
        fun string(): String {
            align(4)
            val max = u32()
            val offset = u32()
            val actual = u32()
            if (max > MAX_STRING_UNITS || actual > max || offset != 0L) throw Malformed()
            val text = String(bytes(actual.toInt() * 2), Charsets.UTF_16LE).trimEnd('\u0000')
            align(4)
            return text
        }
    }

    private class Writer {
        private val out = ByteArrayOutputStream()
        val size get() = out.size()

        fun u8(v: Int) = apply { out.write(v and 0xff) }

        fun u16(v: Int) = apply { u8(v).u8(v ushr 8) }

        fun u32(v: Long) = apply { u16((v and 0xffff).toInt()).u16((v ushr 16 and 0xffff).toInt()) }

        fun bytes(b: ByteArray) = apply { out.write(b) }

        fun align4() = apply { while (out.size() % 4 != 0) u8(0) }

        fun build(): ByteArray = out.toByteArray()
    }

    private fun header(type: Int, length: Int, callId: Long) = Writer()
        .u8(5).u8(0).u8(type).u8(PFC_FIRST_FRAG or PFC_LAST_FRAG)
        .u8(DREP_LITTLE_ENDIAN_ASCII).u8(0).u8(0).u8(0)
        .u16(length).u16(0).u32(callId)

    private fun bindPdu(): ByteArray {
        val body = Writer()
            .u16(MAX_FRAGMENT).u16(MAX_FRAGMENT).u32(0)
            .u8(1).u8(0).u16(0)
            .u16(0).u8(1).u8(0)
            .bytes(SRVSVC_SYNTAX)
            .bytes(NDR_SYNTAX)
            .build()
        return header(PTYPE_BIND, HEADER_SIZE + body.size, BIND_CALL_ID).bytes(body).build()
    }

    private fun requestPdu(serverName: String): ByteArray {
        val units = serverName.length + 1L
        val stub = Writer()
            .u32(REFERENT_SERVER_NAME).u32(units).u32(0).u32(units)
            .bytes((serverName + "\u0000").toByteArray(Charsets.UTF_16LE)).align4()
            .u32(LEVEL_1).u32(LEVEL_1).u32(REFERENT_CONTAINER).u32(0).u32(0)
            .u32(PREFERRED_MAX_LENGTH)
            .u32(REFERENT_RESUME_HANDLE).u32(0)
            .build()
        return header(PTYPE_REQUEST, HEADER_SIZE + 8 + stub.size, REQUEST_CALL_ID)
            .u32(stub.size.toLong()).u16(0).u16(OPNUM_NETR_SHARE_ENUM)
            .bytes(stub)
            .build()
    }

    private companion object {
        const val HEADER_SIZE = 16
        const val PTYPE_REQUEST = 0
        const val PTYPE_RESPONSE = 2
        const val PTYPE_FAULT = 3
        const val PTYPE_BIND = 11
        const val PTYPE_BIND_ACK = 12
        const val PFC_FIRST_FRAG = 0x01
        const val PFC_LAST_FRAG = 0x02
        const val DREP_LITTLE_ENDIAN_ASCII = 0x10
        const val MAX_FRAGMENT = 4280
        const val BIND_CALL_ID = 1L
        const val REQUEST_CALL_ID = 2L
        const val OPNUM_NETR_SHARE_ENUM = 15
        const val LEVEL_1 = 1L
        const val REFERENT_SERVER_NAME = 0x00020000L
        const val REFERENT_CONTAINER = 0x00020004L
        const val REFERENT_RESUME_HANDLE = 0x00020008L
        const val PREFERRED_MAX_LENGTH = 0xFFFFFFFFL
        const val NCA_ACCESS_DENIED = 0x00000005L
        const val WERR_OK = 0L
        const val WERR_ACCESS_DENIED = 5L
        const val WERR_MORE_DATA = 234L
        const val MAX_ENTRIES = 10_000L
        const val MAX_STRING_UNITS = 257L // 256 characters plus terminator
        const val MAX_STUB_BYTES = 4 * 1024 * 1024
        const val MAX_FRAGMENTS = 1_024

        /** SRVSVC 4b324fc8-1670-01d3-1278-5a47bf6ee188 v3.0. */
        val SRVSVC_SYNTAX = byteArrayOf(
            0xc8, 0x4f, 0x32, 0x4b, 0x70, 0x16, 0xd3, 0x01, 0x12, 0x78, 0x5a, 0x47, 0xbf, 0x6e, 0xe1, 0x88,
            0x03, 0x00, 0x00, 0x00,
        )

        /** NDR transfer syntax 8a885d04-1ceb-11c9-9fe8-08002b104860 v2. */
        val NDR_SYNTAX = byteArrayOf(
            0x04, 0x5d, 0x88, 0x8a, 0xeb, 0x1c, 0xc9, 0x11, 0x9f, 0xe8, 0x08, 0x00, 0x2b, 0x10, 0x48, 0x60,
            0x02, 0x00, 0x00, 0x00,
        )

        fun byteArrayOf(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }
    }
}
