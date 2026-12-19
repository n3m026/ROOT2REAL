package io.github.luffy016.apply

import kotlinx.datetime.LocalDate

/** A tiny XML tree: enough for the parts of an .xlsx file (no DTDs, no namespaces beyond prefixes). */
internal class Node(val name: String, val attrs: Map<String, String>, val children: MutableList<Node> = mutableListOf(), var text: String = "") {
    fun all(local: String): Sequence<Node> = sequence { for (c in children) { if (c.name == local) yield(c); yieldAll(c.all(local)) } }
    fun child(local: String) = children.firstOrNull { it.name == local }
    /** All text inside, in document order. */
    fun deepText(): String = if (children.isEmpty()) text else text + children.joinToString("") { it.deepText() }
}

internal object Xml {
    fun parse(s: String): Node {
        val root = Node("#root", emptyMap()); val stack = ArrayDeque(listOf(root)); var i = 0
        while (i < s.length) {
            if (s[i] != '<') {
                val end = s.indexOf('<', i).let { if (it < 0) s.length else it }
                stack.last().let { it.text += unescape(s.substring(i, end)) }; i = end; continue
            }
            when {
                s.startsWith("<?", i) -> i = s.indexOf("?>", i) + 2
                s.startsWith("<!--", i) -> i = s.indexOf("-->", i) + 3
                s.startsWith("<![CDATA[", i) -> { val e = s.indexOf("]]>", i); stack.last().text += s.substring(i + 9, e); i = e + 3 }
                s.startsWith("<!", i) -> i = s.indexOf('>', i) + 1
                s.startsWith("</", i) -> { stack.removeLast(); i = s.indexOf('>', i) + 1 }
                else -> {
                    val end = tagEnd(s, i); val selfClose = s[end - 1] == '/'
                    val body = s.substring(i + 1, if (selfClose) end - 1 else end).trim()
                    val name = body.substringBefore(' ').substringBefore('\t').substringBefore('\n').substringBefore('\r')
                    val attrs = ATTR.findAll(body.removePrefix(name)).associate { it.groupValues[1].substringAfter(':') to unescape(it.groupValues[3]) }
                    val n = Node(name.substringAfter(':'), attrs); stack.last().children += n
                    if (!selfClose) stack.addLast(n)
                    i = end + 1
                }
            }
        }
        return root
    }

    private val ATTR = Regex("""([\w:.-]+)\s*=\s*(["'])(.*?)\2""", RegexOption.DOT_MATCHES_ALL)
    private fun tagEnd(s: String, from: Int): Int { var q: Char? = null; for (j in from until s.length) { val c = s[j]; if (q != null) { if (c == q) q = null } else if (c == '"' || c == '\'') q = c else if (c == '>') return j }; error("Broken XML in the workbook.") }

