package com.jobpocket.app

object JobMatcher {
    private fun terms(text: String): Set<String> = text.lowercase()
        .split(Regex("[^a-z0-9+#.]+"))
        .filter { it.length >= 3 }
        .toSet()

    fun score(job: JobListing, search: SearchProfile): Int {
        val wanted = terms(search.keywords)
        if (wanted.isEmpty()) return 50
        val haystack = terms("${job.title} ${job.company} ${job.location} ${job.description}")
        return ((wanted.intersect(haystack).size.toDouble() / wanted.size) * 100).toInt().coerceIn(0, 100)
    }

    fun recommendResume(job: JobListing, documents: List<UserDocument>): UserDocument? {
        val resumes = documents.filter { it.type == DocumentType.RESUME }
        if (resumes.isEmpty()) return null
        val jobTerms = terms("${job.title} ${job.description}")
        return resumes.maxByOrNull { resume ->
            val targets = terms(resume.targetTitles.joinToString(" ") + " " + resume.keywords.joinToString(" "))
            targets.intersect(jobTerms).size + if (resume.isDefault) 1 else 0
        }
    }
}
