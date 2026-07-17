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

package com.android.launcher3.organizer.ui.composable

import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Arrangement.spacedBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FabPosition
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.android.launcher3.Flags
import com.android.launcher3.R
import com.android.launcher3.composelib.components.detectDragGesturesByPointerType
import com.android.launcher3.organizer.ui.viewmodel.DragAndDropWorkspaceState
import com.android.launcher3.organizer.ui.viewmodel.WorkspaceOrganizerUiState
import com.android.launcher3.organizer.ui.viewmodel.WorkspacePage

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun WorkspaceOrganizer(
    uiState: WorkspaceOrganizerUiState,
    onTransitionProgress: (Float) -> Unit = {},
    onArrowBack: () -> Unit,
    onNavigateToSpaceCreator: () -> Unit,
    onLoadPagePreview: (Int) -> Unit,
    onSelectPage: (Int) -> Unit,
    onMoveWorkspacePage: (Int, Int) -> Unit,
    onMoveSelectedWorkspacePage: (Int) -> Unit,
    onRemoveSelectedWorkspacePage: () -> Unit,
) {
    val selectedPageIndex =
        remember(uiState.selectedPageId, uiState.pages) {
            uiState.pages.indexOfFirst { it.pageId == uiState.selectedPageId }.coerceAtLeast(0)
        }
    val gridState = rememberLazyGridState(selectedPageIndex)
    val density = LocalDensity.current
    val maxOffsetPx = with(density) { WorkspaceOrganizerDimens.contentVerticalPadding.toPx() }

    val baseColor = colorResource(R.color.materialColorSurfaceDim)
    val topBarBackgroundColor by
        remember(baseColor) {
            derivedStateOf {
                if (gridState.firstVisibleItemIndex > 0) {
                    baseColor
                } else {
                    val offset = gridState.firstVisibleItemScrollOffset.toFloat()
                    val progress = (offset / maxOffsetPx).coerceIn(0f, 1f)
                    baseColor.copy(alpha = progress)
                }
            }
        }
    var showDeleteDialog by remember { mutableStateOf(false) }

    val transitionState = remember {
        MutableTransitionState(initialState = false).apply { targetState = true }
    }
    val transition = rememberTransition(transitionState, label = "Organizer Entry")
    val entryProgress by
        transition.animateFloat(
            transitionSpec = { organizerSpringSpec() },
            label = "Entry Progress",
        ) { state ->
            if (state) 1f else 0f
        }

    SideEffect { onTransitionProgress(entryProgress) }

    val organizerChromeAlpha = {
        if (entryProgress < ORGANIZER_CHROME_FADE_START_PROGRESS) {
            0f
        } else {
            (entryProgress - ORGANIZER_CHROME_FADE_START_PROGRESS) / ORGANIZER_CHROME_FADE_DURATION
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        modifier =
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = MIN_SCALE + (SCALE_RANGE * entryProgress)
                scaleY = MIN_SCALE + (SCALE_RANGE * entryProgress)
                alpha = entryProgress
            },
        floatingActionButton = {
            if (uiState.pages.size > 1) {
                Box(modifier = Modifier.graphicsLayer { alpha = organizerChromeAlpha() }) {
                    FloatingMenu(
                        pages = uiState.pages,
                        selectedPageId = uiState.selectedPageId,
                        onMoveSelectedWorkspacePage = onMoveSelectedWorkspacePage,
                        onRemoveSelectedWorkspacePage = { showDeleteDialog = true },
                    )
                }
            }
        },
        floatingActionButtonPosition = FabPosition.Center,
        topBar = {
            Box(
                modifier =
                    Modifier.fillMaxWidth().background(topBarBackgroundColor).graphicsLayer {
                        alpha = organizerChromeAlpha()
                    }
            ) {
                CenterAlignedTopAppBar(
                    modifier =
                        Modifier.padding(
                            start = WorkspaceOrganizerDimens.contentHorizontalPadding,
                            top = 0.dp,
                            end = WorkspaceOrganizerDimens.contentHorizontalPadding,
                            bottom = 0.dp,
                        ),
                    colors =
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = Color.Transparent,
                        ),
                    title = {},
                    navigationIcon = { OrganizerCloseButton(onArrowBack) },
                    actions = { OrganizerAddScreenButton(onNavigateToSpaceCreator) },
                )
            }
        },
    ) { padding ->
        WorkspaceOrganizerContent(
            uiState = uiState,
            padding = padding,
            onNavigateToSpaceCreator = onNavigateToSpaceCreator,
            gridState = gridState,
            onLoadPagePreview = onLoadPagePreview,
            onSelectPage = onSelectPage,
            onMoveWorkspacePage = onMoveWorkspacePage,
            progress = { entryProgress },
            organizerChromeAlpha = organizerChromeAlpha,
        )
    }

    if (showDeleteDialog) {
        DeleteConfirmationOverlay(
            onConfirm = {
                onRemoveSelectedWorkspacePage()
                showDeleteDialog = false
            },
            onCancel = { showDeleteDialog = false },
        )
    }
}

