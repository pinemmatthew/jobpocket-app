@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.jobpocket.app

import android.content.Intent
import android.os.Bundle
import android.os.Build
import android.Manifest
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.UUID

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainViewModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            registerForActivityResult(RequestPermission()) { }
                .launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent { JobPocketApp(vm) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JobPocketApp(vm: MainViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val jobs by vm.jobs.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Feed", "Search", "Documents", "Profile", "Sources", "History")
    val icons = listOf(Icons.Default.RssFeed, Icons.Default.Search, Icons.Default.Description, Icons.Default.Person, Icons.Default.Cloud, Icons.Default.History)

    MaterialTheme(colorScheme = lightColorScheme()) {
        Scaffold(
            topBar = { TopAppBar(title = { Text("JobPocket", fontWeight = FontWeight.Bold) }) },
            bottomBar = {
                NavigationBar {
                    tabs.forEachIndexed { i, label ->
                        NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(icons[i], null) }, label = { Text(label) })
                    }
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                when (tab) {
                    0 -> FeedScreen(state, loading, vm)
                    1 -> JobsScreen(state, jobs, loading, vm)
                    2 -> DocumentsScreen(state, vm)
                    3 -> ProfileScreen(state, vm)
                    4 -> SourcesScreen(state, vm)
                    else -> HistoryScreen(state)
                }
            }
        }
    }
}


@Composable
fun FeedScreen(state: AppState, loading: Boolean, vm: MainViewModel) {
    val context = LocalContext.current
    val unread = state.feed.count { !it.isRead }
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("New jobs", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("$unread unread Â· refreshed every six hours")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.refreshFeed() }, enabled = !loading) {
                    Icon(Icons.Default.Refresh, null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (loading) "Refreshingâ€¦" else "Refresh now")
                }
                OutlinedButton(onClick = { vm.markAllRead() }, enabled = unread > 0) {
                    Text("Mark all read")
                }
            }
        }
        if (state.feed.isEmpty()) {
            item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(18.dp)) {
                        Text("No feed items yet", fontWeight = FontWeight.SemiBold)
                        Text("Save a search, then tap Refresh now. Future checks only add unseen listings.")
                    }
                }
            }
        }
        items(state.feed) { item ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold, fontSize = 18.sp)
                            Text("${item.company} Â· ${item.location}")
                        }
                        IconButton(onClick = { vm.toggleSaved(item.id) }) {
                            Icon(if (item.isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, "Save")
                        }
                    }
                    if (item.postedAt.isNotBlank()) Text("Posted: ${item.postedAt}")
                    Text("Source: ${item.sourceId}", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            vm.markFeedRead(item.id)
                            WebLauncher.open(context, item.applyUrl)
                        }) { Text("View job") }
                        if (!item.isRead) OutlinedButton(onClick = { vm.markFeedRead(item.id) }) { Text("Mark read") }
                    }
                }
            }
        }
    }
}

