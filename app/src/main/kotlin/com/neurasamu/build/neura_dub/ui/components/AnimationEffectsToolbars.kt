package com.neurasamu.build.neura_dub.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neurasamu.build.neura_dub.ui.theme.StudioBg
import com.neurasamu.build.neura_dub.ui.theme.StudioCyan
import com.neurasamu.build.neura_dub.ui.theme.StudioRose

@Composable
fun AnimationActionToolbar(
    hasSelectedClip: Boolean,
    canSplit: Boolean,
    onAddAnimation: () -> Unit,
    onEditSelected: () -> Unit,
    onSplitSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CloseCross,
                    contentDescription = "Cancel",
                    tint = Color(0xFFB5B5B5),
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InlineStudioActionTile("Add", StudioIcons.SparklesMagic, Color(0xFF5FA8FF), enabled = true, onClick = onAddAnimation)
                InlineStudioActionTile("Edit", StudioIcons.EditPencil, Color.White, enabled = hasSelectedClip, onClick = onEditSelected)
                InlineStudioActionTile("Split", StudioIcons.Scissors, StudioCyan, enabled = canSplit, onClick = onSplitSelected)
                InlineStudioActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSelectedClip, onClick = onDuplicateSelected)
                InlineStudioActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSelectedClip, onClick = onDeleteSelected)
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun EffectsActionToolbar(
    hasSelectedClip: Boolean,
    canSplit: Boolean,
    onAddEffect: () -> Unit,
    onEditSelected: () -> Unit,
    onSplitSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CloseCross,
                    contentDescription = "Cancel",
                    tint = Color(0xFFB5B5B5),
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InlineStudioActionTile("Add", StudioIcons.SparklesMagic, Color(0xFFC084FC), enabled = true, onClick = onAddEffect)
                InlineStudioActionTile("Edit", StudioIcons.EditPencil, Color.White, enabled = hasSelectedClip, onClick = onEditSelected)
                InlineStudioActionTile("Split", StudioIcons.Scissors, StudioCyan, enabled = canSplit, onClick = onSplitSelected)
                InlineStudioActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSelectedClip, onClick = onDuplicateSelected)
                InlineStudioActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSelectedClip, onClick = onDeleteSelected)
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun AdjustActionToolbar(
    hasSelectedClip: Boolean,
    canSplit: Boolean,
    onAddAdjust: () -> Unit,
    onEditSelected: () -> Unit,
    onSplitSelected: () -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onCancel),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CloseCross,
                    contentDescription = "Cancel",
                    tint = Color(0xFFB5B5B5),
                    modifier = Modifier.size(17.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InlineStudioActionTile("Add Adjust", StudioIcons.Sliders, Color(0xFF14B8A6), enabled = true, onClick = onAddAdjust)
                InlineStudioActionTile("Edit", StudioIcons.EditPencil, Color.White, enabled = hasSelectedClip, onClick = onEditSelected)
                InlineStudioActionTile("Split", StudioIcons.Scissors, StudioCyan, enabled = canSplit, onClick = onSplitSelected)
                InlineStudioActionTile("Duplicate", StudioIcons.Duplicate, Color.White, enabled = hasSelectedClip, onClick = onDuplicateSelected)
                InlineStudioActionTile("Delete", StudioIcons.Trash, StudioRose, enabled = hasSelectedClip, onClick = onDeleteSelected)
            }

            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioCyan)
                    .clickable(onClick = onConfirm),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = StudioIcons.CheckMark,
                    contentDescription = "Done",
                    tint = StudioBg,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun InlineStudioActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) tint else Color(0xFF4F4F4F),
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = label,
            color = if (enabled) Color(0xFFE5E5E5) else Color(0xFF4F4F4F),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
