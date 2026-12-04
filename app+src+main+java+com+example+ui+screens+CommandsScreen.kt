package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import com.example.commands.InstalledAppInfo

private data class CommandCategory(
    val title: String,
    val icon: ImageVector,
    val items: List<CommandSample>
)

private data class CommandSample(
    val phrase: String,
    val description: String
)

@Composable
fun CommandsScreen(
    installedApps: List<InstalledAppInfo>,
    onRefreshApps: () -> Unit,
    onLaunchApp: (InstalledAppInfo) -> Unit,
    onRunCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val categories = remember {
        listOf(
            CommandCategory(
                title = "Ilovalarni ochish",
                icon = Icons.Rounded.Apps,
                items = listOf(
                    CommandSample("Telegramni och", "Telegram ilovasini ishga tushiradi"),
                    CommandSample("YouTube ni och", "YouTube ilovasini ochadi"),
                    CommandSample("Instagramni och", "Instagram ilovasini ochadi"),
                    CommandSample("Sozlamalarni och", "Telefon sozlamalarini ochadi"),
                    CommandSample("Kamerani och", "Kamera ilovasini ochadi")
                )
            ),
            CommandCategory(
                title = "Ekran va Navigatsiya (Voice Access)",
                icon = Icons.Rounded.Navigation,
                items = listOf(
                    CommandSample("Orqaga", "Oldingi oynaga qaytish"),
                    CommandSample("Bosh ekran", "Asosiy ekranga o‘tish"),
                    CommandSample("Oxirgi ilovalar", "Ochiq ilovalar ro‘yxati"),
                    CommandSample("Bildirishnomalar", "Bildirishnomalar pardasini tushirish"),
                    CommandSample("Pastga aylantir", "Ekranni pastga surish"),
                    CommandSample("Yuqoriga aylantir", "Ekranni yuqoriga surish"),
                    CommandSample("Skrinshot", "Ekran rasmini olish")
                )
            ),
            CommandCategory(
                title = "Raqamli va Matnli Bosish",
                icon = Icons.Rounded.TouchApp,
                items = listOf(
                    CommandSample("Raqamlarni ko'rsat", "Tugmalar ustida raqam belgilari chiqaradi"),
                    CommandSample("Raqamlarni yop", "Ekran raqamlarini yashiradi"),
                    CommandSample("3 ni bos", "3-raqamli tugmani bosadi"),
                    CommandSample("Sozlamalar ni bos", "Matni bo‘yicha tugmani bosadi"),
                    CommandSample("Ekranni o'qi", "Ekrandagi matnlarni ovozda o‘qiydi")
                )
            ),
            CommandCategory(
                title = "Qurilma, Media va Qidiruv",
                icon = Icons.Rounded.FlashlightOn,
                items = listOf(
                    CommandSample("Ovozni ko'tar", "Media tovushini oshiradi"),
                    CommandSample("Ovozni pasaytir", "Media tovushini pasaytiradi"),
                    CommandSample("Fonar yoq", "Chiroqni yoqadi"),
                    CommandSample("Fonar o'chir", "Chiroqni o‘chiradi"),
                    CommandSample("Wi-Fi sozlamalari", "Wi-Fi bo‘limini ochadi"),
                    CommandSample("Budilnik", "Soat va budilnikni ochadi"),
                    CommandSample("Qidir Toshkent ob-havo", "Google orqali qidiradi")
                )
            ),
            CommandCategory(
                title = "Gemini AI Ovozli Savollar",
                icon = Icons.Rounded.AutoAwesome,
                items = listOf(
                    CommandSample("Alisher Navoiy haqida qisqacha gapir", "Gemini AI javob beradi"),
                    CommandSample("Ingliz tilida 'Rahmat, yordamingiz uchun' qanday bo'ladi?", "Tarjima va izoh"),
                    CommandSample("Menga samarali kun rejasi tuzib ber", "Shaxsiy AI maslahat")
                )
            )
        )
    }

    val filteredApps = remember(installedApps, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) installedApps
        else installedApps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    val filteredCategories = remember(categories, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) categories
        else categories.mapNotNull { cat ->
            val matched = cat.items.filter {
                it.phrase.lowercase().contains(q) || it.description.lowercase().contains(q)
            }
            if (matched.isEmpty()) null else cat.copy(items = matched)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 760.dp)
    ) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text(stringResource(R.string.commands_search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .testTag("commands_search_input")
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "installed_apps_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.commands_apps_title)} (${filteredApps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.commands_apps_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshApps,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("refresh_apps_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Ilovalarni yangilash"
                        )
                    }
                }
            }

            if (filteredApps.isNotEmpty()) {
                item(key = "installed_apps_row") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(items = filteredApps, key = { it.packageName }) { app ->
                            InstalledAppCard(
                                app = app,
                                onClick = { onLaunchApp(app) }
                            )
                        }
                    }
                }
            } else {
                item(key = "no_apps_found") {
                    Text(
                        text = "Mos ilova topilmadi.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            item(key = "guide_header") {
                Text(
                    text = stringResource(R.string.commands_guide_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            items(items = filteredCategories, key = { it.title }) { category ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = category.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = category.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        category.items.forEach { sample ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onRunCommand(sample.phrase) }
                                    .testTag("command_sample_${sample.phrase.hashCode()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "«${sample.phrase}»",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = sample.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Sinab ko‘rish",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledAppCard(
    app: InstalledAppInfo,
    onClick: () -> Unit
) {
    val iconBitmap = remember(app.packageName) {
        runCatching { app.icon?.toBitmap(width = 96, height = 96)?.asImageBitmap() }.getOrNull()
    }

    Card(
        modifier = Modifier
            .width(126.dp)
            .clickable(onClick = onClick)
            .testTag("app_card_${app.packageName}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = app.label,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = app.label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp)
                )
            }
            Text(
                text = app.label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "«${app.label}ni och»",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}
