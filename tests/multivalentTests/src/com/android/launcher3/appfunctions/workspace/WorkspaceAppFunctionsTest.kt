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

import android.content.Context
import androidx.appfunctions.AppFunctionContext
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.appfunctions.debug.AppFunctionLogbook
import com.android.launcher3.appfunctions.workspace.WorkspaceAppFunctions.Proof
import com.android.launcher3.workspacefunctions.testing.FakeWorkspaceTransactionFactory
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock

@RunWith(AndroidJUnit4::class)
class WorkspaceAppFunctionsTest {
    private val fakeWorkspaceRepository = FakeWorkspaceRepository()
    private val fakeTransactionFactory = FakeWorkspaceTransactionFactory()
    private val mockLogbook = mock<AppFunctionLogbook>()
    private val workspaceAppFunctions =
        WorkspaceAppFunctions(fakeWorkspaceRepository, fakeTransactionFactory, mockLogbook)
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun getCurrentWorkspace_returnsWorkspaceSpec(): Unit = runBlocking {
        val workspaceResponse =
            workspaceAppFunctions.getCurrentWorkspace(FakeAppFunctionContext(context))
        assertThat(workspaceResponse.workspace).isEqualTo(fakeWorkspaceRepository.getWorkspace())
        assertThat(workspaceResponse.proof).isEqualTo(Proof.GET_CURRENT_WORKSPACE_PROOF)
    }

