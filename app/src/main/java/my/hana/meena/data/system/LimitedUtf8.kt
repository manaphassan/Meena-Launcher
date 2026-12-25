package my.hana.meena.data.system

import java.io.ByteArrayOutputStream
import java.io.InputStream

internal class FileTooLarge : IllegalArgumentException()

internal fun readLimitedUtf8(input: InputStream, maxBytes: Int): String {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer, 0, minOf(buffer.size, maxBytes - bytes.size() + 1))
        if (count == -1) break
        require(count > 0)
        if (bytes.size() + count > maxBytes) throw FileTooLarge()
        bytes.write(buffer, 0, count)
    }
    return bytes.toByteArray().decodeToString(throwOnInvalidSequence = true)
}