@Composable
private fun WorkspaceOrganizerContent(
    uiState: WorkspaceOrganizerUiState,
    padding: PaddingValues,
    onNavigateToSpaceCreator: () -> Unit,
    gridState: LazyGridState,
    onLoadPagePreview: (Int) -> Unit,
    onSelectPage: (Int) -> Unit,
    onMoveWorkspacePage: (Int, Int) -> Unit,
    progress: () -> Float,
    organizerChromeAlpha: () -> Float,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val containerSizePx =
            Size(
                width = with(density) { maxWidth.toPx() },
                height = with(density) { maxHeight.toPx() },
            )
        val topPaddingPx = with(density) { padding.calculateTopPadding().toPx() }
        val layoutMetrics =
            remember(density) {
                LayoutMetrics(
                    pageWidth =
                        with(density) { WorkspaceOrganizerDimens.workspacePageWidth.toPx() },
                    pageHeight =
                        with(density) { WorkspaceOrganizerDimens.workspacePageHeight.toPx() },
                    contentHorizontalPadding =
                        with(density) { WorkspaceOrganizerDimens.contentHorizontalPadding.toPx() },
                    contentVerticalPadding =
                        with(density) { WorkspaceOrganizerDimens.contentVerticalPadding.toPx() },
                    spacing =
                        with(density) { WorkspaceOrganizerDimens.workspaceOrganizerSpacing.toPx() },
                )
            }
        val dragAndDropState = remember { DragAndDropWorkspaceState() }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(2),
            horizontalArrangement = spacedBy(WorkspaceOrganizerDimens.workspaceOrganizerSpacing),
            verticalArrangement = spacedBy(WorkspaceOrganizerDimens.workspaceOrganizerSpacing),
            contentPadding =
                PaddingValues(
                    start = WorkspaceOrganizerDimens.contentHorizontalPadding,
                    top =
                        padding.calculateTopPadding() +
                            WorkspaceOrganizerDimens.contentVerticalPadding,
                    end = WorkspaceOrganizerDimens.contentHorizontalPadding,
                    bottom =
                        padding.calculateBottomPadding() +
                            WorkspaceOrganizerDimens.floatingMenuHeight +
                            WorkspaceOrganizerDimens.contentVerticalPadding +
                            WorkspaceOrganizerDimens.floatingMenuPadding.calculateTopPadding() +
                            WorkspaceOrganizerDimens.floatingMenuPadding.calculateBottomPadding(),
                ),
            modifier = Modifier.fillMaxSize(),
        ) {
            val selectedPageId = uiState.selectedPageId
            val displayPages = dragAndDropState.getDisplayPages(uiState.pages)
            itemsIndexed(displayPages, key = { _, item -> item.pageId }) { index, item ->
                WorkspaceOrganizerPage(
                    page = item,
                    isSelected = item.pageId == selectedPageId,
                    isSelectable = index > 0,
                    onLoadPreview = { onLoadPagePreview(item.pageId) },
                    onClick = { onSelectPage(item.pageId) },
                    organizerChromeAlpha = organizerChromeAlpha,
                    modifier =
                        Modifier.carouselToGridTransition(
                                index = index,
                                focusedPageIndex = {
                                    uiState.pages
                                        .indexOfFirst { it.pageId == selectedPageId }
                                        .coerceAtLeast(0)
                                },
                                progress = progress,
                                containerSizePx = containerSizePx,
                                topPaddingPx = topPaddingPx,
                                layoutMetrics = layoutMetrics,
                            )
                            .then(
                                if (index == 0) {
                                    Modifier
                                } else {
                                    reorderableItem(
                                        state = dragAndDropState,
                                        gridState = gridState,
                                        page = item,
                                        originalPages = uiState.pages,
                                        onDragStart = { onSelectPage(item.pageId) },
                                        onDragEnd = { toIndex ->
                                            onMoveWorkspacePage(item.pageId, toIndex)
                                        },
                                    )
                                }
                            ),
                )
            }
            item {
                WorkspaceOrganizerAddPage(
                    progress = progress,
                    organizerChromeAlpha = organizerChromeAlpha,
                    onAddClick = onNavigateToSpaceCreator,
                )
            }
        }
    }
}