    fun unescape(t: String): String = if ('&' !in t) t else Regex("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos);").replace(t) { m ->
        val e = m.groupValues[1]
        when { e == "amp" -> "&"; e == "lt" -> "<"; e == "gt" -> ">"; e == "quot" -> "\""; e == "apos" -> "'"
            e.startsWith("#x") -> codePoint(e.drop(2).toInt(16)); else -> codePoint(e.drop(1).toInt()) }
    }
    private fun codePoint(cp: Int): String = if (cp < 0x10000) cp.toChar().toString() else { val v = cp - 0x10000; charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString() }
    fun escape(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

/** One sheet as rows of cell text (number cells as their plain number, formula cells as their saved value or null). */
class Sheet(val name: String, val rows: List<Map<Int, String>>)

/** The sheets of an .xlsx file, and whether its dates count from 1904 (old Mac Excel) instead of 1900. */
class Workbook(val sheets: List<Sheet>, val date1904: Boolean) {
    fun sheet(name: String): Sheet? = sheets.firstOrNull { it.name == name }
        ?: sheets.firstOrNull { it.name.substringAfter('_').equals(name.substringAfter('_'), ignoreCase = true) }

    /** An Excel serial day number (as Excel stores dates) to a date. */
    fun serialDate(serial: Double): LocalDate =
        LocalDate(if (date1904) 1904 else 1899, if (date1904) 1 else 12, if (date1904) 1 else 30).plusDays(serial.toInt())

    companion object {
        fun read(bytes: ByteArray): Workbook {
            val files = Zip.read(bytes)
            fun xml(path: String) = files[path]?.let { Xml.parse(it.decodeToString()) }
            val wb = xml("xl/workbook.xml") ?: error("This file isn't an Excel workbook (.xlsx).")
            val rels = xml("xl/_rels/workbook.xml.rels")?.all("Relationship")?.associate { it.attrs["Id"] to it.attrs["Target"] }.orEmpty()
            val shared = xml("xl/sharedStrings.xml")?.all("si")?.map { si -> si.all("t").joinToString("") { it.deepText() } }?.toList().orEmpty()
            val sheets = wb.all("sheet").map { s ->
                val target = rels[s.attrs["id"]].orEmpty().removePrefix("/")
                val path = if (target.startsWith("xl/")) target else "xl/$target"
                val rows = xml(path)?.all("row")?.map { row ->
                    row.children.filter { it.name == "c" }.mapNotNull { c ->
                        val col = column(c.attrs["r"].orEmpty())
                        val v = c.child("v")?.deepText()
                        val text = when (c.attrs["t"]) {
                            "s" -> v?.toIntOrNull()?.let { shared.getOrNull(it) }
                            "inlineStr" -> c.child("is")?.all("t")?.joinToString("") { it.deepText() }
                            "b" -> if (v == "1") "TRUE" else if (v == "0") "FALSE" else v
                            "e" -> null
                            else -> v
                        }?.trim()
                        if (col < 0 || text.isNullOrEmpty()) null else col to text
                    }.toMap()
                }?.toList().orEmpty()
                Sheet(s.attrs["name"].orEmpty(), rows)
            }.toList()
            val date1904 = wb.all("workbookPr").firstOrNull()?.attrs?.get("date1904").let { it == "1" || it == "true" }
            return Workbook(sheets, date1904)
        }

        /** "BC12" -> 54 (zero-based column). */
        internal fun column(ref: String): Int {
            var n = 0; var any = false
            for (ch in ref) { if (ch !in 'A'..'Z') break; n = n * 26 + (ch - 'A' + 1); any = true }
            return if (any) n - 1 else -1
        }
        internal fun letters(col: Int): String { var c = col + 1; var s = ""; while (c > 0) { val r = (c - 1) % 26; s = ('A' + r) + s; c = (c - 1) / 26 }; return s }

        /** Writes sheets of cells (String, Number, Boolean, LocalDate or null); row 1 is a bold header row. */
        fun write(sheets: List<Pair<String, List<List<Any?>>>>): ByteArray {
            val files = mutableListOf<Pair<String, ByteArray>>()
            fun add(path: String, s: String) { files += path to s.encodeToByteArray() }
            val head = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
            add("[Content_Types].xml", head + """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/>""" +
                """<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""" +
                """<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""" +
                sheets.indices.joinToString("") { """<Override PartName="/xl/worksheets/sheet${it + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""" } +
                "</Types>")
            add("_rels/.rels", head + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            add("xl/workbook.xml", head + """<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""" +
                sheets.withIndex().joinToString("") { (i, s) -> """<sheet name="${Xml.escape(s.first)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" } + "</sheets></workbook>")
            add("xl/_rels/workbook.xml.rels", head + """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
                sheets.indices.joinToString("") { """<Relationship Id="rId${it + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${it + 1}.xml"/>""" } +
                """<Relationship Id="rIdS" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            // Styles: 0 normal, 1 bold header, 2 date as yyyy-mm-dd.
            add("xl/styles.xml", head + """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="yyyy-mm-dd"/></numFmts>""" +
                """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
                """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border/></borders>""" +
                """<cellStyleXfs count="1"><xf/></cellStyleXfs><cellXfs count="3"><xf/><xf fontId="1" applyFont="1"/><xf numFmtId="164" applyNumberFormat="1"/></cellXfs></styleSheet>""")
            sheets.forEachIndexed { i, (_, rows) ->
                val sb = StringBuilder(head).append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><sheetData>""")
                rows.forEachIndexed { r, cells ->
                    sb.append("""<row r="${r + 1}">""")
                    cells.forEachIndexed { c, v ->
                        val ref = letters(c) + (r + 1)
                        when (v) {
                            null -> {}
                            is LocalDate -> sb.append("""<c r="$ref" s="2"><v>${serial(v)}</v></c>""")
                            is Number -> sb.append("""<c r="$ref"${if (r == 0) " s=\"1\"" else ""}><v>$v</v></c>""")
                            is Boolean -> sb.append("""<c r="$ref" t="b"><v>${if (v) 1 else 0}</v></c>""")
                            else -> sb.append("""<c r="$ref" t="inlineStr"${if (r == 0) " s=\"1\"" else ""}><is><t xml:space="preserve">${Xml.escape(v.toString())}</t></is></c>""")
                        }
                    }
                    sb.append("</row>")
                }
                add("xl/worksheets/sheet${i + 1}.xml", sb.append("</sheetData></worksheet>").toString())
            }
            return Zip.write(files)
        }

        private fun serial(d: LocalDate) = io.github.luffy016.apply.daysBetween(LocalDate(1899, 12, 30), d)
    }
}
