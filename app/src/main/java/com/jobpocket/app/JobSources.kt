package com.jobpocket.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.net.URLEncoder

interface JobSource {
    val id: String
    suspend fun search(query: SearchProfile, config: JobSourceConfig): List<JobListing>
}

/**
 * IEEE Computer Society Career Center connector.
 *
 * The board is powered by Web Scribble and does not advertise a public job-search API.
 * This connector therefore reads public search-result HTML conservatively. It first looks
 * for schema.org JobPosting JSON-LD, then falls back to job-card/link parsing.
 *
 * config.parameter may contain the maximum number of pages to request (1..20).
 */
class IeeeSource(private val client: OkHttpClient) : JobSource {
    override val id = "ieee"

    override suspend fun search(
        query: SearchProfile,
        config: JobSourceConfig
    ): List<JobListing> = withContext(Dispatchers.IO) {
        val maxPages = config.parameter.toIntOrNull()?.coerceIn(1, 20) ?: 5
        val collected = linkedMapOf<String, JobListing>()

        for (page in 1..maxPages) {
            val url = buildSearchUrl(query, page)
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                        "Chrome/126.0 Mobile Safari/537.36 JobPocket/0.2"
                )
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()

            val html = client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext collected.values.toList()
                response.body?.string().orEmpty()
            }
            if (html.isBlank()) break

            val document = Jsoup.parse(html, url)
            val pageJobs = parseJsonLd(document.select("script[type=application/ld+json]").map { it.data() })
                .ifEmpty { parseHtmlCards(document) }

            var added = 0
            pageJobs.forEach { job ->
                val key = canonicalKey(job)
                if (key !in collected) {
                    collected[key] = job
                    added++
                }
            }

            // No fresh records normally means the board has no additional result page.
            if (pageJobs.isEmpty() || added == 0) break

