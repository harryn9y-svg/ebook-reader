package com.ann.ebookreader.book

import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.SAXException
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.FilterReader
import java.io.InputStream
import java.io.Reader
import java.io.StringReader
import java.nio.charset.Charset
import javax.xml.parsers.SAXParserFactory

/** Goes through an XML file of any size without keeping it in memory. Names come without their prefix. */
internal abstract class XmlEvents : DefaultHandler() {

    abstract fun start(name: String, attributes: Attributes)
    open fun end(name: String) = Unit
    open fun text(chars: CharArray, from: Int, count: Int) = Unit

    /** The rest is of no interest. */
    protected fun stop(): Nothing = throw Stop()

    final override fun startElement(uri: String?, localName: String?, qName: String?, attributes: Attributes) = start(plain(localName, qName), attributes)
    final override fun endElement(uri: String?, localName: String?, qName: String?) = end(plain(localName, qName))
    final override fun characters(ch: CharArray, start: Int, length: Int) = text(ch, start, length)

    /** Never fetch external DTDs. */
    final override fun resolveEntity(publicId: String?, systemId: String?) = InputSource(StringReader(""))

    private fun plain(localName: String?, qName: String?) = (qName.orEmpty().ifEmpty { localName.orEmpty() }).substringAfter(':')

    private class Stop : SAXException("stop")

    /** Characters that XML forbids, and that are found in books all the same, must not make them unreadable. */
    private class Allowed(reader: Reader) : FilterReader(reader) {
        override fun read(): Int = super.read().let { if (it >= 0 && isBad(it.toChar())) ' '.code else it }

        override fun read(chars: CharArray, off: Int, len: Int): Int {
            val n = super.read(chars, off, len)
            for (i in off until off + n) if (isBad(chars[i])) chars[i] = ' '
            return n
        }

        private fun isBad(c: Char) = (c < ' ' && c != '\n' && c != '\t' && c != '\r') || c == '\uFFFE' || c == '\uFFFF'
    }

    companion object {
        private val ENCODING = Regex("^\\s*<\\?xml[^>]*encoding\\s*=\\s*[\"']([\\w.:\\-]+)")

        fun read(stream: InputStream, events: XmlEvents) {
            try {
                SAXParserFactory.newInstance().newSAXParser().parse(InputSource(Allowed(reader(stream))), events)
            } catch (_: Stop) {
                return
            } catch (e: SAXException) {
                throw BookException(BookError.CORRUPT, e)
            }
        }

        /** Android's parser itself knows few encodings, and FB2 files come in many. */
        private fun reader(stream: InputStream): Reader {
            val input = BufferedInputStream(stream)
            input.mark(HEAD)
            val head = ByteArray(HEAD)
            var n = 0
            while (n < HEAD) {
                val more = input.read(head, n, HEAD - n)
                if (more < 0) break
                n += more
            }
            input.reset()
            val mark = TextEncoding.byMark(head, n)
            if (mark != null) {
                repeat(mark.second) { input.read() }
                return input.reader(mark.first)
            }
            val charset = when {
                n >= 2 && head[0] == '<'.code.toByte() && head[1] == 0.toByte() -> Charsets.UTF_16LE
                n >= 2 && head[0] == 0.toByte() && head[1] == '<'.code.toByte() -> Charsets.UTF_16BE
                else -> ENCODING.find(String(head, 0, n, Charsets.ISO_8859_1))?.let { runCatching { Charset.forName(it.groupValues[1]) }.getOrNull() } ?: Charsets.UTF_8
            }
            return input.reader(charset)
        }

        private const val HEAD = 512
    }
}

/** By its name without the prefix. */
internal fun Attributes.plain(name: String): String? {
    for (i in 0 until length) if ((getQName(i).orEmpty().ifEmpty { getLocalName(i).orEmpty() }).substringAfter(':') == name) return getValue(i)
    return null
}