/** Handles reordering interaction and visual effects for a workspace page item. */
@Composable
fun LazyGridItemScope.reorderableItem(
    state: DragAndDropWorkspaceState,
    gridState: LazyGridState,
    page: WorkspacePage,
    originalPages: List<WorkspacePage>,
    onDragStart: () -> Unit,
    onDragEnd: (Int) -> Unit,
): Modifier {
    val currentPages by rememberUpdatedState(originalPages)
    val isDragging = state.draggedItemPageId == page.pageId
    val scale by animateFloatAsState(if (isDragging) 1.1f else 1f, label = "dragScale")

    val animatedOffset by
        animateOffsetAsState(
            targetValue = if (isDragging) state.dragOffset else Offset.Zero,
            animationSpec = organizerSpringSpec(),
            label = "dragOffset",
        )

    return Modifier.then(
            if (isDragging) {
                Modifier.zIndex(1f)
            } else {
                Modifier.animateItem(
                        fadeInSpec = null,
                        fadeOutSpec = null,
                        placementSpec = organizerSpringSpec(),
                    )
                    .zIndex(0f)
            }
        )
        .graphicsLayer {
            this.scaleX = scale
            this.scaleY = scale
            val currentOffset = if (isDragging) state.dragOffset else animatedOffset
            translationX = currentOffset.x
            translationY = currentOffset.y
        }
        .pointerInput(page.pageId, state) {
            val handleDragStart: (Offset) -> Unit = {
                onDragStart()
                state.onDragStart(page.pageId, currentPages)
            }
            val handleDragEnd: () -> Unit = { state.onDragEnd(onDragEnd) }
            val handleDragCancel: () -> Unit = { state.onDragCancel() }
            val handleDrag: (PointerInputChange, Offset) -> Unit = { change, dragAmount ->
                if (state.draggedItemPageId == page.pageId) {
                    change.consume()
                    state.onDrag(dragAmount)
                    state.reorderItemForDrag(gridState, currentPages)
                }
            }
            if (Flags.enableCursorDrivenWorkflows()) {
                detectDragGesturesByPointerType(
                    onDragStart = { offset, _ -> handleDragStart(offset) },
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    onDrag = handleDrag,
                )
            } else {
                detectDragGesturesAfterLongPress(
                    onDragStart = handleDragStart,
                    onDragEnd = handleDragEnd,
                    onDragCancel = handleDragCancel,
                    onDrag = { change, dragAmount -> handleDrag(change, dragAmount) },
                )
            }
        }
}

/** Consolidates layout and visual styling for a workspace page container. */
private fun Modifier.workspacePageContainer(
    backgroundColor: Color = WorkspaceOrganizerDimens.workspacePageBackgroundColor,
    organizerChromeAlpha: () -> Float = { 1f },
) =
    this.width(WorkspaceOrganizerDimens.workspacePageWidth)
        .height(WorkspaceOrganizerDimens.workspacePageHeight)
        .background(
            color = backgroundColor.copy(alpha = backgroundColor.alpha * organizerChromeAlpha()),
            shape = RoundedCornerShape(size = WorkspaceOrganizerDimens.workspaceCornerSize),
        )

// Custom Modifier extension for selection border with gap
private fun Modifier.selectionBorder(
    isSelected: Boolean,
    borderColor: Color,
    borderWidth: Dp,
    gap: Dp,
    cornerRadius: Dp,
    organizerChromeAlpha: () -> Float = { 1f },
): Modifier =
    if (isSelected) {
        this.drawBehind {
            val borderAndGapPx = (borderWidth + gap).toPx()
            val outerCornerRadiusPx = (cornerRadius + borderWidth + gap).toPx()

            drawRoundRect(
                color = borderColor.copy(alpha = borderColor.alpha * organizerChromeAlpha()),
                topLeft = Offset(-borderAndGapPx, -borderAndGapPx),
                size = Size(size.width + borderAndGapPx * 2, size.height + borderAndGapPx * 2),
                style = Stroke(width = borderWidth.toPx()),
                cornerRadius = CornerRadius(outerCornerRadiusPx),
            )
        }
    } else {
        this
    }