            // Be polite to the public career board and avoid rapid page bursts.
            if (page < maxPages) delay(450)
        }

        collected.values.toList()
    }

    private fun buildSearchUrl(query: SearchProfile, page: Int): String {
        fun encode(value: String) = URLEncoder.encode(value, Charsets.UTF_8.name())
        return buildString {
            append("https://careers.computer.org/jobs")
            append("?country=")
            append("&state=")
            append("&city=")
            append("&zip=")
            append("&latitude=")
            append("&longitude=")
            append("&keywords=").append(encode(query.keywords.trim()))
            append("&location_autocomplete_data=")
            append("&city_state_zip=").append(encode(query.location.trim()))
            append("&locale=en")
            append("&page=").append(page)
            append("&sort=date")
        }
    }

    private fun parseJsonLd(scripts: List<String>): List<JobListing> {
        val jobs = mutableListOf<JobListing>()
        scripts.forEach { raw ->
            val root = runCatching { Json.parseToJsonElement(raw) }.getOrNull() ?: return@forEach
            flattenJson(root).forEach { obj ->
                if (obj["@type"]?.jsonPrimitive?.content != "JobPosting") return@forEach
                val title = obj["title"]?.jsonPrimitive?.content?.trim().orEmpty()
                val url = obj["url"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (title.isBlank() || url.isBlank()) return@forEach

                val organization = obj["hiringOrganization"] as? JsonObject
                val company = organization?.get("name")?.jsonPrimitive?.content.orEmpty()
                val location = extractLocation(obj)
                val description = obj["description"]?.jsonPrimitive?.content.orEmpty()
                    .let { Jsoup.parse(it).text() }
                val posted = obj["datePosted"]?.jsonPrimitive?.content.orEmpty()
                val externalId = obj["identifier"]?.let(::identifierText).orEmpty().ifBlank { url }

                jobs += JobListing(
                    sourceId = id,
                    externalId = externalId,
                    title = title,
                    company = company.ifBlank { "Employer not listed" },
                    location = location,
                    description = description,
                    postedAt = posted,
                    listingUrl = url,
                    applyUrl = url
                )
            }
        }
        return jobs
    }

    private fun flattenJson(element: JsonElement): Sequence<JsonObject> = sequence {
        when (element) {
            is JsonObject -> {
                yield(element)
                element.values.forEach { yieldAll(flattenJson(it)) }
            }
            is JsonArray -> element.forEach { yieldAll(flattenJson(it)) }
            else -> Unit
        }
    }

    private fun identifierText(element: JsonElement): String = when (element) {
        is JsonObject -> element["value"]?.jsonPrimitive?.content.orEmpty()
        else -> runCatching { element.jsonPrimitive.content }.getOrDefault("")
    }

    private fun extractLocation(obj: JsonObject): String {
        val location = obj["jobLocation"] ?: return if (
            obj["jobLocationType"]?.jsonPrimitive?.content == "TELECOMMUTE"
        ) "Remote" else ""

        val locationObj = when (location) {
            is JsonArray -> location.firstOrNull() as? JsonObject
            is JsonObject -> location
            else -> null
        } ?: return ""

        val address = locationObj["address"] as? JsonObject ?: return ""
        return listOf(
            address["addressLocality"]?.jsonPrimitive?.content,
            address["addressRegion"]?.jsonPrimitive?.content,
            address["addressCountry"]?.jsonPrimitive?.content
        ).filterNotNull().filter { it.isNotBlank() }.joinToString(", ")
    }

    private fun parseHtmlCards(document: org.jsoup.nodes.Document): List<JobListing> {
        val results = linkedMapOf<String, JobListing>()

        document.select("a[href*=/job/]").forEach { link ->
            val url = link.absUrl("href").ifBlank { link.attr("href") }
            if (url.isBlank() || !url.contains("/job/")) return@forEach

            val card = nearestCard(link)
            val title = firstText(
                link,
                card?.selectFirst("h1, h2, h3, h4, [class*=title], [data-job-title]")
            ).trim()
            if (title.length < 3 || title.equals("apply", true) || title.contains("related jobs", true)) {
                return@forEach
            }

            val company = card?.selectFirst(
                "[class*=company], [data-company], .employer, .organization"
            )?.text().orEmpty().trim()
            val location = card?.selectFirst(
                "[class*=location], [data-location], .job-location"
            )?.text().orEmpty().trim()
            val posted = card?.selectFirst(
                "time, [class*=date], [class*=posted]"
            )?.let { it.attr("datetime").ifBlank { it.text() } }.orEmpty().trim()
            val description = card?.selectFirst(
                "[class*=description], [class*=summary], p"
            )?.text().orEmpty().trim()

            val job = JobListing(
                sourceId = id,
                externalId = url.substringAfterLast('/').ifBlank { url },
                title = title,
                company = company.ifBlank { "Employer not listed" },
                location = location,
                description = description,
                postedAt = posted,
                listingUrl = url,
                applyUrl = url
            )
            results[canonicalKey(job)] = job
        }
        return results.values.toList()
    }

    private fun nearestCard(link: Element): Element? {
        var current: Element? = link
        repeat(7) {
            current = current?.parent()
            val c = current ?: return null
            val className = c.className().lowercase()
            if (
                c.tagName() in setOf("article", "li") ||
                className.contains("job") ||
                className.contains("result") ||
                className.contains("listing")
            ) return c
        }
        return link.parent()
    }

    private fun firstText(vararg elements: Element?): String =
        elements.firstNotNullOfOrNull { it?.text()?.takeIf(String::isNotBlank) }.orEmpty()

    private fun canonicalKey(job: JobListing): String =
        "${job.title.lowercase().trim()}|${job.company.lowercase().trim()}|${job.location.lowercase().trim()}"
}

class JobAggregator {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val sources: Map<String, JobSource> = listOf(
        IeeeSource(client)
    ).associateBy { it.id }

    suspend fun search(query: SearchProfile, configs: List<JobSourceConfig>): List<JobListing> {
        val results = configs
            .filter { it.enabled && it.id in query.enabledSourceIds }
            .flatMap { cfg ->
                runCatching { sources[cfg.id]?.search(query, cfg).orEmpty() }
                    .getOrDefault(emptyList())
            }

        return results
            .distinctBy {
                "${it.title.lowercase()}|${it.company.lowercase()}|${it.location.lowercase()}"
            }
            .map { it.copy(matchScore = JobMatcher.score(it, query)) }
            .sortedWith(
                compareByDescending<JobListing> { it.matchScore }
                    .thenByDescending { it.postedAt }
            )
    }
}