@Composable
fun JobsScreen(state: AppState, jobs: List<JobListing>, loading: Boolean, vm: MainViewModel) {
    val context = LocalContext.current
    var search by remember(state.searches) { mutableStateOf(state.searches.first()) }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Search IEEE Computer Society Careers", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Save this search and use the Feed tab for newly discovered listings.")
        }
        item {
            OutlinedTextField(search.keywords, { search = search.copy(keywords = it) }, label = { Text("Job title or keywords") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(search.location, { search = search.copy(location = it) }, label = { Text("Location") }, modifier = Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(search.remoteOnly, { search = search.copy(remoteOnly = it) })
                Text("Remote only")
            }
            Button(onClick = { vm.search(search) }, enabled = !loading && search.keywords.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Search, null); Spacer(Modifier.width(8.dp)); Text(if (loading) "Searchingâ€¦" else "Search all sources")
            }
        }
        if (jobs.isEmpty() && !loading) item {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(18.dp)) {
                    Text("Start with a broad search", fontWeight = FontWeight.SemiBold)
                    Text("Try a title, skill, trade, credential, or employer. Enable additional feeds under Sources.")
                }
            }
        }
        items(jobs) { job ->
            val resume = JobMatcher.recommendResume(job, state.documents)
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(job.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text("${job.company} Â· ${job.location}")
                        }
                        AssistChip(onClick = {}, label = { Text("${job.matchScore}%") })
                    }
                    if (job.salary.isNotBlank()) Text(job.salary)
                    if (job.description.isNotBlank()) Text(job.description.take(220))
                    Text("Source: ${job.sourceId}", style = MaterialTheme.typography.labelMedium)
                    if (resume != null) Text("Recommended: ${resume.name}", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { WebLauncher.open(context, job.applyUrl) }) { Text("Apply") }
                        OutlinedButton(onClick = { vm.markApplied(job) }) { Text("Mark applied") }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentsScreen(state: AppState, vm: MainViewModel) {
    var pendingType by remember { mutableStateOf(DocumentType.RESUME) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val name = uri.lastPathSegment?.substringAfterLast('/') ?: "Uploaded document"
        vm.addDocument(UserDocument(UUID.randomUUID().toString(), name, pendingType, uri.toString(), isDefault = state.documents.none { it.type == pendingType }))
    }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("My documents", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Upload resumes, cover letters, licenses, transcripts, portfolios, and work samples.")
        }
        item {
            var expanded by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(expanded, { expanded = !expanded }) {
                OutlinedTextField(pendingType.name.replace('_', ' '), {}, readOnly = true, label = { Text("Document type") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                ExposedDropdownMenu(expanded, { expanded = false }) {
                    DocumentType.entries.forEach { type -> DropdownMenuItem({ Text(type.name.replace('_', ' ')) }, { pendingType = type; expanded = false }) }
                }
            }
            Spacer(Modifier.height(8.dp))
            Button(onClick = { launcher.launch(arrayOf("application/pdf", "application/msword", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "image/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.UploadFile, null); Spacer(Modifier.width(8.dp)); Text("Upload document")
            }
        }
        items(state.documents) { doc ->
            ElevatedCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Description, null)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(doc.name, fontWeight = FontWeight.SemiBold)
                        Text(doc.type.name.replace('_', ' ') + if (doc.isDefault) " Â· Default" else "")
                    }
                    IconButton(onClick = { vm.deleteDocument(doc.id) }) { Icon(Icons.Default.Delete, "Delete") }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(state: AppState, vm: MainViewModel) {
    var newLabel by remember { mutableStateOf("") }
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Application profile", fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("Everything is editable. Add any answer employers commonly request.") }
        items(state.fields) { field ->
            var value by remember(field.value) { mutableStateOf(field.value) }
            var mode by remember(field.mode) { mutableStateOf(field.mode) }
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text(field.label, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(value, { value = it }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        var expanded by remember { mutableStateOf(false) }
                        Box(Modifier.weight(1f)) {
                            TextButton(onClick = { expanded = true }) { Text(mode.name.replace('_', ' ')) }
                            DropdownMenu(expanded, { expanded = false }) {
                                FieldMode.entries.forEach { m -> DropdownMenuItem({ Text(m.name.replace('_', ' ')) }, { mode = m; expanded = false }) }
                            }
                        }
                        TextButton(onClick = { vm.saveField(field.copy(value = value, mode = mode)) }) { Text("Save") }
                        if (field.id !in defaultFields().map { it.id }) IconButton({ vm.deleteField(field.id) }) { Icon(Icons.Default.Delete, "Delete") }
                    }
                }
            }
        }
        item {
            OutlinedTextField(newLabel, { newLabel = it }, label = { Text("New custom field") }, modifier = Modifier.fillMaxWidth())
            Button(onClick = { vm.addField(newLabel); newLabel = "" }, enabled = newLabel.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text("Add custom information") }
        }
    }
}

@Composable
fun SourcesScreen(state: AppState, vm: MainViewModel) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Job sources", fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("For this MVP, IEEE Computer Society is the only enabled source.") }
        items(state.sources) { source ->
            var enabled by remember(source.enabled) { mutableStateOf(source.enabled) }
            var parameter by remember(source.parameter) { mutableStateOf(source.parameter) }
            var apiKey by remember(source.apiKey) { mutableStateOf(source.apiKey) }
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(enabled, { enabled = it })
                        Spacer(Modifier.width(10.dp)); Text(source.displayName, fontWeight = FontWeight.SemiBold)
                    }
                    if (source.id != "demo" && source.id != "ieee") {
                        OutlinedTextField(parameter, { parameter = it }, label = { Text(if (source.id == "usajobs") "Email / user agent" else "Company board identifier") }, modifier = Modifier.fillMaxWidth())
                    }
                    if (source.id == "usajobs") OutlinedTextField(apiKey, { apiKey = it }, label = { Text("USAJOBS API key") }, modifier = Modifier.fillMaxWidth())
                    if (source.id == "ieee") Text("Maximum pages per refresh: $parameter. Public result pages are checked conservatively.")
                    TextButton(onClick = { vm.saveSource(source.copy(enabled = enabled, parameter = parameter, apiKey = apiKey)) }) { Text("Save source") }
                }
            }
        }
        item {
            OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply { data = android.net.Uri.parse("package:${context.packageName}") }) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Password, null); Spacer(Modifier.width(8.dp)); Text("Enable JobPocket autofill")
            }
        }
    }
}

@Composable
fun HistoryScreen(state: AppState) {
    LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Applications", fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("Your local application history.") }
        if (state.applications.isEmpty()) item { Text("No applications logged yet.") }
        items(state.applications) { app ->
            ElevatedCard(Modifier.fillMaxWidth()) { Column(Modifier.padding(14.dp)) { Text(app.title, fontWeight = FontWeight.SemiBold); Text(app.company); Text(app.status) } }
        }
    }
}
