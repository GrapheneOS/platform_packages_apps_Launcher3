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

package com.android.launcher3.organizer.creation.screen.ui.spacecreator.loading

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.android.launcher3.R
import com.android.launcher3.organizer.creation.screen.ui.components.OrganizerBackButton
import com.android.launcher3.organizer.creation.screen.ui.spacecreator.SpaceCreatorViewModel

// This OptIn annotation is for the LoadingIndicator composable.
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LoadingClassification(
    viewModel: SpaceCreatorViewModel,
    onArrowBack: () -> Unit,
    onLoadingFinished: () -> Unit,
) {
    LaunchedEffect(viewModel.loadingClassification) {
        if (!viewModel.loadingClassification) onLoadingFinished()
    }
    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            CenterAlignedTopAppBar(
                modifier = Modifier.padding(LoadingClassificationDimens.contentSidePadding),
                colors =
                    TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                title = {
                    Text(
                        text = stringResource(R.string.organizer_create_screen_loading_title),
                        color = colorResource(R.color.materialColorOnSurface),
                    )
                },
                navigationIcon = { OrganizerBackButton(onArrowBack) },
            )
        },
        content = { padding ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                LoadingIndicator(
                    modifier =
                        Modifier.padding(padding)
                            .height(LoadingClassificationDimens.loadingIndicatorHeight)
                            .width(LoadingClassificationDimens.loadingIndicatorWidth),
                    color = colorResource(R.color.materialColorOnPrimary),
                )
            }
        },
    )
}

object LoadingClassificationDimens {
    val contentSidePadding = 24.dp
    val loadingIndicatorHeight = 254.dp
    val loadingIndicatorWidth = 254.dp
}
