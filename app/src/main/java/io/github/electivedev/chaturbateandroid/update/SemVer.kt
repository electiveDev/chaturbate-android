package io.github.electivedev.chaturbateandroid.update

/**
 * Minimal, spec-correct Semantic Versioning 2.0.0 value.
 *
 * Build metadata is ignored for ordering, pre-release identifiers are compared
 * according to the specification (numeric identifiers numerically, alphanumeric
 * identifiers lexically, a pre-release version sorts before the release).
 */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        compareValues(major, other.major).let { if (it != 0) return it }
        compareValues(minor, other.minor).let { if (it != 0) return it }
        compareValues(patch, other.patch).let { if (it != 0) return it }
        return comparePreRelease(preRelease, other.preRelease)
    }

    /** Rendered form without build metadata, e.g. "1.2.3" or "1.2.3-rc.1". */
    override fun toString(): String {
        val base = major.toString() + "." + minor + "." + patch
        return if (preRelease.isEmpty()) base else base + "-" + preRelease.joinToString(".")
    }

    companion object {
        private val PATTERN = Regex(
            "^v?(\\d+)\\.(\\d+)\\.(\\d+)" +
                "(-[0-9A-Za-z.-]+)?" +
                "(\\+[0-9A-Za-z.-]+)?$",
        )

        /** Parses "1.2.3", "v1.2.3", "1.2.3-rc.1" and rejects everything else. */
        fun parse(input: String?): SemVer? {
            val value = input?.trim() ?: return null
            val match = PATTERN.matchEntire(value) ?: return null
            val major = number(match.groupValues[1]) ?: return null
            val minor = number(match.groupValues[2]) ?: return null
            val patch = number(match.groupValues[3]) ?: return null
            val rawPre = match.groupValues[4]
            val preRelease = if (rawPre.isEmpty()) {
                emptyList()
            } else {
                rawPre.removePrefix("-").split(".").filter { it.isNotEmpty() }
            }
            return SemVer(major, minor, patch, preRelease)
        }

        /** Rejects leading zeros, which the specification forbids for numeric components. */
        private fun number(value: String): Int? {
            if (value.length > 1 && value.startsWith("0")) return null
            return value.toIntOrNull()
        }

        private fun comparePreRelease(left: List<String>, right: List<String>): Int {
            if (left.isEmpty() && right.isEmpty()) return 0
            // A version without pre-release has higher precedence.
            if (left.isEmpty()) return 1
            if (right.isEmpty()) return -1

            val shared = minOf(left.size, right.size)
            for (index in 0 until shared) {
                val a = left[index]
                val b = right[index]
                val aNumeric = a.toIntOrNull()
                val bNumeric = b.toIntOrNull()
                val result = when {
                    aNumeric != null && bNumeric != null -> aNumeric.compareTo(bNumeric)
                    aNumeric != null -> -1
                    bNumeric != null -> 1
                    else -> a.compareTo(b)
                }
                if (result != 0) return result
            }
            return left.size.compareTo(right.size)
        }
    }
}