/** Renders an individual workspace page preview item within the organizer grid. */
@Composable
private fun WorkspaceOrganizerPage(
    page: WorkspacePage,
    isSelected: Boolean,
    isSelectable: Boolean,
    onLoadPreview: () -> Unit,
    onClick: () -> Unit,
    organizerChromeAlpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    LaunchedEffect(page.pageId) { onLoadPreview() }

    Box(
        modifier =
            modifier
                .workspacePageContainer(
                    backgroundColor =
                        if (isSelectable) {
                            WorkspaceOrganizerDimens.workspacePageBackgroundColor
                        } else {
                            Color.Transparent
                        },
                    organizerChromeAlpha = organizerChromeAlpha,
                )
                .then(
                    if (!isSelectable) {
                        Modifier.border(
                            width = 1.dp,
                            color =
                                WorkspaceOrganizerDimens.workspacePageBackgroundColor.copy(
                                    alpha =
                                        WorkspaceOrganizerDimens.workspacePageBackgroundColor
                                            .alpha * organizerChromeAlpha()
                                ),
                            shape = RoundedCornerShape(WorkspaceOrganizerDimens.workspaceCornerSize),
                        )
                    } else {
                        Modifier
                    }
                )
                .selectionBorder(
                    isSelected = isSelected && isSelectable,
                    borderColor = colorResource(R.color.materialColorTertiaryFixed),
                    borderWidth = 3.dp,
                    gap = 2.dp,
                    cornerRadius = WorkspaceOrganizerDimens.workspaceCornerSize,
                    organizerChromeAlpha = organizerChromeAlpha,
                )
                .then(
                    if (isSelectable) {
                        Modifier.clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = onClick,
                        )
                    } else {
                        Modifier
                    }
                )
    ) {
        if (page.renderNode?.hasDisplayList() == true) {
            Canvas(
                modifier =
                    Modifier.fillMaxSize()
                        .clip(RoundedCornerShape(WorkspaceOrganizerDimens.workspaceCornerSize))
            ) {
                drawIntoCanvas { canvas ->
                    page.renderNode.apply {
                        if (width > 0 && height > 0) {
                            setPivotX(0f)
                            setPivotY(0f)
                            setScaleX(size.width / width.toFloat())
                            setScaleY(size.height / height.toFloat())
                            canvas.nativeCanvas.drawRenderNode(this)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceOrganizerAddPage(
    progress: () -> Float,
    organizerChromeAlpha: () -> Float,
    onAddClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.graphicsLayer {
                    val currentProgress = progress()
                    alpha = currentProgress
                }
                .workspacePageContainer(
                    backgroundColor = WorkspaceOrganizerDimens.workspaceAddPageBackgroundColor,
                    organizerChromeAlpha = organizerChromeAlpha,
                )
                .clickable { onAddClick() },
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_workspace_organizer_add_page_icon),
            contentDescription = "Create screen",
            tint = Color.White,
            modifier = Modifier.size(WorkspaceOrganizerDimens.workspaceAddButtonSize),
        )
    }
}

@Composable
private fun FloatingMenu(
    pages: List<WorkspacePage>,
    selectedPageId: Int,
    onMoveSelectedWorkspacePage: (Int) -> Unit,
    onRemoveSelectedWorkspacePage: () -> Unit,
) {
    val selectedPageIndex = pages.indexOfFirst { it.pageId == selectedPageId }

    val showArrows = selectedPageIndex != -1
    val isSecondPage = selectedPageIndex == 1
    val isLastPage = selectedPageIndex == pages.lastIndex

    Row(
        modifier =
            Modifier.wrapContentWidth()
                .height(WorkspaceOrganizerDimens.floatingMenuHeight)
                .background(
                    color = colorResource(R.color.materialColorOnTertiaryFixedVariant),
                    shape =
                        RoundedCornerShape(
                            size = WorkspaceOrganizerDimens.IconButtonIconContainerRadius
                        ),
                )
                .padding(WorkspaceOrganizerDimens.floatingMenuPadding),
        horizontalArrangement = spacedBy(WorkspaceOrganizerDimens.SpaceExtraSmallNone),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showArrows) {
            NavigationArrows(
                isFirstPage = isSecondPage,
                isLastPage = isLastPage,
                onPrevClick = { onMoveSelectedWorkspacePage(-1) },
                onNextClick = { onMoveSelectedWorkspacePage(1) },
            )
        }
        DeleteWorkspace(onDeleteClick = onRemoveSelectedWorkspacePage)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeleteWorkspace(onDeleteClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.width(96.dp)
                .height(40.dp)
                .background(
                    color = colorResource(R.color.materialColorTertiaryFixedDim),
                    shape = RoundedCornerShape(100.dp),
                )
                .clip(RoundedCornerShape(100.dp))
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onDeleteClick,
                ),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_workspace_organizer_delete_icon),
                contentDescription = null,
                tint = colorResource(R.color.materialColorOnTertiaryFixedVariant),
                modifier = Modifier.size(WorkspaceOrganizerDimens.floatingMenuIconSize),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Delete",
                color = colorResource(R.color.materialColorOnTertiaryFixedVariant),
                style = MaterialTheme.typography.titleSmallEmphasized,
            )
        }
    }
}

