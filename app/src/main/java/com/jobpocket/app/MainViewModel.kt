package com.jobpocket.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = LocalStore(app)
    private val aggregator = JobAggregator()
    private val _state = MutableStateFlow(store.load())
    val state: StateFlow<AppState> = _state
    private val _jobs = MutableStateFlow<List<JobListing>>(emptyList())
    val jobs: StateFlow<List<JobListing>> = _jobs
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading

    init {
        FeedWorker.schedule(app)
    }

    private fun update(block: (AppState) -> AppState) {
        _state.value = block(_state.value)
        store.save(_state.value)
    }

    fun reload() { _state.value = store.load() }
    fun saveField(field: ProfileField) = update { s -> s.copy(fields = s.fields.map { if (it.id == field.id) field else it }) }
    fun addField(label: String) = update { s -> s.copy(fields = s.fields + ProfileField(UUID.randomUUID().toString(), label, "")) }
    fun deleteField(id: String) = update { s -> s.copy(fields = s.fields.filterNot { it.id == id }) }
    fun addDocument(doc: UserDocument) = update { s -> s.copy(documents = s.documents + doc) }
    fun deleteDocument(id: String) = update { s -> s.copy(documents = s.documents.filterNot { it.id == id }) }
    fun saveSearch(search: SearchProfile) = update { s -> s.copy(searches = s.searches.map { if (it.id == search.id) search else it }) }
    fun saveSource(source: JobSourceConfig) = update { s -> s.copy(sources = s.sources.map { if (it.id == source.id) source else it }) }

    fun search(search: SearchProfile) {
        saveSearch(search)
        viewModelScope.launch {
            _loading.value = true
            _jobs.value = aggregator.search(search, _state.value.sources)
            _loading.value = false
        }
    }

    fun refreshFeed(search: SearchProfile = _state.value.searches.first()) {
        saveSearch(search)
        viewModelScope.launch {
            _loading.value = true
            val jobs = aggregator.search(search, _state.value.sources)
            val known = _state.value.feed.map { it.externalId }.toSet()
            val now = System.currentTimeMillis()
            val newEntries = jobs.filterNot { it.externalId in known }.map {
                FeedEntry(
                    id = "${it.sourceId}:${it.externalId}", sourceId = it.sourceId,
                    externalId = it.externalId, title = it.title, company = it.company,
                    location = it.location, postedAt = it.postedAt, discoveredAt = now,
                    listingUrl = it.listingUrl, applyUrl = it.applyUrl
                )
            }
            update { s -> s.copy(feed = (newEntries + s.feed).distinctBy { it.id }.take(500), lastFeedRefreshAt = now) }
            _loading.value = false
        }
    }

    fun markFeedRead(id: String) = update { s -> s.copy(feed = s.feed.map { if (it.id == id) it.copy(isRead = true) else it }) }
    fun toggleSaved(id: String) = update { s -> s.copy(feed = s.feed.map { if (it.id == id) it.copy(isSaved = !it.isSaved) else it }) }
    fun markAllRead() = update { s -> s.copy(feed = s.feed.map { it.copy(isRead = true) }) }

    fun markApplied(job: JobListing) = update { s ->
        s.copy(applications = listOf(ApplicationRecord(UUID.randomUUID().toString(), job.title, job.company, job.applyUrl, "Applied", System.currentTimeMillis())) + s.applications)
    }
}
