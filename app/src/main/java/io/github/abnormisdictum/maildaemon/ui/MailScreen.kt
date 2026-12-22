package io.github.abnormisdictum.maildaemon.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.LabelOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Attachment
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.LowPriority
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material.icons.outlined.Report
import androidx.compose.material.icons.outlined.ReportOff
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abnormisdictum.maildaemon.data.MailAction
import io.github.abnormisdictum.maildaemon.data.MailThread
import io.github.abnormisdictum.maildaemon.data.MessageSummary
import io.github.abnormisdictum.maildaemon.data.Target
import io.github.abnormisdictum.maildaemon.data.buildThreads
import io.github.abnormisdictum.maildaemon.data.threadRows
import io.github.abnormisdictum.maildaemon.util.Format
import kotlinx.coroutines.launch

/** The bulk actions that ask something first. */
private enum class Ask { Delete, Move, Tag, Untag, Importance }

/** The list of messages; with [panes], beside the message [reading] shows, and beside the folders. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MailScreen(m: AppModel, mail: MailModel, panes: Panes?, openId: String?, reading: @Composable () -> Unit) {
    val folders = panes?.folders == true
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf<Ask?>(null) }
    var searching by rememberSaveable { mutableStateOf(false) }

    androidx.activity.compose.BackHandler(enabled = drawer.isOpen || mail.selecting || searching) {
        when {
            drawer.isOpen -> scope.launch { drawer.close() }
            mail.selecting -> mail.clearSelection()
            else -> {
                searching = false
                mail.applyFilter(mail.filter.copy(query = ""))
            }
        }
    }

    LaunchedEffect(folders) { if (folders) drawer.close() }
    ModalNavigationDrawer(
        drawerState = drawer,
        gesturesEnabled = !folders,
        drawerContent = { if (!folders) FolderDrawer(m, mail, permanent = false) { scope.launch { drawer.close() } } },
    ) {
        Row(Modifier.fillMaxSize()) {
            if (folders) FolderDrawer(m, mail, permanent = true) {}
            Box(if (panes == null) Modifier.weight(1f) else Modifier.width(panes.list)) {
                Scaffold(
                    topBar = {
                        when {
                            mail.selecting -> SelectionBar(mail) { asking = it }
                            searching -> SearchBar(mail) { searching = false }
                            else -> ListBar(mail, onMenu = if (folders) null else ({ scope.launch { drawer.open() } }), onSearch = { searching = true })
                        }
                    },
                    floatingActionButton = {
                        if (!mail.selecting) {
                            ExtendedFloatingActionButton(
                                onClick = { m.navigate(Screen.Compose()) },
                                icon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                text = { Text("Write") },
                            )
                        }
                    },
                ) { pad ->
                    PullToRefreshBox(
                        isRefreshing = mail.refreshing,
                        onRefresh = { mail.refresh(pull = true) },
                        modifier = Modifier.padding(pad).fillMaxSize(),
                    ) {
                        MessageList(m, mail, openId)
                    }
                }
            }
            if (panes != null) {
                Box(Modifier.width(panes.gap).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                Box(Modifier.weight(1f)) { reading() }
            }
        }
    }

    when (asking) {
        Ask.Delete -> DeleteDialog(mail.target().size, onDismiss = { asking = null }) { fromServer ->
            asking = null
            mail.apply(mail.target(), MailAction("delete", fromServer = fromServer))
        }
        Ask.Move -> {
            val accountIds = if (mail.allMatching) {
                setOf(mail.accountId)
            } else {
                mail.messages.filter { it.id in mail.selected }.mapTo(HashSet()) { it.accountId }
            }
            val accountId = accountIds.singleOrNull()?.takeIf { it.isNotEmpty() }
            if (accountId == null) {
                AlertDialog(
                    onDismissRequest = { asking = null },
                    title = { Text("Move") },
                    text = { Text("Messages can only be moved within one account. Select messages of one account.") },
                    confirmButton = { TextButton(onClick = { asking = null }) { Text("OK") } },
                )
            } else {
                val tree = mail.tree(accountId)
                ChoiceDialog(
                    title = "Move to",
                    options = tree.map { it.first }.filter { it.id != mail.mailboxId },
                    label = { it.label },
                    indent = { b -> tree.first { it.first.id == b.id }.second },
                    confirm = "Move",
                    onDismiss = { asking = null },
                ) {
                    asking = null
                    mail.apply(mail.target(), MailAction("move", mailboxId = it.id))
                }
            }
        }
        Ask.Tag -> TextDialog("Add tags", "Tags, separated by commas", confirm = "Add", onDismiss = { asking = null }) { text ->
            asking = null
            val tags = text.split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            if (tags.isNotEmpty()) mail.apply(mail.target(), MailAction("tag", tags = tags))
        }
        Ask.Untag -> {
            val present = if (mail.allMatching) {
                mail.tags.map { it.tag }
            } else {
                mail.messages.filter { it.id in mail.selected }.flatMap { it.tags.orEmpty() }.distinct().sorted()
            }
            ChoiceDialog("Remove tag", present, { it }, confirm = "Remove", onDismiss = { asking = null }) {
                asking = null
                mail.apply(mail.target(), MailAction("untag", tags = listOf(it)))
            }
        }
        Ask.Importance -> ChoiceDialog(
            "Importance",
            listOf(1, 0, -1),
            { when (it) { 1 -> "High"; -1 -> "Low"; else -> "Normal" } },
            confirm = "Set",
            onDismiss = { asking = null },
        ) {
            asking = null
            mail.apply(mail.target(), MailAction("importance", importance = it))
        }
        null -> {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListBar(mail: MailModel, onMenu: (() -> Unit)?, onSearch: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    TopAppBar(
        title = {
            Column {
                Text(mail.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = buildList {
                    if (mail.filter.query.isNotBlank()) add("“${mail.filter.query}”")
                    add(if (mail.total == 1) "1 message" else "${mail.total} messages")
                }.joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        navigationIcon = { if (onMenu != null) IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "Folders") } },
        actions = {
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = "Search") }
            IconButton(onClick = { menu = true }) {
                Icon(
                    Icons.Outlined.FilterList,
                    contentDescription = "Filter, sort and group",
                    tint = if (mail.filter.active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (menu) FilterSheet(mail) { menu = false }
        },
    )
}

private val shows = listOf<Triple<String, (Filter) -> Boolean, (Filter) -> Filter>>(
    Triple("Unread", { it.unread }, { it.copy(unread = !it.unread) }),
    Triple("Starred", { it.starred }, { it.copy(starred = !it.starred) }),
    Triple("Important", { it.important }, { it.copy(important = !it.important) }),
    Triple("With attachments", { it.attachments }, { it.copy(attachments = !it.attachments) }),
)
private val sorts = listOf("date" to "Date", "from" to "Sender", "subject" to "Subject", "size" to "Size")

/** What the list shows, in which order, and how it is grouped. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(mail: MailModel, onClose: () -> Unit) {
    val f = mail.filter
    ModalBottomSheet(onDismissRequest = onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            SheetTitle("Show only")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, on, toggle) in shows) SheetChip(label, on(f)) { mail.applyFilter(toggle(f)) }
            }
            SheetTitle("Sort by")
            FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((key, label) in sorts) SheetChip(label, f.sort == key) { mail.applyFilter(f.copy(sort = key)) }
            }
            SwitchRow("Reverse the order", if (f.sort == "date") "Oldest first." else "", f.ascending) { mail.applyFilter(f.copy(ascending = it)) }
            SheetTitle("Group")
            SwitchRow("Conversations", "Messages of the same conversation become one row.", mail.threaded) { mail.toggleThreaded() }
            SwitchRow("Starred and important first", "", mail.grouped) { mail.toggleGrouped() }
            if (f.active) {
                TextButton(
                    onClick = { mail.applyFilter(f.copy(unread = false, starred = false, important = false, attachments = false)); onClose() },
                    modifier = Modifier.align(Alignment.End).padding(horizontal = 8.dp),
                ) { Text("Clear filters") }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() })
}

@Composable
private fun SheetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected, onClick, { Text(label) }, leadingIcon = if (selected) ({ Icon(Icons.Filled.Check, null, Modifier.size(18.dp)) }) else null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchBar(mail: MailModel, onClose: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(mail.filter.query) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = {
                mail.applyFilter(mail.filter.copy(query = ""))
                onClose()
            }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close search") }
        },
        title = {
            TextField(
                text, { text = it },
                placeholder = { Text("Search ${mail.title}") },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { mail.applyFilter(mail.filter.copy(query = text)) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        actions = {
            if (text.isNotEmpty()) IconButton(onClick = { text = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear") }
        },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionBar(mail: MailModel, ask: (Ask) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val anyUnread = mail.messages.any { it.id in mail.selected && !it.seen }
    val allStarred = !mail.allMatching && mail.messages.filter { it.id in mail.selected }.all { it.starred }
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
        navigationIcon = { IconButton(onClick = { mail.clearSelection() }) { Icon(Icons.Filled.Close, contentDescription = "Cancel selection") } },
        title = { Text(if (mail.allMatching) "All ${mail.total}" else "${mail.selected.size}", maxLines = 1) },
        actions = {
            if (anyUnread || mail.allMatching) {
                IconButton(onClick = { mail.apply(mail.target(), MailAction("seen")) }) { Icon(Icons.Outlined.MarkEmailRead, contentDescription = "Mark as read") }
            } else {
                IconButton(onClick = { mail.apply(mail.target(), MailAction("unseen")) }) { Icon(Icons.Outlined.MarkEmailUnread, contentDescription = "Mark as unread") }
            }
            SpamButton(mail.spamAction(), Modifier.testTag("spam-selection")) { mail.apply(mail.target(), it) }
            IconButton(onClick = { ask(Ask.Delete) }) { Icon(Icons.Outlined.Delete, contentDescription = "Delete") }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, contentDescription = "More") }
                DropdownMenu(menu, { menu = false }) {
                    fun pick(a: () -> Unit): () -> Unit = { menu = false; a() }
                    DropdownMenuItem(
                        text = { Text(if (allStarred) "Remove star" else "Star") },
                        leadingIcon = { Icon(if (allStarred) Icons.Filled.Star else Icons.Outlined.StarBorder, null) },
                        onClick = pick { mail.apply(mail.target(), MailAction(if (allStarred) "unstar" else "star")) },
                    )
                    DropdownMenuItem(text = { Text("Move…") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.DriveFileMove, null) }, onClick = pick { ask(Ask.Move) })
                    if (mail.allMatching) DropdownMenuItem(text = { Text("Mark as unread") }, onClick = pick { mail.apply(mail.target(), MailAction("unseen")) })
                    if (mail.allMatching) DropdownMenuItem(text = { Text("Remove star") }, onClick = pick { mail.apply(mail.target(), MailAction("unstar")) })
                    DropdownMenuItem(text = { Text("Importance…") }, leadingIcon = { Icon(Icons.Outlined.PriorityHigh, null) }, onClick = pick { ask(Ask.Importance) })
                    DropdownMenuItem(text = { Text("Add tags…") }, leadingIcon = { Icon(Icons.Outlined.LocalOffer, null) }, onClick = pick { ask(Ask.Tag) })
                    DropdownMenuItem(text = { Text("Remove a tag…") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.LabelOff, null) }, onClick = pick { ask(Ask.Untag) })
                    HorizontalDivider()
                    if (mail.selected.size < mail.messages.size) {
                        DropdownMenuItem(text = { Text("Select all shown") }, leadingIcon = { Icon(Icons.Outlined.DoneAll, null) }, onClick = pick { mail.selectAllLoaded() })
                    }
                    if (!mail.allMatching && mail.total > mail.selected.size) {
                        DropdownMenuItem(text = { Text("Select all ${mail.total} matching") }, leadingIcon = { Icon(Icons.Outlined.SelectAll, null) }, onClick = pick { mail.selectAllMatching() })
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageList(m: AppModel, mail: MailModel, openId: String?) {
    val state = rememberLazyListState()
    var deleting by remember { mutableStateOf<MessageSummary?>(null) }
    val swiped: (SwipeAction, MessageSummary) -> Unit = { action, msg ->
        val ids = Target.Ids(listOf(msg.id))
        fun moveTo(role: String, name: String) {
            val box = mail.mailboxes.firstOrNull { it.accountId == msg.accountId && it.role == role }
            when {
                box == null -> m.notice = "This account has no $name folder."
                box.id == msg.mailboxId -> m.notice = "The message is already in $name."
                else -> mail.apply(ids, MailAction("move", mailboxId = box.id))
            }
        }
        when (action) {
            SwipeAction.None -> {}
            SwipeAction.Read -> mail.apply(ids, MailAction(if (msg.seen) "unseen" else "seen"))
            SwipeAction.Star -> mail.apply(ids, MailAction(if (msg.starred) "unstar" else "star"))
            SwipeAction.Archive -> moveTo("archive", "Archive")
            SwipeAction.Junk -> mail.apply(ids, mail.spamAction(listOf(msg)))
            SwipeAction.Delete -> deleting = msg
        }
    }
    deleting?.let { msg ->
        DeleteDialog(1, onDismiss = { deleting = null }) { fromServer ->
            deleting = null
            mail.apply(Target.Ids(listOf(msg.id)), MailAction("delete", fromServer = fromServer))
        }
    }
    val lists = mail.lists
    val grouped = lists.size > 1 || lists.firstOrNull()?.group != Group.All
    // One plain list loads more by itself at its end; groups have a button each.
    val single = lists.singleOrNull()?.takeIf { it.group == Group.All }
    val nearEnd by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 10
        }
    }
    LaunchedEffect(nearEnd, single?.messages?.size) { if (nearEnd && single?.hasMore == true) mail.loadMore(Group.All) }

    if (mail.total == 0) {
        when {
            mail.loading -> Loading()
            mail.loadError != null -> Centered(mail.loadError!!, icon = Icons.Outlined.CloudOff) { TextButton(onClick = { mail.refresh(pull = true) }) { Text("Try again") } }
            else -> Centered(if (mail.filter.query.isNotBlank() || mail.filter.active) "No messages match." else "No messages here.", icon = Icons.Outlined.Inbox)
        }
        return
    }
    LazyColumn(state = state, modifier = Modifier.fillMaxSize().testTag("message-list")) {
        for (gl in lists) {
            if (grouped && gl.total == 0) continue
            val g = gl.group
            val open = !grouped || g !in mail.collapsed
            if (grouped) {
                stickyHeader(key = "g-" + g.name) { GroupHeader(g, gl.total, open) { mail.toggleGroup(g) } }
            }
            if (!open) continue
            val threads = if (mail.threaded) buildThreads(gl.messages) else gl.messages.map { MailThread(listOf(it)) }
            val rows = threadRows(threads, mail.openThreads)
            items(rows, key = { "${g.name}-${it.msg.id}" }) { r ->
                val msg = r.msg
                SwipeRow(msg, m.swipe, enabled = !mail.selecting && r.thread.count == 1, onAction = { swiped(it, msg) }) {
                    MessageRow(
                        msg,
                        selected = mail.allMatching || r.selectIds.all { it in mail.selected },
                        onClick = { if (mail.selecting) mail.toggleMany(r.selectIds) else m.read(msg.id) },
                        open = msg.id == openId,
                        onLongClick = { mail.toggleMany(r.selectIds) },
                        onStar = { mail.apply(Target.Ids(listOf(msg.id)), MailAction(if (msg.starred) "unstar" else "star")) },
                        spam = mail.spamAction(listOf(msg)),
                        onSpam = { mail.apply(Target.Ids(r.selectIds), it) },
                        count = if (r.lead) r.thread.count else 0,
                        expanded = msg.id in mail.openThreads,
                        onToggleThread = { mail.toggleThread(msg.id) },
                        unread = if (r.lead) r.thread.unread else !msg.seen,
                        child = r.child,
                    )
                }
                HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
            if (mail.loadingMore == g || (gl.messages.isEmpty() && gl.total > 0)) {
                item(key = "more-" + g.name) { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { SmallSpinner() } }
            } else if (gl.hasMore && single == null) {
                item(key = "more-" + g.name) {
                    TextButton(onClick = { mail.loadMore(g) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Show more (${gl.total - gl.messages.size} more)")
                    }
                }
            }
        }
        item(key = "footer") {
            Box(Modifier.fillMaxWidth().padding(16.dp, 16.dp, 16.dp, 88.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (mail.total == 1) "1 message" else "${mail.total} messages",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The number of messages in a conversation; a tap shows or hides the others. */
