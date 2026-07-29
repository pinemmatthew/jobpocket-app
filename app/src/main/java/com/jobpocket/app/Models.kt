package com.jobpocket.app

import kotlinx.serialization.Serializable

@Serializable
enum class FieldMode { AUTOFILL, SUGGEST, COPY_ONLY, NEVER }

@Serializable
data class ProfileField(
    val id: String,
    val label: String,
    val value: String,
    val aliases: List<String> = emptyList(),
    val mode: FieldMode = FieldMode.SUGGEST
)

@Serializable
data class UserDocument(
    val id: String,
    val name: String,
    val type: DocumentType,
    val uri: String,
    val keywords: List<String> = emptyList(),
    val targetTitles: List<String> = emptyList(),
    val isDefault: Boolean = false
)

@Serializable
enum class DocumentType { RESUME, COVER_LETTER, CERTIFICATION, LICENSE, TRANSCRIPT, PORTFOLIO, REFERENCE_SHEET, WORK_SAMPLE, OTHER }

@Serializable
data class SearchProfile(
    val id: String,
    val name: String,
    val keywords: String = "",
    val location: String = "",
    val remoteOnly: Boolean = false,
    val minimumSalary: Int? = null,
    val enabledSourceIds: Set<String> = setOf("ieee")
)

@Serializable
data class JobListing(
    val sourceId: String,
    val externalId: String,
    val title: String,
    val company: String,
    val location: String = "",
    val description: String = "",
    val salary: String = "",
    val postedAt: String = "",
    val listingUrl: String,
    val applyUrl: String = listingUrl,
    val matchScore: Int = 0
)

@Serializable
data class JobSourceConfig(
    val id: String,
    val displayName: String,
    val enabled: Boolean = false,
    val parameter: String = "",
    val apiKey: String = ""
)

@Serializable
data class FeedEntry(
    val id: String,
    val sourceId: String,
    val externalId: String,
    val title: String,
    val company: String,
    val location: String = "",
    val postedAt: String = "",
    val discoveredAt: Long,
    val listingUrl: String,
    val applyUrl: String = listingUrl,
    val isRead: Boolean = false,
    val isSaved: Boolean = false
)

@Serializable
data class ApplicationRecord(
    val id: String,
    val title: String,
    val company: String,
    val url: String,
    val status: String,
    val createdAt: Long
)

@Serializable
data class AppState(
    val fields: List<ProfileField> = defaultFields(),
    val documents: List<UserDocument> = emptyList(),
    val searches: List<SearchProfile> = listOf(SearchProfile("default", "My search")),
    val sources: List<JobSourceConfig> = defaultSources(),
    val applications: List<ApplicationRecord> = emptyList(),
    val feed: List<FeedEntry> = emptyList(),
    val lastFeedRefreshAt: Long = 0L
)

fun defaultFields() = listOf(
    ProfileField("name", "Full name", "", listOf("name", "legal name"), FieldMode.AUTOFILL),
    ProfileField("email", "Email", "", listOf("email address"), FieldMode.AUTOFILL),
    ProfileField("phone", "Phone", "", listOf("mobile", "telephone"), FieldMode.AUTOFILL),
    ProfileField("address", "Address", "", listOf("street address"), FieldMode.SUGGEST),
    ProfileField("city", "City", "", emptyList(), FieldMode.AUTOFILL),
    ProfileField("state", "State", "", listOf("province"), FieldMode.AUTOFILL),
    ProfileField("zip", "ZIP code", "", listOf("postal code"), FieldMode.AUTOFILL),
    ProfileField("linkedin", "LinkedIn URL", "", listOf("linkedin profile"), FieldMode.SUGGEST),
    ProfileField("portfolio", "Portfolio URL", "", listOf("website"), FieldMode.SUGGEST),
    ProfileField("authorization", "Work authorization", "", listOf("authorized to work", "eligible to work"), FieldMode.SUGGEST),
    ProfileField("sponsorship", "Sponsorship", "", listOf("require sponsorship", "need sponsorship"), FieldMode.SUGGEST)
)

fun defaultSources() = listOf(
    JobSourceConfig(
        id = "ieee",
        displayName = "IEEE Computer Society",
        enabled = true,
        parameter = "5"
    )
)
