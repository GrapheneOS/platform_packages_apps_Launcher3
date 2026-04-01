/*
 * Copyright (C) 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.launcher3.organizer.creation.screen.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.launcher3.R

/** Common back button for all organizer screens. */
@Composable
fun OrganizerBackButton(onClick: () -> Unit) {
    OrganizerActionButton(
        icon = Icons.AutoMirrored.Filled.ArrowBack,
        onClick = onClick,
        contentDescription = stringResource(R.string.organizer_back_button_content_description),
    )
}

/** Common back button for all organizer screens. */
@Composable
fun OrganizerCloseButton(onClick: () -> Unit) {
    OrganizerActionButton(
        icon = Icons.Default.Close,
        onClick = onClick,
        contentDescription = stringResource(R.string.organizer_close_button_content_description),
    )
}

/** Common composable for buttons used in action buttons in the Organizer space. */
@Composable
private fun OrganizerActionButton(
    icon: ImageVector,
    onClick: () -> Unit,
    contentDescription: String,
) {
    IconButton(
        onClick = onClick,
        modifier =
            Modifier.background(
                colorResource(R.color.customColorSurfaceEffect1),
                shape = OrganizerActionButtons.circleShape,
            ),
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = colorResource(R.color.materialColorOnSurface),
        )
    }
}

private object OrganizerActionButtons {
    val circleShape = RoundedCornerShape(size = 360.dp)
}