@Composable
private fun NavigationArrows(
    isFirstPage: Boolean,
    isLastPage: Boolean,
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
) {

    if (isFirstPage && isLastPage) {
        return
    }
    val tint = colorResource(R.color.materialColorOnTertiaryFixedVariant)
    val iconBackground = colorResource(R.color.materialColorTertiaryFixedDim)

    if (isFirstPage) {
        SingleArrowButton(
            iconRes = R.drawable.ic_workspace_organizer_end_arrow,
            contentDescription = "Next workspace",
            onClick = onNextClick,
            tint = tint,
            background = iconBackground,
        )
    } else if (isLastPage) {
        SingleArrowButton(
            iconRes = R.drawable.ic_workspace_organizer_start_arrow,
            contentDescription = "Previous workspace",
            onClick = onPrevClick,
            tint = tint,
            background = iconBackground,
        )
    } else {
        DoubleArrowButtons(
            onPrevClick = onPrevClick,
            onNextClick = onNextClick,
            tint = tint,
            background = iconBackground,
        )
    }
}

@Composable
private fun SingleArrowButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    tint: Color,
    background: Color,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.width(96.dp)
                .height(40.dp)
                .background(color = background, shape = RoundedCornerShape(100.dp))
                .clip(RoundedCornerShape(100.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(WorkspaceOrganizerDimens.floatingMenuIconSize),
        )
    }
}

@Composable
private fun DoubleArrowButtons(
    onPrevClick: () -> Unit,
    onNextClick: () -> Unit,
    tint: Color,
    background: Color,
) {
    val leftShape =
        RoundedCornerShape(topStart = 24.dp, topEnd = 8.dp, bottomStart = 24.dp, bottomEnd = 8.dp)
    val rightShape =
        RoundedCornerShape(topStart = 8.dp, topEnd = 24.dp, bottomStart = 8.dp, bottomEnd = 24.dp)
    Row(
        Modifier.wrapContentSize().padding(all = 0.dp),
        horizontalArrangement =
            spacedBy(WorkspaceOrganizerDimens.navigationArrowsSpacing, Alignment.Start),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.width(46.dp)
                    .height(40.dp)
                    .background(color = background, shape = leftShape)
                    .clip(leftShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onPrevClick,
                    ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_workspace_organizer_start_arrow),
                contentDescription = "Previous workspace",
                tint = tint,
                modifier = Modifier.size(WorkspaceOrganizerDimens.floatingMenuIconSize),
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.width(46.dp)
                    .height(40.dp)
                    .background(color = background, shape = rightShape)
                    .clip(rightShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onNextClick,
                    ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_workspace_organizer_end_arrow),
                contentDescription = "Next workspace",
                tint = tint,
                modifier = Modifier.size(WorkspaceOrganizerDimens.floatingMenuIconSize),
            )
        }
    }
}

object WorkspaceOrganizerDimens {
    val workspaceCornerSize = 24.dp
    val IconButtonIconContainerRadius: Dp = 360.dp
    val SpaceExtraSmallNone: Dp = 12.dp
    val contentHorizontalPadding = 28.dp
    val contentVerticalPadding = 24.dp
    val workspacePageHeight = 278.dp
    val workspacePageWidth = 170.dp
    val workspacePageBackgroundColor = Color.White.copy(alpha = 0.24f)
    val workspaceAddPageBackgroundColor = Color.White.copy(alpha = 0.10f)
    val workspaceOrganizerSpacing = 16.dp
    val workspaceAddButtonSize = 24.dp
    val floatingMenuIconSize = 24.dp
    val floatingMenuHeight = 64.dp
    val floatingMenuPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 8.dp)
    val navigationArrowsSpacing = 4.dp
}

