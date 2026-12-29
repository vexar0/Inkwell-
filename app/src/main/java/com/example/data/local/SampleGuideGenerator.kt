package com.example.data.local

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates a real, standards-compliant EPUB 2/3 archive on device containing a
 * Boox Palma 2 Pro calibration guide and a public-domain Meditations specimen so
 * users can immediately test pagination, typography, highlights, TOC, and physical
 * button mapping right out of the box.
 */
object SampleGuideGenerator {

    fun createPalmaCalibrationEpub(context: Context): File {
        val booksDir = File(context.filesDir, "books").apply { mkdirs() }
        val epubFile = File(booksDir, "palma_eink_calibration_guide.epub")

        ZipOutputStream(FileOutputStream(epubFile)).use { zip ->
            // 1. Stored uncompressed mimetype entry per EPUB spec
            val mimeBytes = "application/epub+zip".toByteArray(Charsets.UTF_8)
            val mimeEntry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimeBytes.size.toLong()
                compressedSize = mimeBytes.size.toLong()
                crc = CRC32().apply { update(mimeBytes) }.value
            }
            zip.putNextEntry(mimeEntry)
            zip.write(mimeBytes)
            zip.closeEntry()

            // 2. META-INF/container.xml
            writeTextEntry(
                zip,
                "META-INF/container.xml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
                  <rootfiles>
                    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
                  </rootfiles>
                </container>
                """.trimIndent()
            )

            // 3. OEBPS/content.opf
            writeTextEntry(
                zip,
                "OEBPS/content.opf",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="bookid">
                  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                    <dc:title>Palma 2 Pro Field Guide &amp; Meditations Specimen</dc:title>
                    <dc:creator>Inkwell Press &amp; Marcus Aurelius</dc:creator>
                    <dc:language>en</dc:language>
                    <dc:publisher>Inkwell E-Ink Calibration</dc:publisher>
                    <dc:date>2026</dc:date>
                  </metadata>
                  <manifest>
                    <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
                    <item id="ch1" href="chapter1.xhtml" media-type="application/xhtml+xml"/>
                    <item id="ch2" href="chapter2.xhtml" media-type="application/xhtml+xml"/>
                    <item id="ch3" href="chapter3.xhtml" media-type="application/xhtml+xml"/>
                  </manifest>
                  <spine toc="ncx">
                    <itemref idref="ch1"/>
                    <itemref idref="ch2"/>
                    <itemref idref="ch3"/>
                  </spine>
                </package>
                """.trimIndent()
            )

            // 4. OEBPS/toc.ncx
            writeTextEntry(
                zip,
                "OEBPS/toc.ncx",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
                  <head><meta name="dtb:uid" content="inkwell-palma-guide"/></head>
                  <docTitle><text>Palma 2 Pro Field Guide &amp; Meditations</text></docTitle>
                  <navMap>
                    <navPoint id="nav1" playOrder="1">
                      <navLabel><text>1. Hardware Button Mapping</text></navLabel>
                      <content src="chapter1.xhtml"/>
                    </navPoint>
                    <navPoint id="nav2" playOrder="2">
                      <navLabel><text>2. Z-Library EAPI &amp; Open Library</text></navLabel>
                      <content src="chapter2.xhtml"/>
                    </navPoint>
                    <navPoint id="nav3" playOrder="3">
                      <navLabel><text>3. Meditations — Book IV (Specimen)</text></navLabel>
                      <content src="chapter3.xhtml"/>
                    </navPoint>
                  </navMap>
                </ncx>
                """.trimIndent()
            )

            // 5. Chapters
            writeTextEntry(
                zip,
                "OEBPS/chapter1.xhtml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml">
                <head><title>Hardware Button Mapping</title></head>
                <body>
                  <h1>Chapter I: Hardware Button Mapping</h1>
                  <p>Welcome to Inkwell, an e-reader built from the ground up for the tall 6.13-inch E-Ink display and physical side keys of the Boox Palma 2 Pro.</p>
                  <p><strong>Volume Rocker Page Turns:</strong> Press Volume Down to advance to the next page and Volume Up to return to the previous page. Long-press either button to jump straight across chapters. If you hold your Palma in your right hand and prefer turning forward with your thumb resting high, enable <em>Invert Volume Buttons</em> in the Buttons tab.</p>
                  <blockquote>Tip: On Boox firmware, long-tap the Inkwell icon in the launcher, select Optimize, open the Others tab, and ensure Customize Buttons is set to Volume so hardware events pass directly to Inkwell.</blockquote>
                  <p><strong>Left Smart Button Calibration:</strong> The Palma 2 Pro's dedicated side Smart Button can trigger up to three distinct reading actions: Short Press (default: Full E-Ink Refresh to eliminate ghosting), Double Press (default: Toggle Bookmark), and Long Press (default: Open Reader Menu).</p>
                  <p>Because OEM firmware versions occasionally assign different raw Android KeyCodes to the Smart Button, open the Buttons tab and tap <em>Capture Hardware Key</em>, then press your physical Smart Button once to bind its exact keycode automatically.</p>
                  <p><strong>One-Handed Tap Zones:</strong> Tap the center of any page to reveal typography controls, table of contents, in-book search, and bookmarks. Long-press any paragraph to save a highlight with an optional margin note.</p>
                </body>
                </html>
                """.trimIndent()
            )

            writeTextEntry(
                zip,
                "OEBPS/chapter2.xhtml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml">
                <head><title>Z-Library EAPI &amp; Open Library</title></head>
                <body>
                  <h1>Chapter II: Direct Z-Library EAPI &amp; Open Library</h1>
                  <p>Inkwell connects directly to Z-Library's JSON mobile EAPI right from your Boox Palma 2 Pro—no self-hosted proxy server or companion computer required.</p>
                  <p><strong>1. Sign In or Paste Tokens:</strong> Open the Discover or Settings tab, choose your active Z-Library domain, and sign in with your account email and password (or paste your remix_userid and remix_userkey session tokens directly). Inkwell stores only session tokens—never your raw password—and displays your remaining daily download quota automatically.</p>
                  <p><strong>2. Open Library Hybrid Enrichment:</strong> Inkwell pairs Z-Library's downloadable EPUB and PDF editions with the free, keyless Open Library API to upgrade missing covers, pull editorial synopses, and display subject tags inside the Book Detail sheet.</p>
                  <p><strong>3. PDF Optimization for Palma:</strong> For academic papers and scanned books, open any PDF and toggle <em>Auto-Crop Margins</em> and <em>Contrast Boost</em> in the reader toolbar. Inkwell trims wide white page borders automatically so dense typography fills the narrow 6.13-inch screen cleanly.</p>
                </body>
                </html>
                """.trimIndent()
            )

            writeTextEntry(
                zip,
                "OEBPS/chapter3.xhtml",
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml">
                <head><title>Meditations — Book IV</title></head>
                <body>
                  <h1>Book IV — Marcus Aurelius</h1>
                  <p>That which rules within, when it is according to nature, is so affected with respect to the events which happen, that it always easily adapts itself to that which is possible and is presented to it.</p>
                  <p>For it requires no definite material, but it moves towards its purpose, under certain conditions however; and it makes a material for itself out of that which opposes it, as fire lays hold of what falls into it, by which a small light would have been extinguished: but when the fire is strong, it soon appropriates to itself the matter which is heaped on it, and consumes it, and rises higher by means of this very material.</p>
                  <p>Men seek retreats for themselves, houses in the country, sea-shores, and mountains; and thou too art wont to desire such things very much. But this is altogether a mark of the most common sort of men, for it is in thy power whenever thou shalt choose to retire into thyself.</p>
                  <blockquote>For nowhere either with more quiet or more freedom from trouble does a man retire than into his own soul, particularly when he has within him such thoughts that by looking into them he is immediately in perfect tranquillity.</blockquote>
                  <p>Constantly then give to thyself this retreat, and renew thyself; and let thy principles be brief and fundamental, which, as soon as thou shalt recur to them, will be sufficient to cleanse the soul completely, and to send thee back free from all discontent with the things to which thou returnest.</p>
                  <p>Take away thy opinion, and then there is taken away the complaint, "I have been harmed." Take away the complaint, "I have been harmed," and the harm is taken away.</p>
                  <p>The universe is transformation: life is opinion. Everything is only for a day, both that which remembers and that which is remembered. Observe constantly that all things take place by change, and accustom thyself to consider that the nature of the Universe loves nothing so much as to change the things which are and to make new things like them.</p>
                  <p>Try cycling between <strong>Literata</strong>, <strong>Newsreader</strong>, and <strong>Atkinson Hyperlegible</strong> from the reader toolbar to calibrate your ideal E-Ink reading rhythm, margins, and line height.</p>
                </body>
                </html>
                """.trimIndent()
            )
        }
        return epubFile
    }

    private fun writeTextEntry(zip: ZipOutputStream, name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
}