    @Test
    fun removeItem_byCoordinates_returnsWorkspaceResponse(): Unit = runBlocking {
        val target =
            RemoveItemParamsSpec(
                item =
                    ItemSelectorSpec(
                        label = null,
                        screenIndex = 0,
                        x = 1,
                        y = 2,
                        hotseatRank = null,
                        packageName = null,
                        className = null,
                    )
            )
        val response =
            workspaceAppFunctions.removeItem(
                FakeAppFunctionContext(context),
                target,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.REMOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastRemoveItemParams).isEqualTo(target)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun removeItem_byLabel_returnsWorkspaceResponse(): Unit = runBlocking {
        val target =
            RemoveItemParamsSpec(
                item =
                    ItemSelectorSpec(
                        label = "App Name",
                        screenIndex = null,
                        x = null,
                        y = null,
                        hotseatRank = null,
                        packageName = null,
                        className = null,
                    )
            )
        val response =
            workspaceAppFunctions.removeItem(
                FakeAppFunctionContext(context),
                target,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.REMOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastRemoveItemParams).isEqualTo(target)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun removeItem_byPackageAndClass_returnsWorkspaceResponse(): Unit = runBlocking {
        val target =
            RemoveItemParamsSpec(
                item =
                    ItemSelectorSpec(
                        label = null,
                        screenIndex = null,
                        x = null,
                        y = null,
                        hotseatRank = null,
                        packageName = "com.example.app",
                        className = "com.example.app.MainActivity",
                    )
            )
        val response =
            workspaceAppFunctions.removeItem(
                FakeAppFunctionContext(context),
                target,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.REMOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastRemoveItemParams).isEqualTo(target)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun removeItem_byHotseatRank_returnsWorkspaceResponse(): Unit = runBlocking {
        val target =
            RemoveItemParamsSpec(
                item =
                    ItemSelectorSpec(
                        label = null,
                        screenIndex = null,
                        x = null,
                        y = null,
                        hotseatRank = 4,
                        packageName = null,
                        className = null,
                    )
            )
        val response =
            workspaceAppFunctions.removeItem(
                FakeAppFunctionContext(context),
                target,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.REMOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastRemoveItemParams).isEqualTo(target)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun moveItem_byCoordinatesToCoordinates_returnsWorkspaceUpdateResult(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source =
                    ItemSelectorSpec(
                        label = null,
                        screenIndex = 0,
                        x = 1,
                        y = 2,
                        hotseatRank = null,
                        packageName = null,
                        className = null,
                    ),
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
        val response =
            workspaceAppFunctions.moveItem(
                FakeAppFunctionContext(context),
                params,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.MOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastMoveItemParams).isEqualTo(params)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun moveItem_byLabelToHotseat_returnsWorkspaceUpdateResult(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source =
                    ItemSelectorSpec(
                        label = "App Name",
                        screenIndex = null,
                        x = null,
                        y = null,
                        hotseatRank = null,
                        packageName = null,
                        className = null,
                    ),
                destination =
                    LocationSelectorSpec(
                        screenIndex = null,
                        x = null,
                        y = null,
                        rank = 2,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )
        val response =
            workspaceAppFunctions.moveItem(
                FakeAppFunctionContext(context),
                params,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.MOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastMoveItemParams).isEqualTo(params)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun moveItem_byPackageAndClassToFirstAvailable_returnsWorkspaceUpdateResult(): Unit =
        runBlocking {
            val params =
                MoveItemParamsSpec(
                    source =
                        ItemSelectorSpec(
                            label = null,
                            screenIndex = null,
                            x = null,
                            y = null,
                            hotseatRank = null,
                            packageName = "com.example.app",
                            className = "com.example.app.MainActivity",
                        ),
                    destination =
                        LocationSelectorSpec(
                            screenIndex = null,
                            x = null,
                            y = null,
                            rank = null,
                            firstAvailableScreenIndex = 0,
                            searchFrom = "FROM_TOP_LEFT",
                        ),
                )
            val response =
                workspaceAppFunctions.moveItem(
                    FakeAppFunctionContext(context),
                    params,
                    Proof.GET_CURRENT_WORKSPACE_PROOF,
                )

            assertThat(response.success).isTrue()
            assertThat(response.proof).isEqualTo(Proof.MOVE_ITEM_PROOF)
            assertThat(fakeTransactionFactory.lastMoveItemParams).isEqualTo(params)
            assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
        }

    @Test
    fun moveItem_byHotseatRankToCoordinates_returnsWorkspaceUpdateResult(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source =
                    ItemSelectorSpec(
                        label = null,
                        screenIndex = null,
                        x = null,
                        y = null,
                        hotseatRank = 4,
                        packageName = null,
                        className = null,
                    ),
                destination =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 2,
                        y = 0, // (2, 0) is empty in our FakeWorkspaceRepository
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )
        val response =
            workspaceAppFunctions.moveItem(
                FakeAppFunctionContext(context),
                params,
                Proof.GET_CURRENT_WORKSPACE_PROOF,
            )

        assertThat(response.success).isTrue()
        assertThat(response.proof).isEqualTo(Proof.MOVE_ITEM_PROOF)
        assertThat(fakeTransactionFactory.lastMoveItemParams).isEqualTo(params)
        assertThat(fakeTransactionFactory.lastCreatedTransaction?.executeCalled).isTrue()
    }

    @Test
    fun moveItem_invalidProof_returnsError(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source =
                    ItemSelectorSpec(
                        label = "App",
                        screenIndex = null,
                        x = null,
                        y = null,
                        hotseatRank = null,
                        packageName = null,
                        className = null,
                    ),
                destination =
                    LocationSelectorSpec(
                        screenIndex = 0,
                        x = 0,
                        y = 0,
                        rank = null,
                        firstAvailableScreenIndex = null,
                        searchFrom = null,
                    ),
            )
        val response =
            workspaceAppFunctions.moveItem(FakeAppFunctionContext(context), params, Proof.NO_PROOF)

        assertThat(response.success).isFalse()
        assertThat(response.errorCode?.code).isEqualTo(ErrorCode.INVALID_PARAMETERS)
    }

    private class FakeWorkspaceRepository : WorkspaceRepository {
        override suspend fun getWorkspace(): WorkspaceSpec {
            return WorkspaceSpec(
                screens =
                    listOf(
                        WorkspaceScreenSpec(
                            items =
                                listOf(
                                    // Match by label
                                    WorkspaceItemSpec(x = 0, y = 0, label = "App Name"),
                                    // Match by package/class
                                    WorkspaceItemSpec(
                                        x = 0,
                                        y = 1,
                                        packageName = "com.example.app",
                                        className = "com.example.app.MainActivity",
                                    ),
                                    // Item at (1, 2)
                                    WorkspaceItemSpec(x = 1, y = 2),
                                )
                        )
                    ),
                hotseat =
                    HotseatSpec(
                        listOf(
                            HotseatItemSpec(packageName = null, items = null, title = null),
                            HotseatItemSpec(packageName = null, items = null, title = null),
                            HotseatItemSpec(packageName = null, items = null, title = null),
                            HotseatItemSpec(packageName = null, items = null, title = null),
                            HotseatItemSpec(packageName = "com.hotseat.app", className = "cls"),
                        )
                    ),
                rows = 5,
                columns = 5,
            )
        }

        override suspend fun getInstalledApps(orderByUsageStats: Boolean): List<UnplacedAppSpec> {
            return emptyList()
        }

        override suspend fun getInstalledWidgets(
            orderByUsageStats: Boolean
        ): List<UnplacedWidgetSpec> {
            return emptyList()
        }
    }

    private class FakeAppFunctionContext(override val context: Context) : AppFunctionContext
}
