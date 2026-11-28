package app.levior.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.levior.core.designsystem.LeviorTypography
import app.levior.core.designsystem.LocalLeviorColors
import app.levior.core.model.CoordinateSystem
import app.levior.core.model.GeoPoint
import app.levior.core.model.HistoryEntry
import app.levior.core.model.SavedPlace

enum class LibraryTab(val label: String) {
    FAVORITES("收藏"),
    HISTORY("最近"),
}

@Composable
fun LibraryPanelContent(
    selectedTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
    savedPlaces: List<SavedPlace>,
    historyEntries: List<HistoryEntry>,
    displaySystem: CoordinateSystem,
    onPickPoint: (GeoPoint, String) -> Unit,
    onTogglePin: (SavedPlace) -> Unit,
    onRenamePlace: (Long, String, String) -> Unit,
    onDeletePlace: (Long) -> Unit,
    onDeleteHistory: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onImportFavoritesJson: () -> Unit = {},
    onExportFavoritesJson: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    var editingPlace by remember { mutableStateOf<SavedPlace?>(null) }
    var selectedGroup by remember { mutableStateOf<String?>(null) }
    val groups = remember(savedPlaces) {
        savedPlaces.map { it.groupName.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }
    val filteredPlaces = remember(savedPlaces, selectedGroup) {
        if (selectedGroup == null || selectedGroup !in groups) savedPlaces
        else savedPlaces.filter { it.groupName.trim() == selectedGroup }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Compact equal-width segmented switcher tailored for half-screen sidebar width
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.surfaceVariant.copy(
                            alpha = when {
                                !leviorColors.isGlassHud -> 0.92f
                                leviorColors.isDark -> 0.12f
                                else -> 0.16f
                            }
                        )
                    )
                    .border(1.dp, leviorColors.hairline, CircleShape)
                    .padding(2.dp),
            ) {
                LibraryTab.entries.forEach { tab ->
                    val active = tab == selectedTab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(
                                if (active) leviorColors.ctaContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f)
                            )
                            .clickable { onSelectTab(tab) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = tab.label,
                            style = if (active) {
                                MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None)
                            } else {
                                MaterialTheme.typography.labelMedium
                            },
                            color = if (active) leviorColors.ctaContent else leviorColors.secondaryText,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }

            if (selectedTab == LibraryTab.FAVORITES) {
                IconButton(onClick = onImportFavoritesJson, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.FileUpload,
                        contentDescription = "导入收藏 JSON",
                        tint = leviorColors.secondaryText,
                        modifier = Modifier.size(16.dp),
                    )
                }
                if (savedPlaces.isNotEmpty()) {
                    IconButton(onClick = onExportFavoritesJson, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = "导出收藏 JSON",
                            tint = leviorColors.secondaryText,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else if (selectedTab == LibraryTab.HISTORY && historyEntries.isNotEmpty()) {
                IconButton(onClick = onClearHistory, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "清空历史",
                        tint = leviorColors.secondaryText,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (selectedTab == LibraryTab.FAVORITES && groups.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GroupFilterChip(
                    label = "全部 (${savedPlaces.size})",
                    selected = selectedGroup == null || selectedGroup !in groups,
                    onClick = { selectedGroup = null },
                )
                groups.forEach { group ->
                    GroupFilterChip(
                        label = group,
                        selected = selectedGroup == group,
                        onClick = { selectedGroup = if (selectedGroup == group) null else group },
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }

        when (selectedTab) {
            LibraryTab.FAVORITES -> {
                if (filteredPlaces.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Rounded.BookmarkBorder,
                        title = "暂无收藏",
                        subtitle = "地图选点后点星标即可归档",
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filteredPlaces, key = { it.id }) { place ->
                            SavedPlaceRow(
                                place = place,
                                displaySystem = displaySystem,
                                onClick = { onPickPoint(place.point, place.name) },
                                onTogglePin = { onTogglePin(place) },
                                onEdit = { editingPlace = place },
                                onDelete = { onDeletePlace(place.id) },
                            )
                        }
                    }
                }
            }

            LibraryTab.HISTORY -> {
                if (historyEntries.isEmpty()) {
                    EmptyLibraryState(
                        icon = Icons.Rounded.History,
                        title = "暂无记录",
                        subtitle = "启动模拟后会自动保留落点",
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(historyEntries, key = { it.id }) { entry ->
                            HistoryEntryRow(
                                entry = entry,
                                displaySystem = displaySystem,
                                onClick = { onPickPoint(entry.point, entry.name) },
                                onDelete = { onDeleteHistory(entry.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    editingPlace?.let { target ->
        RenamePlaceDialog(
            initialName = target.name,
            initialGroup = target.groupName,
            onDismiss = { editingPlace = null },
            onConfirm = { newName, newGroup ->
                onRenamePlace(target.id, newName, newGroup)
                editingPlace = null
            },
        )
    }
}

@Composable
private fun GroupFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (selected) leviorColors.accentSoft
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (leviorColors.isGlassHud) 0.14f else 0.85f)
            )
            .border(
                width = 1.dp,
                color = if (selected) leviorColors.accent else leviorColors.hairline,
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(shadow = androidx.compose.ui.graphics.Shadow.None),
            color = if (selected) leviorColors.accent else leviorColors.secondaryText,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun SavedPlaceRow(
    place: SavedPlace,
    displaySystem: CoordinateSystem,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val shown = place.point.toSystem(displaySystem)
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = when {
                        !leviorColors.isGlassHud -> 0.92f
                        leviorColors.isDark -> 0.10f
                        else -> 0.14f
                    }
                )
            )
            .border(1.dp, leviorColors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (place.pinned) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "已置顶",
                        tint = leviorColors.accent,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = place.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = place.groupName.ifBlank { shown.formatTabular(4) },
                style = if (place.groupName.isNotBlank()) {
                    MaterialTheme.typography.bodySmall
                } else {
                    LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow)
                },
                color = leviorColors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Box {
            IconButton(onClick = { menuExpanded = true }, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "更多操作",
                    tint = leviorColors.secondaryText,
                    modifier = Modifier.size(16.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
            ) {
                DropdownMenuItem(
                    text = { Text(if (place.pinned) "取消置顶" else "置顶") },
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    },
                )
                DropdownMenuItem(
                    text = { Text("重命名 / 分组") },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text("删除") },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun HistoryEntryRow(
    entry: HistoryEntry,
    displaySystem: CoordinateSystem,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val leviorColors = LocalLeviorColors.current
    val shown = entry.point.toSystem(displaySystem)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = when {
                        !leviorColors.isGlassHud -> 0.92f
                        leviorColors.isDark -> 0.10f
                        else -> 0.14f
                    }
                )
            )
            .border(1.dp, leviorColors.hairline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = shown.formatTabular(4),
                style = LeviorTypography.CoordinateMono.copy(shadow = leviorColors.glassTextShadow),
                color = leviorColors.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "删除记录",
                tint = leviorColors.secondaryText,
                modifier = Modifier.size(15.dp),
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val leviorColors = LocalLeviorColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = leviorColors.secondaryText.copy(alpha = 0.55f),
            modifier = Modifier.size(26.dp),
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(text = title, style = MaterialTheme.typography.titleSmall)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = leviorColors.secondaryText,
        )
    }
}

@Composable
private fun RenamePlaceDialog(
    initialName: String,
    initialGroup: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var group by remember { mutableStateOf(initialGroup) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("编辑收藏") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = group,
                    onValueChange = { group = it },
                    label = { Text("分组标签（可选）") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, group) }) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
