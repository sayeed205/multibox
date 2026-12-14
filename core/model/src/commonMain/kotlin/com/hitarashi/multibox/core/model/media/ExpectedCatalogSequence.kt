package com.hitarashi.multibox.core.model.media

/**
 * Pure missing-item detection for positive integer sequences (episodes in a season or chapters
 * in a series), covering start gaps, middle gaps, and metadata-backed trailing gaps while avoiding
 * false trailing gaps when specials/split items push [uploadedTotalCount] at or above [apiTargetMax].
 */
object ExpectedCatalogSequence {

    fun computeMissingNumbers(
        coveredIntegers: Set<Int>,
        maxUploadedInt: Int,
        uploadedTotalCount: Int,
        hasAnyUploaded: Boolean,
        apiTargetMax: Int
    ): List<Int> {
        val includeTrailingFromApi = !hasAnyUploaded ||
            (apiTargetMax > maxUploadedInt && uploadedTotalCount < apiTargetMax)
        val expectedMax = if (includeTrailingFromApi) {
            maxOf(maxUploadedInt, apiTargetMax)
        } else {
            maxUploadedInt
        }
        if (expectedMax < 1) return emptyList()
        return (1..expectedMax).filter { n -> n !in coveredIntegers }
    }
}
