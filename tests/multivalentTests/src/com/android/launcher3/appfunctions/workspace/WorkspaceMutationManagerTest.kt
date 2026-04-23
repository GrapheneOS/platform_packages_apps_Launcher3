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

package com.android.launcher3.appfunctions.workspace

import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.appfunctions.debug.AppFunctionLogbook
import com.android.launcher3.appfunctions.workspace.WorkspaceAppFunctions.Proof
import com.android.launcher3.workspacefunctions.testing.FakeWorkspaceRepository
import com.android.launcher3.workspacefunctions.testing.FakeWorkspaceTransactionFactory
import com.google.common.truth.Truth.assertThat
import java.util.concurrent.CompletableFuture
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class WorkspaceMutationManagerTest {

    private val fakeRepository = FakeWorkspaceRepository()
    private val fakeTransactionFactory = FakeWorkspaceTransactionFactory()
    private val fakeLogbook = mock<AppFunctionLogbook>()
    private val mockWorkspaceReloader = mock<WorkspaceReloader>()
    private val mutationManager =
        WorkspaceMutationManager(
            fakeRepository,
            fakeTransactionFactory,
            fakeLogbook,
            mockWorkspaceReloader,
        )

    @Test
    fun removeItem_validRequest_callsTransactionAndReturnsSuccess(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens =
                    listOf(WorkspaceScreenSpec(items = listOf(WorkspaceItemSpec(x = 1, y = 1)))),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val params = RemoveItemParamsSpec(item = createSelector(screenIndex = 0, x = 1, y = 1))
        val result = mutationManager.removeItem(params)

        assertThat(result.success).isTrue()
        assertThat(result.message).isEqualTo("Item removed")
        assertThat(result.proof).isEqualTo(Proof.REMOVE_ITEM_PROOF)

        assertThat(fakeTransactionFactory.lastRemoveItemParams).isEqualTo(params)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun removeItem_awaitsReloadIfActive(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens =
                    listOf(WorkspaceScreenSpec(items = listOf(WorkspaceItemSpec(x = 1, y = 1)))),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val params = RemoveItemParamsSpec(item = createSelector(screenIndex = 0, x = 1, y = 1))

        val fakeReloader = FakeWorkspaceReloader()
        val testMutationManager =
            WorkspaceMutationManager(
                fakeRepository,
                fakeTransactionFactory,
                fakeLogbook,
                fakeReloader,
            )

        var mutationCompleted = false
        val job = launch {
            testMutationManager.removeItem(params)
            mutationCompleted = true
        }

        yield()
        assertThat(fakeReloader.reloadCalled).isTrue()
        assertThat(mutationCompleted).isFalse()

        fakeReloader.proceedReload.complete(Unit)
        job.join()
        assertThat(mutationCompleted).isTrue()
    }

    @Test
    fun removeItem_invalidSelector_throwsException(): Unit = runBlocking {
        val params = RemoveItemParamsSpec(item = createSelector())

        val exception =
            assertThrows(AppFunctionInvalidArgumentException::class.java) {
                runBlocking { mutationManager.removeItem(params) }
            }
        assertThat(exception.errorMessage).isEqualTo("[INVALID_PARAMETERS] Invalid item selector")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    @Test
    fun removeItem_itemNotFound_throwsException(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens = listOf(WorkspaceScreenSpec(items = emptyList())),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val params = RemoveItemParamsSpec(item = createSelector(label = "NonExistent"))

        val exception =
            assertThrows(AppFunctionElementNotFoundException::class.java) {
                runBlocking { mutationManager.removeItem(params) }
            }
        assertThat(exception.errorMessage).isEqualTo("[ITEM_NOT_FOUND] Item not found")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    @Test
    fun moveItem_validRequest_callsTransactionAndReturnsSuccess(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens =
                    listOf(WorkspaceScreenSpec(items = listOf(WorkspaceItemSpec(x = 1, y = 1)))),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val params =
            MoveItemParamsSpec(
                source = createSelector(screenIndex = 0, x = 1, y = 1),
                destination =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 2,
                        y = 2,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )
        val result = mutationManager.moveItem(params)

        assertThat(result.success).isTrue()
        assertThat(result.message).isEqualTo("Item moved")
        assertThat(result.proof).isEqualTo(Proof.MOVE_ITEM_PROOF)

        assertThat(fakeTransactionFactory.lastMoveItemParams).isEqualTo(params)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun moveItem_invalidSource_throwsException(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source = createSelector(),
                destination =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 2,
                        y = 2,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )

        val exception =
            assertThrows(AppFunctionInvalidArgumentException::class.java) {
                runBlocking { mutationManager.moveItem(params) }
            }
        assertThat(exception.errorMessage).isEqualTo("[INVALID_PARAMETERS] Invalid item selector")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    @Test
    fun moveItem_invalidDestination_returnsFailureWithInvalidParameters(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens =
                    listOf(
                        WorkspaceScreenSpec(
                            items = listOf(WorkspaceItemSpec(label = "App", x = 1, y = 1))
                        )
                    ),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val params =
            MoveItemParamsSpec(
                source = createSelector(label = "App"),
                destination =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 2,
                        y = null,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )

        val exception =
            assertThrows(AppFunctionInvalidArgumentException::class.java) {
                runBlocking { mutationManager.moveItem(params) }
            }
        assertThat(exception.errorMessage)
            .isEqualTo("[INVALID_PARAMETERS] Invalid location selector")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    @Test
    fun moveItem_itemNotFound_throwsException(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens = listOf(WorkspaceScreenSpec(items = emptyList())),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val params =
            MoveItemParamsSpec(
                source = createSelector(label = "NonExistent"),
                destination =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 2,
                        y = 2,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )

        val exception =
            assertThrows(AppFunctionElementNotFoundException::class.java) {
                runBlocking { mutationManager.moveItem(params) }
            }
        assertThat(exception.errorMessage).isEqualTo("[ITEM_NOT_FOUND] Source item not found")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    @Test
    fun removeScreen_validRequest_returnsSuccess(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens = listOf(WorkspaceScreenSpec(items = emptyList())),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val result = mutationManager.removeScreen(0)

        assertThat(result.success).isTrue()
        assertThat(result.message).isEqualTo("Screen removed")
        assertThat(result.proof).isEqualTo(Proof.REMOVE_SCREEN_PROOF)

        assertThat(fakeTransactionFactory.lastRemoveScreenIndex).isEqualTo(0)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun removeScreen_invalidScreenIndex_throwsException(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens = listOf(WorkspaceScreenSpec(items = emptyList())),
                hotseat = HotseatSpec(emptyList()),
                rows = null,
                columns = null,
            )

        val exception =
            assertThrows(AppFunctionElementNotFoundException::class.java) {
                runBlocking { mutationManager.removeScreen(2) }
            }
        assertThat(exception.errorMessage)
            .isEqualTo("[SCREEN_NOT_FOUND] Screen index out of bounds")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    @Test
    fun addItem_validRequest_callsTransactionAndReturnsSuccess(): Unit = runBlocking {
        fakeRepository.workspace =
            WorkspaceSpec(
                screens = listOf(WorkspaceScreenSpec(items = emptyList())),
                hotseat = HotseatSpec(emptyList()),
                rows = 5,
                columns = 5,
            )
        fakeRepository.installedApps =
            listOf(
                UnplacedAppSpec(
                    packageName = "com.new.app",
                    className = "com.new.app.MainActivity",
                    label = "NewApp",
                )
            )

        val params =
            AddItemParamsSpec(
                item = UnplacedItemSpec(appLabel = "NewApp", packageName = "com.new.app"),
                location =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 1,
                        y = 1,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )
        val result = mutationManager.addItem(params)

        assertThat(result.success).isTrue()
        assertThat(result.message).isEqualTo("Item added")
        assertThat(result.proof).isEqualTo(Proof.ADD_ITEM_PROOF)

        assertThat(fakeTransactionFactory.lastAddItemParams).isEqualTo(params)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun addItem_invalidItem_throwsException(): Unit = runBlocking {
        val params =
            AddItemParamsSpec(
                item = UnplacedItemSpec(appLabel = "", packageName = ""),
                location =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 1,
                        y = 1,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )

        val exception =
            assertThrows(AppFunctionInvalidArgumentException::class.java) {
                runBlocking { mutationManager.addItem(params) }
            }
        assertThat(exception.errorMessage).isEqualTo("[INVALID_PARAMETERS] Invalid unplaced item")
        assertThat(fakeTransactionFactory.lastCreatedTransaction).isNull()
    }

    private fun createSelector(
        label: String? = null,
        screenIndex: Int? = null,
        x: Int? = null,
        y: Int? = null,
        hotseatRank: Int? = null,
        packageName: String? = null,
        className: String? = null,
    ) =
        ItemSelectorSpec(
            label = label,
            screenIndex = screenIndex,
            x = x,
            y = y,
            hotseatRank = hotseatRank,
            packageName = packageName,
            className = className,
        )
}

class FakeWorkspaceReloader : WorkspaceReloader {
    var reloadCalled = false
    val proceedReload = CompletableFuture<Unit>()

    override suspend fun reload() {
        reloadCalled = true
        proceedReload.await()
    }
}
