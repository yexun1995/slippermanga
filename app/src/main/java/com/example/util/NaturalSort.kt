package com.example.util

object NaturalSort : Comparator<String> {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "heic", "heif")
    private val archiveExtensions = setOf("cbz", "zip", "cbr", "rar", "cb7", "7z", "pdf")

    fun isImageFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in imageExtensions && !name.startsWith("._") && !name.contains("__MACOSX")
    }

    fun isArchiveFile(name: String): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in archiveExtensions && !name.startsWith("._")
    }

    fun fileExtension(name: String): String =
        name.substringAfterLast('.', "").lowercase()

    override fun compare(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        val la = a.length
        val lb = b.length

        while (ia < la && ib < lb) {
            val ca = a[ia]
            val cb = b[ib]

            if (ca.isDigit() && cb.isDigit()) {
                var za = ia
                while (za < la && a[za] == '0') za++
                var zb = ib
                while (zb < lb && b[zb] == '0') zb++

                var ea = za
                while (ea < la && a[ea].isDigit()) ea++
                var eb = zb
                while (eb < lb && b[eb].isDigit()) eb++

                val lenA = ea - za
                val lenB = eb - zb
                if (lenA != lenB) return lenA.compareTo(lenB)

                for (k in 0 until lenA) {
                    val d = a[za + k].compareTo(b[zb + k])
                    if (d != 0) return d
                }

                // If numeric values equal, fewer leading zeros first
                val totalA = ea - ia
                val totalB = eb - ib
                if (totalA != totalB) return totalA.compareTo(totalB)

                ia = ea
                ib = eb
            } else {
                val c = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (c != 0) return c
                ia++
                ib++
            }
        }
        return (la - ia).compareTo(lb - ib)
    }
}