/**
 * Custom layout modifier to calculate and apply spatial coordinates mapping for the transition.
 * Interpolates size scale, translation offsets, and alpha curves between horizontal carousel
 * layouts (start) and vertical grid slots (end) without triggering recompositions.
 */
fun Modifier.carouselToGridTransition(
    index: Int,
    focusedPageIndex: () -> Int,
    progress: () -> Float,
    containerSizePx: Size,
    topPaddingPx: Float,
    layoutMetrics: LayoutMetrics,
): Modifier {
    return this.graphicsLayer {
        val currentProgress = progress()
        val currentFocusedPageIndex = focusedPageIndex()

        val screenWidth = containerSizePx.width
        val screenHeight = containerSizePx.height
        val topPadding = topPaddingPx + layoutMetrics.contentVerticalPadding

        // 1. Grid coordinates computation
        // The columns are fixed to 2. Determine column/row based on the items index.
        val col = index % 2
        val row = index / 2

        val gridWidth = screenWidth - layoutMetrics.contentHorizontalPadding * 2
        val columnWidth = (gridWidth - layoutMetrics.spacing) / 2

        // Grid target top-left position
        val slotLeftX =
            layoutMetrics.contentHorizontalPadding + col * (columnWidth + layoutMetrics.spacing)
        val slotTopY = topPadding + row * (layoutMetrics.pageHeight + layoutMetrics.spacing)

        // Grid target center position (where the card should anchor when fully transitioned)
        val slotCenterX = slotLeftX + layoutMetrics.pageWidth / 2
        val slotCenterY = slotTopY + layoutMetrics.pageHeight / 2

        // 2. Carousel coordinates computation
        // At progress = 0, the pages are arranged side-by-side in a horizontal carousel layout.
        // We align the current focused page at the screen center, offset other pages horizontally.
        val screenCenterX = screenWidth / 2
        val screenCenterY = screenHeight / 2

        val carouselCenterX = screenCenterX + (index - currentFocusedPageIndex) * screenWidth
        val carouselCenterY = screenCenterY

        // 3. Size scale calculation
        // Pages zoom out from matching the full screen dimensions to grid cell dimensions.
        val targetScaleX = lerp(screenWidth / layoutMetrics.pageWidth, 1f, currentProgress)
        val targetScaleY = lerp(screenHeight / layoutMetrics.pageHeight, 1f, currentProgress)

        // 4. Position translation interpolation
        // Linear interpolation of page centers between carousel mode (0f) and grid mode (1f).
        val targetCenterX = lerp(carouselCenterX, slotCenterX, currentProgress)
        val targetCenterY = lerp(carouselCenterY, slotCenterY, currentProgress)

        // Convert the target center coordinates to layout translation offsets relative to the grid
        // slot.
        val translationX = targetCenterX - slotCenterX
        val translationY = targetCenterY - slotCenterY

        // 5. Alpha curve calculations
        // The selected page remains opaque throughout the entry animation.
        // Non-selected pages fade in 0% to 100% linearly over the entire transition duration
        val alpha = if (index == currentFocusedPageIndex) 1f else currentProgress

        this.scaleX = targetScaleX
        this.scaleY = targetScaleY
        this.translationX = translationX
        this.translationY = translationY
        this.alpha = alpha
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float {
    return start + fraction * (stop - start)
}

/** Pre-calculated pixel dimensions used to optimize transition modifier rendering. */
data class LayoutMetrics(
    val pageWidth: Float,
    val pageHeight: Float,
    val contentHorizontalPadding: Float,
    val contentVerticalPadding: Float,
    val spacing: Float,
)

// Private transition constants
private const val ORGANIZER_SPRING_DAMPING = 0.8f
private const val ORGANIZER_SPRING_STIFFNESS = 800f

private fun <T> organizerSpringSpec(): SpringSpec<T> =
    spring(dampingRatio = ORGANIZER_SPRING_DAMPING, stiffness = ORGANIZER_SPRING_STIFFNESS)

private const val MIN_SCALE = 0.95f
private const val SCALE_RANGE = 0.05f
private const val ORGANIZER_CHROME_FADE_START_PROGRESS = 0.70f
private const val ORGANIZER_CHROME_FADE_DURATION = 0.30f
