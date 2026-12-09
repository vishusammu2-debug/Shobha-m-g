package com.example.ui.imagegen

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.GeneratedImageItem
import com.example.model.UsageQuota
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.DeepSapphireContainer
import com.example.ui.theme.ElectricAzure
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.RoyalAbyss
import com.example.ui.theme.RoyalMidnight
import com.example.ui.theme.RoyalSapphireBorder
import com.example.ui.theme.RoyalSapphireElevated
import com.example.ui.theme.RoyalSapphireSurface
import com.example.ui.theme.VerifiedEmerald
import java.io.File

@Composable
fun ImageGenScreen(
    uiState: ImageGenUiState,
    gallery: List<GeneratedImageItem>,
    promptText: String,
    editingSourceItem: GeneratedImageItem?,
    usageQuota: UsageQuota,
    isPremiumActive: Boolean,
    statusBanner: String?,
    pendingShareIntent: Intent?,
    onPromptChanged: (String) -> Unit,
    onGenerateClicked: () -> Unit,
    onCancelClicked: () -> Unit,
    onRetryClicked: () -> Unit,
    onSaveClicked: (GeneratedImageItem) -> Unit,
    onShareClicked: (GeneratedImageItem) -> Unit,
    onConsumeShareIntent: () -> Unit,
    onEditAndRegenerateClicked: (GeneratedImageItem) -> Unit,
    onClearEditingSource: () -> Unit,
    onSelectGalleryItem: (GeneratedImageItem) -> Unit,
    onDeleteGalleryItem: (GeneratedImageItem) -> Unit,
    onDismissBanner: () -> Unit,
    onNavigateToPremium: () -> Unit,
) {
    val context = LocalContext.current

    LaunchedEffect(pendingShareIntent) {
        if (pendingShareIntent != null) {
            try {
                context.startActivity(pendingShareIntent)
            } finally {
                onConsumeShareIntent()
            }
        }
    }

    val imageLimit = usageQuota.imageLimit.takeIf { it > 0 } ?: UsageQuota.DEFAULT_FREE_IMAGE_LIMIT
    val usedCount = usageQuota.imagesGenerated.coerceAtLeast(0)
    val remainingCount = (imageLimit - usedCount).coerceAtLeast(0)
    val isFreeExhausted = !isPremiumActive && remainingCount <= 0
    val isGenerating = uiState is ImageGenUiState.Generating

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(RoyalMidnight, RoyalAbyss, RoyalMidnight))),
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header & Account Image Allowance Card
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(
                    1.5.dp,
                    if (isPremiumActive) VerifiedEmerald.copy(alpha = 0.7f) else ChampagneGold.copy(alpha = 0.75f),
                ),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_allowance_card"),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "AETHERON IMAGE STUDIO",
                                style = MaterialTheme.typography.headlineSmall,
                                color = ChampagneGold,
                            )
                            Text(
                                text = "Gemini AI Image Synthesis",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isPremiumActive) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(VerifiedEmerald.copy(alpha = 0.2f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Verified,
                                    contentDescription = null,
                                    tint = VerifiedEmerald,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "UNLIMITED*",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = VerifiedEmerald,
                                )
                            }
                        } else {
                            Text(
                                text = "$remainingCount/$imageLimit Left",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isFreeExhausted) PendingAmber else ChampagneGold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DeepSapphireContainer)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                                    .testTag("free_image_balance_badge"),
                            )
                        }
                    }

                    if (isPremiumActive) {
                        Text(
                            text = "Premium Active — Unlimited AI image generation while your subscription is active.*",
                            style = MaterialTheme.typography.bodyMedium,
                            color = VerifiedEmerald,
                        )
                        Text(
                            text = "*Subject to actual AI provider availability and applicable service limits.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        Text(
                            text = "Free Plan Image Balance: $remainingCount/$imageLimit remaining ($usedCount of $imageLimit used on your account).",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isFreeExhausted) PendingAmber else ElectricAzure,
                        )
                        LinearProgressIndicator(
                            progress = { (remainingCount.toFloat() / imageLimit.toFloat()).coerceIn(0f, 1f) },
                            color = if (isFreeExhausted) PendingAmber else ChampagneGold,
                            trackColor = RoyalMidnight,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                        if (isFreeExhausted) {
                            Text(
                                text = "You have used all $imageLimit free AI image generations on this account. Upgrade to Aetheron AI Premium (₹19) to unlock Unlimited* image generation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Button(
                                onClick = onNavigateToPremium,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGold,
                                    contentColor = RoyalMidnight,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("image_limit_upgrade_button"),
                            ) {
                                Icon(Icons.Filled.WorkspacePremium, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(8.dp))
                                Text("Upgrade to Premium (₹19)")
                            }
                        } else {
                            Text(
                                text = "Only successfully generated images use a credit. Failed or cancelled requests are never charged.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (!statusBanner.isNullOrBlank()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = RoyalSapphireElevated),
                    border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = statusBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = onDismissBanner) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss message")
                        }
                    }
                }
            }

            // Prompt & Controls Card
            Card(
                colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                border = BorderStroke(1.dp, RoyalSapphireBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (editingSourceItem != null) {
                        OutlinedCard(
                            border = BorderStroke(1.dp, ElectricAzure.copy(alpha = 0.7f)),
                            colors = CardDefaults.outlinedCardColors(containerColor = DeepSapphireContainer),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                AsyncImage(
                                    model = File(editingSourceItem.filePath),
                                    contentDescription = "Reference image",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Regenerating with Reference Image",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ElectricAzure,
                                    )
                                    Text(
                                        text = editingSourceItem.prompt,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = onClearEditingSource) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear reference image")
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = promptText,
                        onValueChange = onPromptChanged,
                        label = { Text("Describe the image you want to create") },
                        placeholder = { Text("e.g. Golden Mysore Palace glowing at twilight in royal watercolor...") },
                        minLines = 2,
                        maxLines = 5,
                        enabled = !isGenerating,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ChampagneGold,
                            unfocusedBorderColor = RoyalSapphireBorder,
                            focusedContainerColor = RoyalAbyss,
                            unfocusedContainerColor = RoyalAbyss,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("image_prompt_input"),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onGenerateClicked,
                            enabled = !isGenerating && promptText.isNotBlank() && !isFreeExhausted,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChampagneGold,
                                contentColor = RoyalMidnight,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("generate_image_button"),
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(if (isGenerating) "Generating..." else "Generate Image")
                        }

                        if (isGenerating) {
                            OutlinedButton(
                                onClick = onCancelClicked,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, PendingAmber),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("cancel_image_button"),
                            ) {
                                Text("Cancel", color = PendingAmber)
                            }
                        }
                    }
                }
            }

            // Active Output / Progress / Error Panel
            when (uiState) {
                is ImageGenUiState.Idle -> {
                    OutlinedCard(
                        border = BorderStroke(1.dp, RoyalSapphireBorder),
                        colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Filled.Collections,
                                contentDescription = null,
                                tint = ChampagneGold,
                                modifier = Modifier.size(40.dp),
                            )
                            Text(
                                text = "Enter a prompt above to generate artwork",
                                style = MaterialTheme.typography.titleMedium,
                                color = ChampagneGold,
                            )
                            Text(
                                text = "Generated images can be saved to your device gallery, shared, or regenerated with edited prompts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                is ImageGenUiState.Generating -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DeepSapphireContainer),
                        border = BorderStroke(1.dp, ChampagneGold.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("image_generating_card"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator(color = ChampagneGold)
                            Text(
                                text = if (uiState.isRegeneration) {
                                    "Regenerating image with edited prompt..."
                                } else {
                                    "Creating your AI image..."
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = ChampagneGold,
                            )
                            Text(
                                text = "\"${uiState.prompt}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                is ImageGenUiState.Error -> {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ErrorCrimson.copy(alpha = 0.14f)),
                        border = BorderStroke(1.dp, ErrorCrimson),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("image_error_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = ErrorCrimson)
                                Text(
                                    text = "Image Generation Unsuccessful",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = ErrorCrimson,
                                )
                            }
                            Text(
                                text = uiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (!isFreeExhausted) {
                                    OutlinedButton(
                                        onClick = onRetryClicked,
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("retry_image_button"),
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Retry")
                                    }
                                } else {
                                    Button(
                                        onClick = onNavigateToPremium,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ChampagneGold,
                                            contentColor = RoyalMidnight,
                                        ),
                                        modifier = Modifier.height(48.dp),
                                    ) {
                                        Text("Upgrade to Premium (₹19)")
                                    }
                                }
                            }
                        }
                    }
                }

                is ImageGenUiState.Success -> {
                    val active = uiState.item
                    Card(
                        colors = CardDefaults.cardColors(containerColor = RoyalSapphireSurface),
                        border = BorderStroke(1.5.dp, ChampagneGold.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generated_image_preview_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AsyncImage(
                                model = File(active.filePath),
                                contentDescription = active.prompt,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(RoyalAbyss),
                            )
                            Text(
                                text = active.prompt,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onSaveClicked(active) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("save_image_button"),
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Save")
                                }
                                OutlinedButton(
                                    onClick = { onShareClicked(active) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("share_image_button"),
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.size(6.dp))
                                    Text("Share")
                                }
                            }
                            OutlinedButton(
                                onClick = { onEditAndRegenerateClicked(active) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("regenerate_image_button"),
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(18.dp), tint = ChampagneGold)
                                Spacer(Modifier.size(6.dp))
                                Text("Edit Prompt & Regenerate", color = ChampagneGold)
                            }
                        }
                    }
                }
            }

            // Generated Images Gallery
            if (gallery.isNotEmpty()) {
                Text(
                    text = "Generated Images Gallery (${gallery.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold,
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    gallery.forEach { item ->
                        OutlinedCard(
                            border = BorderStroke(1.dp, RoyalSapphireBorder),
                            colors = CardDefaults.outlinedCardColors(containerColor = RoyalSapphireSurface),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectGalleryItem(item) }
                                .testTag("gallery_item_${item.id}"),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = File(item.filePath),
                                    contentDescription = item.prompt,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(72.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = item.prompt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        TextButton(
                                            onClick = { onEditAndRegenerateClicked(item) },
                                            modifier = Modifier.height(36.dp),
                                        ) {
                                            Text("Regenerate", color = ChampagneGold)
                                        }
                                        TextButton(
                                            onClick = { onSaveClicked(item) },
                                            modifier = Modifier.height(36.dp),
                                        ) {
                                            Text("Save", color = ElectricAzure)
                                        }
                                        TextButton(
                                            onClick = { onShareClicked(item) },
                                            modifier = Modifier.height(36.dp),
                                        ) {
                                            Text("Share", color = VerifiedEmerald)
                                        }
                                    }
                                }
                                IconButton(onClick = { onDeleteGalleryItem(item) }) {
                                    Icon(
                                        Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete image from gallery",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
