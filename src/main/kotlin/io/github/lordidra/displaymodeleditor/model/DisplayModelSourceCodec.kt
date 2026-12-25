package io.github.lordidra.displaymodeleditor.model

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Base64

/** A first-line // display-model-editor:v1:<base64-json> comment shared by Java and Kotlin. */
public object DisplayModelSourceCodec {
    public const val PREFIX: String = "// display-model-editor:v1:"
    public const val MAX_SOURCE_BYTES: Int = 1_048_576
    public const val MAX_PAYLOAD_CHARS: Int = 4 * ((DisplayModelSnapshotJson.MAX_JSON_BYTES + 2) / 3)

    public fun comment(snapshot: DisplayModelSnapshot): String {
        val json = DisplayModelSnapshotJson.encode(snapshot).toByteArray(StandardCharsets.UTF_8)
        return PREFIX + Base64.getEncoder().encodeToString(json)
    }

    /** Prepends the snapshot comment to an LF-only constructor-body fragment and enforces size bounds. */
    public fun embed(source: String, snapshot: DisplayModelSnapshot): String {
        val sourceBytes = validateSourceSize(source)
        require('\r' !in source) { "Renderer output must use LF line endings" }
        require(source.lineSequence().none { it.startsWith(PREFIX) }) { "Renderer output contains a snapshot marker" }
        val marker = comment(snapshot)
        val totalChars = marker.length.toLong() + 1L + source.length.toLong()
        val totalBytes = marker.length.toLong() + 1L + sourceBytes.toLong()
        require(totalChars <= MAX_SOURCE_BYTES && totalBytes <= MAX_SOURCE_BYTES) { "Source file is too large" }
        return marker + "\n" + source
    }

    /** Reads only the envelope and JSON payload; fragment code is never compiled, parsed, or executed. */
    public fun extract(source: String): DisplayModelSnapshot {
        validateSourceSize(source)
        val firstLine = source.substringBefore('\n').removeSuffix("\r")
        require(firstLine.startsWith(PREFIX)) { "Missing display model snapshot comment" }
        require(source.lineSequence().drop(1).none { it.removeSuffix("\r").startsWith(PREFIX) }) {
            "Multiple display model snapshot comments"
        }
        val payload = firstLine.removePrefix(PREFIX)
        require(payload.isNotEmpty() && payload.length <= MAX_PAYLOAD_CHARS) { "Invalid snapshot payload size" }
        val bytes = try {
            Base64.getDecoder().decode(payload)
        } catch (exception: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid snapshot Base64", exception)
        }
        require(bytes.size <= DisplayModelSnapshotJson.MAX_JSON_BYTES) { "Snapshot JSON is too large" }
        require(Base64.getEncoder().encodeToString(bytes) == payload) { "Non-canonical snapshot Base64" }
        val json = try {
            StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (exception: CharacterCodingException) {
            throw IllegalArgumentException("Snapshot JSON is not UTF-8", exception)
        }
        return DisplayModelSnapshotJson.decode(json)
    }

    private fun validateSourceSize(source: String): Int {
        require(source.length <= MAX_SOURCE_BYTES) { "Source file is too large" }
        val bytes = source.toByteArray(StandardCharsets.UTF_8).size
        require(bytes <= MAX_SOURCE_BYTES) { "Source file is too large" }
        return bytes
    }
}
