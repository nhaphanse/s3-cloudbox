package org.nha.phan.ax.screen

import org.nha.phan.ax.*

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.outlined.FilePresent
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import ax_s3.composeapp.generated.resources.Res
import ax_s3.composeapp.generated.resources.logo
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.*
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BrowserScreen(
    config: S3Config,
    onBack: () -> Unit,
    showToast: (String, ToastType) -> Unit,
    window: java.awt.Window
) {
    var selectedBucket by remember { mutableStateOf<String?>(null) }
    var objects by remember { mutableStateOf<List<S3Object>>(emptyList()) }
    var loadingBucket by remember { mutableStateOf<String?>(null) }
    val s3Service = remember { S3Service() }
    val scope = rememberCoroutineScope()

    var showContextMenu by remember { mutableStateOf(false) }
    var contextMenuObject by remember { mutableStateOf<S3Object?>(null) }
    var mousePosition by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var hoveredObject by remember { mutableStateOf<S3Object?>(null) }

    var showBucketContextMenu by remember { mutableStateOf(false) }
    var contextMenuBucket by remember { mutableStateOf<String?>(null) }
    var bucketMousePosition by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var hoveredBucket by remember { mutableStateOf<String?>(null) }

    var showDeleteConfirm by remember { mutableStateOf(false) }
    var deleteTargetObject by remember { mutableStateOf<S3Object?>(null) }

    var showDuplicateDialog by remember { mutableStateOf(false) }
    var duplicateFiles by remember { mutableStateOf<List<java.io.File>>(emptyList()) }
    var duplicateBucket by remember { mutableStateOf<String?>(null) }

    var activeOperations by remember { mutableStateOf(listOf<FileOperation>()) }

    var searchQuery by remember { mutableStateOf("") }
    val filteredObjects by remember(objects, searchQuery) {
        derivedStateOf {
            if (searchQuery.isBlank()) objects
            else objects.filter { it.name.contains(searchQuery, ignoreCase = true) }
        }
    }

    // Drag and drop state
    var isDraggingOverSidebar by remember { mutableStateOf(false) }
    var isDraggingOverTable by remember { mutableStateOf(false) }
    val sidebarWidthPx = with(LocalDensity.current) { 250.dp.toPx() }

    fun refreshList() {
        selectedBucket?.let { bucket ->
            scope.launch {
                loadingBucket = bucket
                objects = try {
                    s3Service.listObjects(bucket)
                } catch (e: Exception) {
                    e.printStackTrace()
                    listOf(
                        S3Object("Error: ${e::class.simpleName} - ${e.message}", "-", 0)
                    )
                }
                loadingBucket = null
            }
        }
    }

    fun startOperation(type: OperationType, fileName: String, current: Int = 1, total: Int = 1, totalBytes: Long = 0): FileOperation {
        val op = FileOperation(type = type, fileName = fileName, current = current, total = total, totalBytes = totalBytes)
        activeOperations = activeOperations + op
        return op
    }

    fun updateOperation(op: FileOperation, transferredBytes: Long, totalBytes: Long) {
        scope.launch {
            activeOperations = activeOperations.map {
                if (it.id == op.id) it.copy(
                    transferredBytes = transferredBytes,
                    totalBytes = totalBytes
                ) else it
            }
        }
    }

    fun finishOperation(op: FileOperation) {
        activeOperations = activeOperations.filter { it.id != op.id }
    }

    fun uploadFiles(bucket: String, files: List<java.io.File>) {
        scope.launch {
            val total = files.size
            for ((index, file) in files.withIndex()) {
                val op = startOperation(OperationType.UPLOAD, file.name, current = index + 1,
                    total = total, totalBytes = file.length())
                val result = s3Service.uploadObject(bucket, file.name, file) {
                    transferred, totalSize -> updateOperation(op, transferred, totalSize)
                }
                finishOperation(op)
                if (result.isSuccess) {
                    showToast("Uploaded ${file.name} to $bucket", ToastType.SUCCESS)
                } else {
                    showToast("Failed to upload ${file.name}", ToastType.ERROR)
                }
            }
            if (bucket == selectedBucket) refreshList()
        }
    }

    fun checkAndUpload(bucket: String, files: List<java.io.File>) {
        val existingNames = objects.map { it.name }.toSet()
        val dupes = files.filter { it.name in existingNames }
        if (dupes.isNotEmpty() && bucket == selectedBucket) {
            duplicateFiles = files
            duplicateBucket = bucket
            showDuplicateDialog = true
        } else {
            uploadFiles(bucket, files)
        }
    }

    LaunchedEffect(config) {
        s3Service.connect(config)
    }

    LaunchedEffect(selectedBucket) {
        searchQuery = ""
        refreshList()
    }

    DisposableEffect(Unit) {
        onDispose {
            s3Service.close()
        }
    }

    // Drag and drop setup
    DisposableEffect(window) {
        val listener = object : DropTargetListener {
            override fun dragEnter(dtde: DropTargetDragEvent) {
                if (dtde.transferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                    dtde.acceptDrag(DnDConstants.ACTION_COPY)
                    val loc = javax.swing.SwingUtilities.convertPoint(
                        dtde.dropTargetContext.component, dtde.location, window
                    )
                    if (loc.x < sidebarWidthPx) {
                        isDraggingOverSidebar = true
                        isDraggingOverTable = false
                    } else {
                        isDraggingOverSidebar = false
                        isDraggingOverTable = true
                    }
                } else {
                    dtde.rejectDrag()
                }
            }

            override fun dragOver(dtde: DropTargetDragEvent) {
                dtde.acceptDrag(DnDConstants.ACTION_COPY)
                val loc = javax.swing.SwingUtilities.convertPoint(
                    dtde.dropTargetContext.component, dtde.location, window
                )
                if (loc.x < sidebarWidthPx) {
                    isDraggingOverSidebar = true
                    isDraggingOverTable = false
                } else {
                    isDraggingOverSidebar = false
                    isDraggingOverTable = true
                }
            }

            override fun dropActionChanged(dtde: DropTargetDragEvent) {}

            override fun dragExit(dte: DropTargetEvent) {
                isDraggingOverSidebar = false
                isDraggingOverTable = false
            }

            @Suppress("UNCHECKED_CAST")
            override fun drop(dtde: DropTargetDropEvent) {
                isDraggingOverSidebar = false
                isDraggingOverTable = false
                try {
                    dtde.acceptDrop(DnDConstants.ACTION_COPY)
                    val files = dtde.transferable.getTransferData(DataFlavor.javaFileListFlavor) as List<File>
                    val loc = javax.swing.SwingUtilities.convertPoint(
                        dtde.dropTargetContext.component, dtde.location, window
                    )
                    val targetBucket: String? = if (loc.x < sidebarWidthPx) {
                        val bucketAreaY = loc.y - 50
                        val bucketIndex = (bucketAreaY / 44).coerceIn(0, config.buckets.size - 1)
                        if (config.buckets.isNotEmpty()) config.buckets[bucketIndex] else null
                    } else {
                        selectedBucket
                    }

                    if (targetBucket != null && files.isNotEmpty()) {
                        checkAndUpload(targetBucket, files)
                    } else if (targetBucket == null) {
                        showToast("Select a bucket first", ToastType.ERROR)
                    }
                    dtde.dropComplete(true)
                } catch (e: Exception) {
                    dtde.dropComplete(false)
                    showToast("Drop failed: ${e.message}", ToastType.ERROR)
                }
            }
        }

        // Register DropTarget on all components in the JFrame hierarchy
        // Compose Desktop renders into a nested Swing component, so we need to cover all layers
        val targets = mutableListOf<java.awt.Component>()
        fun registerRecursively(component: java.awt.Component) {
            component.dropTarget = DropTarget(component, DnDConstants.ACTION_COPY, listener, true)
            targets.add(component)
            if (component is java.awt.Container) {
                component.components.forEach { registerRecursively(it) }
            }
        }
        registerRecursively(window)

        onDispose {
            targets.forEach { it.dropTarget = null }
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val borderColor = Color(0xFFECECF2)


    Row(modifier = Modifier.fillMaxSize()) {
        // Sidebar
        Surface(
            modifier = Modifier
                .width(250.dp)
                .fillMaxHeight()
                .drawBehind {
                    val strokeWidth = 1.5.dp.toPx()
                    drawLine(
                        color = borderColor,
                        start = androidx.compose.ui.geometry.Offset(size.width, 0f),
                        end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                        strokeWidth = strokeWidth
                    )
                    if (isDraggingOverSidebar) {
                        drawRoundRect(
                            color = Color(0xFF5E81F4),
                            style = Stroke(
                                width = 2.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                            ),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())
                        )
                    }
                }
                .then(if (isDraggingOverSidebar) Modifier.background(Color(0x1A5E81F4)) else Modifier),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, bottom = 12.dp, top = 12.dp)
                ) {
                    Image(
                        painter = painterResource(Res.drawable.logo),
                        contentDescription = "S3 CloudBox",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(30.dp)
                    )
                }
                val bucketListState = rememberLazyListState()
                Box(modifier = Modifier.weight(1f)) {
                    LazyColumn(state = bucketListState, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(config.buckets) { bucket ->
                            Box  {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (selectedBucket == bucket || hoveredBucket == bucket || (showBucketContextMenu && contextMenuBucket == bucket)) Color(0xFFF0F4FF) else Color.Transparent)
                                        .onPointerEvent(PointerEventType.Enter) { hoveredBucket = bucket }
                                        .onPointerEvent(PointerEventType.Exit) { hoveredBucket = null }
                                        .clickable(
                                            indication = null,
                                            interactionSource = remember { MutableInteractionSource() }
                                        ) { selectedBucket = bucket }
                                        .pointerInput(bucket) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    if (event.buttons.isSecondaryPressed) {
                                                        contextMenuBucket = bucket
                                                        bucketMousePosition = event.changes.first().position
                                                        showBucketContextMenu = true
                                                    }
                                                }
                                            }
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Folder,
                                        contentDescription = "Folder",
                                        tint = if (selectedBucket == bucket) MaterialTheme.colorScheme.primary else Color(0xFF8181A5),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = bucket,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = if (selectedBucket == bucket) Color.Black else Color(0xFF8181A5),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (showBucketContextMenu && contextMenuBucket == bucket) {
                                    val density = LocalDensity.current
                                    Box(modifier = with(density) {
                                        Modifier.offset(x = bucketMousePosition.x.toDp(), y = bucketMousePosition.y.toDp())
                                    }) {
                                        DropdownMenu(
                                            expanded = showBucketContextMenu,
                                            onDismissRequest = { showBucketContextMenu = false },
                                            modifier = Modifier.width(200.dp).background(Color.White)
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Upload file...", fontSize = 15.sp) },
                                                onClick = {
                                                    showBucketContextMenu = false
                                                    val fileDialog = FileDialog(Frame(), "Select File to Upload", FileDialog.LOAD)
                                                    fileDialog.isVisible = true
                                                    val directory = fileDialog.directory
                                                    val fileName = fileDialog.file
                                                    if (directory != null && fileName != null) {
                                                        val sourceFile = File(directory, fileName)
                                                        checkAndUpload(bucket, listOf(sourceFile))
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        Icons.Default.FileUpload,
                                                        contentDescription = "Upload"
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    VerticalScrollbar(
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        adapter = rememberScrollbarAdapter(scrollState = bucketListState)
                    )
                }
                Button(onClick = onBack, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(4.dp),
                ) {
                    Text("Back")
                }
            }
        }

        // Main Content
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)
            .drawBehind {
                if (isDraggingOverTable) {
                    drawRoundRect(
                        color = Color(0xFF5E81F4),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f))
                        ),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx())
                    )
                }
            }
            .then(if (isDraggingOverTable) Modifier.background(Color(0x1A5E81F4)) else Modifier)
        ) {
            if (selectedBucket == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Select a bucket from the sidebar", color = MaterialTheme.colorScheme.onSurface)
                }
            } else if (loadingBucket != null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {

                // Search
                var isSearchFocused by remember { mutableStateOf(false) }
                val searchLineColor = if (isSearchFocused) primaryColor else Color(0xFFECECF2)
                Row(
                    modifier = Modifier
                        .fillMaxWidth(0.33f)
                        .drawBehind {
                            val strokeWidth = 1.5.dp.toPx()
                            drawLine(
                                color = searchLineColor,
                                start = androidx.compose.ui.geometry.Offset(0f, size.height),
                                end = androidx.compose.ui.geometry.Offset(size.width, size.height),
                                strokeWidth = strokeWidth
                            )
                        }
                        .padding(horizontal = 0.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = Color(0xFF8181A5), modifier = Modifier.size(20.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                            modifier = Modifier.fillMaxWidth().onFocusChanged { isSearchFocused = it.isFocused },
                            decorationBox = { innerTextField ->
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    if (searchQuery.isEmpty()) {
                                        Text("Search files...", color = Color(0xFF8181A5), style = MaterialTheme.typography.bodyLarge)
                                    }
                                    innerTextField()
                                }
                            }
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", tint = Color(0xFF8181A5), modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Active operations progress
                if (activeOperations.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                        activeOperations.forEach { op ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    when (op.type) {
                                        OperationType.UPLOAD -> Icons.Default.FileUpload
                                        OperationType.DOWNLOAD -> Icons.Default.FileDownload
                                        OperationType.DELETE -> Icons.Default.Delete
                                    },
                                    contentDescription = null,
                                    tint = when (op.type) {
                                        OperationType.DELETE -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "${op.type.name.lowercase().replaceFirstChar { it.uppercase() }}ing ${op.fileName} (${op.current}/${op.total})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF8181A5),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (op.totalBytes > 0) {
                                    Text(
                                        op.formattedProgress,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF8181A5)
                                    )
                                }
                                val progressColor = when (op.type) {
                                    OperationType.DELETE -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                }
                                if (op.totalBytes > 0 && op.transferredBytes > 0) {
                                    LinearProgressIndicator(
                                        progress = { (op.transferredBytes.toFloat() / op.totalBytes).coerceIn(0f, 1f) },
                                        modifier = Modifier.width(120.dp).height(4.dp),
                                        color = progressColor,
                                        trackColor = Color(0xFFECECF2)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        modifier = Modifier.width(120.dp).height(4.dp),
                                        color = progressColor,
                                        trackColor = Color(0xFFECECF2)
                                    )
                                }
                            }
                        }
                    }
                }

                // Table Header
                Row(
                    modifier = Modifier.fillMaxWidth().background(Color(0xFFF5F5FA)).padding(8.dp).padding(end = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Name", Modifier.weight(3f), fontWeight = FontWeight.Medium, color = Color(0xFF8181A5))
                    Text("Modified Date", Modifier.weight(1.5f), fontWeight = FontWeight.Medium, color = Color(0xFF8181A5))
                    Text("Size", Modifier.weight(1f), fontWeight = FontWeight.Medium, color = Color(0xFF8181A5))
                    Text("Actions", Modifier.weight(0.8f), fontWeight = FontWeight.Medium, color = Color(0xFF8181A5))
                }

                val objectListState = rememberLazyListState()
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(state = objectListState, modifier = Modifier.fillMaxSize()) {
                        items(filteredObjects) { obj ->
                            Box {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (hoveredObject == obj || (showContextMenu && contextMenuObject == obj)) Color(0xFFF0F4FF) else Color.Transparent)
                                        .onPointerEvent(PointerEventType.Enter) { hoveredObject = obj }
                                        .onPointerEvent(PointerEventType.Exit) { hoveredObject = null }
                                        .pointerInput(obj) {
                                            awaitPointerEventScope {
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    if (event.buttons.isSecondaryPressed) {
                                                        contextMenuObject = obj
                                                        mousePosition = event.changes.first().position
                                                        showContextMenu = true
                                                    }
                                                }
                                            }
                                        }
                                        .padding(8.dp)
                                        .padding(end = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(Modifier.weight(3f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(
                                            Icons.Outlined.FilePresent,
                                            contentDescription = null,
                                            tint = Color(0xFF8181A5),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(obj.name, color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(obj.modifiedDate, Modifier.weight(1.5f), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(obj.formattedSize, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(Modifier.weight(0.8f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = {
                                                val fileDialog = FileDialog(Frame(), "Save File", FileDialog.SAVE)
                                                fileDialog.file = obj.name
                                                fileDialog.isVisible = true
                                                val directory = fileDialog.directory
                                                val fileName = fileDialog.file
                                                if (directory != null && fileName != null) {
                                                    val destinationFile = File(directory, fileName)
                                                    scope.launch {
                                                        val op = startOperation(OperationType.DOWNLOAD, obj.name, totalBytes = obj.sizeBytes)
                                                        val result = s3Service.downloadObject(selectedBucket!!, obj.name, destinationFile) { transferred, totalSize ->
                                                            updateOperation(op, transferred, totalSize)
                                                        }
                                                        finishOperation(op)
                                                        if (result.isSuccess) {
                                                            showToast("Downloaded ${obj.name} successfully", ToastType.SUCCESS)
                                                        } else {
                                                            showToast("Failed to download ${obj.name}", ToastType.ERROR)
                                                        }
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.FileDownload, contentDescription = "Save", tint = Color(0xFF8181A5), modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(
                                            onClick = {
                                                deleteTargetObject = obj
                                                showDeleteConfirm = true
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }

                                if (showContextMenu && contextMenuObject == obj) {
                                    val density = LocalDensity.current
                                    Box(modifier = with(density) {
                                        Modifier.offset(x = mousePosition.x.toDp(), y = mousePosition.y.toDp())
                                    }) {
                                    DropdownMenu(
                                        expanded = showContextMenu,
                                        onDismissRequest = { showContextMenu = false },
                                        modifier = Modifier.width(220.dp).background(Color.White)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Save to disk...", fontSize = 15.sp) },
                                            onClick = {
                                                showContextMenu = false
                                                val fileDialog = FileDialog(Frame(), "Save File", FileDialog.SAVE)
                                                fileDialog.file = obj.name
                                                fileDialog.isVisible = true
                                                val directory = fileDialog.directory
                                                val fileName = fileDialog.file
                                                if (directory != null && fileName != null) {
                                                    val destinationFile = File(directory, fileName)
                                                    scope.launch {
                                                        val op = startOperation(OperationType.DOWNLOAD, obj.name, totalBytes = obj.sizeBytes)
                                                        val result = s3Service.downloadObject(selectedBucket!!, obj.name, destinationFile) { transferred, totalSize ->
                                                            updateOperation(op, transferred, totalSize)
                                                        }
                                                        finishOperation(op)
                                                        if (result.isSuccess) {
                                                            showToast("Downloaded ${obj.name} successfully", ToastType.SUCCESS)
                                                        } else {
                                                            showToast("Failed to download ${obj.name}", ToastType.ERROR)
                                                        }
                                                    }
                                                }
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.FileDownload,
                                                    contentDescription = "Download"
                                                )
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = MaterialTheme.colorScheme.error, fontSize = 15.sp) },
                                            onClick = {
                                                showContextMenu = false
                                                deleteTargetObject = obj
                                                showDeleteConfirm = true
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = "Delete",
                                                    tint = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        )
                                    }
                                    }
                                }
                            }
                            HorizontalDivider(
                                Modifier.padding(end = 12.dp),
                                DividerDefaults.Thickness,
                                color = Color.LightGray.copy(alpha = 0.5f)
                            )
                        }
                    }
                    VerticalScrollbar(
                        modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight(),
                        adapter = rememberScrollbarAdapter(scrollState = objectListState)
                    )
                }
            }
        }
    }

    if (showDeleteConfirm && deleteTargetObject != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete files") },
            text = { Text("Do you want to delete file: ${deleteTargetObject!!.name}?") },
            confirmButton = {
                Button(
                    onClick = {
                        val objToDelete = deleteTargetObject!!
                        showDeleteConfirm = false
                        deleteTargetObject = null
                        scope.launch {
                            val op = startOperation(OperationType.DELETE, objToDelete.name)
                            val result = s3Service.deleteObject(selectedBucket!!, objToDelete.name)
                            finishOperation(op)
                            if (result.isSuccess) {
                                showToast("Deleted ${objToDelete.name} successfully", ToastType.SUCCESS)
                                refreshList()
                            } else {
                                showToast("Failed to delete ${objToDelete.name}", ToastType.ERROR)
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    showDeleteConfirm = false
                    deleteTargetObject = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showDuplicateDialog && duplicateFiles.isNotEmpty() && duplicateBucket != null) {
        val dupeNames = duplicateFiles
            .filter { file -> objects.any { it.name == file.name } }
            .joinToString(", ") { it.name }
        AlertDialog(
            onDismissRequest = {
                showDuplicateDialog = false
                duplicateFiles = emptyList()
                duplicateBucket = null
            },
            title = { Text("Duplicate files") },
            text = { Text("The following files already exist in the bucket: $dupeNames. Do you want to replace them?") },
            confirmButton = {
                Button(
                    onClick = {
                        val bucket = duplicateBucket!!
                        val files = duplicateFiles
                        showDuplicateDialog = false
                        duplicateFiles = emptyList()
                        duplicateBucket = null
                        uploadFiles(bucket, files)
                    }
                ) {
                    Text("Replace")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = {
                    showDuplicateDialog = false
                    duplicateFiles = emptyList()
                    duplicateBucket = null
                }) {
                    Text("Cancel")
                }
            }
        )
    }
}