@Composable
private fun ThreadBadge(id: String, count: Int, expanded: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.padding(end = 6.dp).testTag("thread-$id"),
    ) {
        Row(Modifier.padding(start = 6.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("$count", style = MaterialTheme.typography.labelMedium)
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, if (expanded) "Hide the conversation" else "Show the conversation", Modifier.size(16.dp))
        }
    }
}

@Composable
private fun GroupHeader(g: Group, count: Int, open: Boolean, onToggle: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, onClick = onToggle, modifier = Modifier.fillMaxWidth().testTag("group-${g.name}")) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = if (open) "Collapse" else "Expand", modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(g.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("count-${g.name}"))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageRow(
    msg: MessageSummary,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onStar: () -> Unit,
    spam: MailAction = MailAction("spam"),
    onSpam: (MailAction) -> Unit = {},
    count: Int = 0,
    expanded: Boolean = false,
    onToggleThread: () -> Unit = {},
    unread: Boolean = !msg.seen,
    child: Boolean = false,
    open: Boolean = false,
) {
    val bg = when {
        selected -> MaterialTheme.colorScheme.secondaryContainer
        open -> MaterialTheme.colorScheme.surfaceContainerHighest
        child -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> Color.Transparent
    }
    Row(
        Modifier.fillMaxWidth().background(bg).combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .heightIn(min = 88.dp).padding(start = if (child) 32.dp else 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(msg.sender, selected)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            val weight = if (!unread) FontWeight.Normal else FontWeight.Bold
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (count > 1) ThreadBadge(msg.id, count, expanded, onToggleThread)
                if (msg.spam) SpamLabel()
                if (msg.importance > 0) Icon(Icons.Outlined.PriorityHigh, "Important", Modifier.size(16.dp), tint = MailColors.important)
                if (msg.importance < 0) Icon(Icons.Outlined.LowPriority, "Low importance", Modifier.size(16.dp), tint = MailColors.low)
                Text(msg.sender, style = MaterialTheme.typography.bodyLarge, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (msg.hasAttachments) Icon(Icons.Outlined.Attachment, "Has attachments", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    Format.shortDate(msg.date),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = weight,
                    color = if (!unread) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
            Text(msg.subjectText, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            if (msg.snippet.isNotBlank()) {
                Text(msg.snippet, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val tags = msg.tags.orEmpty()
            if (tags.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                    tags.take(4).forEach { TagChip(it) }
                    if (tags.size > 4) Text("+${tags.size - 4}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onStar, modifier = Modifier.size(48.dp, 44.dp)) {
                if (msg.starred) Icon(Icons.Filled.Star, "Remove star", tint = MailColors.star) else Icon(Icons.Outlined.StarBorder, "Star", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SpamButton(spam, Modifier.size(48.dp, 44.dp).testTag("spam-${msg.id}"), MaterialTheme.colorScheme.onSurfaceVariant, onSpam)
        }
    }
}

/** Marks as spam, or takes the mark back, whichever [action] is. */
@Composable
fun SpamButton(action: MailAction, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, onClick: (MailAction) -> Unit) {
    IconButton(onClick = { onClick(action) }, modifier = modifier) {
        if (action.type == "spam") Icon(Icons.Outlined.Report, "Mark as spam", tint = tint) else Icon(Icons.Outlined.ReportOff, "Not spam", tint = tint)
    }
}

@Composable
private fun SpamLabel() {
    Text(
        "Spam",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.padding(end = 6.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

@Composable
fun TagChip(tag: String) {
    Text(
        tag,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.tertiaryContainer).padding(horizontal = 6.dp, vertical = 1.dp),
        color = MaterialTheme.colorScheme.onTertiaryContainer,
    )
}

@Composable
fun Avatar(name: String, selected: Boolean = false) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary)
        } else {
            Text(
                name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "?",
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

@Composable
internal fun DeleteDialog(count: Int, onDismiss: () -> Unit, onConfirm: (Boolean) -> Unit) {
    var fromServer by remember { mutableStateOf(false) }
    val what = if (count == 1) "this message" else "$count messages"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete $what?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                RadioRow("Only in MailDaemon", !fromServer, help = "Stays on the mail server and is not downloaded again.") { fromServer = false }
                RadioRow("In MailDaemon and on the server", fromServer, help = "Removed from its folder on the mail server for good. This cannot be undone.") { fromServer = true }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(fromServer) }) {
                Text(if (fromServer) "Delete everywhere" else "Delete here", color = if (fromServer) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
