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

package com.android.launcher3.appfunctions.workspace.validators

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.launcher3.appfunctions.workspace.ErrorCode
import com.android.launcher3.appfunctions.workspace.HotseatItemSpec
import com.android.launcher3.appfunctions.workspace.HotseatSpec
import com.android.launcher3.appfunctions.workspace.ItemSelectorSpec
import com.android.launcher3.appfunctions.workspace.LocationSelectorSpec
import com.android.launcher3.appfunctions.workspace.MoveItemParamsSpec
import com.android.launcher3.appfunctions.workspace.WorkspaceItemSpec
import com.android.launcher3.appfunctions.workspace.WorkspaceScreenSpec
import com.android.launcher3.appfunctions.workspace.WorkspaceSpec
import com.android.launcher3.workspacefunctions.testing.FakeWorkspaceRepository
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MoveItemValidatorTest {

    private val fakeRepository =
        FakeWorkspaceRepository().apply {
            workspace =
                WorkspaceSpec(
                    screens =
                        listOf(
                            WorkspaceScreenSpec(
                                items = listOf(WorkspaceItemSpec(x = 0, y = 0, label = "Gmail"))
                            ),
                            WorkspaceScreenSpec(items = emptyList()),
                        ),
                    hotseat = HotseatSpec(items = listOf(HotseatItemSpec())),
                    rows = null,
                    columns = null,
                )
        }

    @Test
    fun validate_validMove_returnsValid(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source = createItemSelector(label = "Gmail"),
                destination = createLocationSelector(screenIndex = 1, x = 0, y = 0),
            )
        val validator = MoveItemValidator(params, fakeRepository)

        val result = validator.validate()

        assertThat(result).isInstanceOf(ValidationResult.Valid::class.java)
    }

    @Test
    fun validate_invalidSource_returnsInvalid(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source = createItemSelector(), // empty is invalid
                destination = createLocationSelector(screenIndex = 1, x = 0, y = 0),
            )
        val validator = MoveItemValidator(params, fakeRepository)

        val result = validator.validate()

        assertThat(result).isInstanceOf(ValidationResult.Invalid::class.java)
        val invalidResult = result as ValidationResult.Invalid
        assertThat(invalidResult.errorCode?.code).isEqualTo(ErrorCode.INVALID_PARAMETERS)
    }

    @Test
    fun validate_invalidDestination_returnsInvalid(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source = createItemSelector(label = "Gmail"),
                destination = createLocationSelector(screenIndex = 1, x = 0), // missing y
            )
        val validator = MoveItemValidator(params, fakeRepository)

        val result = validator.validate()

        assertThat(result).isInstanceOf(ValidationResult.Invalid::class.java)
        val invalidResult = result as ValidationResult.Invalid
        assertThat(invalidResult.errorCode?.code).isEqualTo(ErrorCode.INVALID_PARAMETERS)
    }

    @Test
    fun validate_itemNotFound_returnsInvalid(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source = createItemSelector(label = "NonExistentApp"),
                destination = createLocationSelector(screenIndex = 1, x = 0, y = 0),
            )
        val validator = MoveItemValidator(params, fakeRepository)

        val result = validator.validate()

        assertThat(result).isInstanceOf(ValidationResult.Invalid::class.java)
        val invalidResult = result as ValidationResult.Invalid
        assertThat(invalidResult.errorCode?.code).isEqualTo(ErrorCode.ITEM_NOT_FOUND)
    }

    @Test
    fun validate_moveToSelf_returnsValid(): Unit = runBlocking {
        val params =
            MoveItemParamsSpec(
                source = createItemSelector(screenIndex = 0, x = 0, y = 0),
                destination = createLocationSelector(screenIndex = 0, x = 0, y = 0),
            )
        val validator = MoveItemValidator(params, fakeRepository)

        val result = validator.validate()

        assertThat(result).isInstanceOf(ValidationResult.Valid::class.java)
    }

    private fun createItemSelector(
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

    private fun createLocationSelector(
        screenIndex: Int? = null,
        x: Int? = null,
        y: Int? = null,
        rank: Int? = null,
        firstAvailableScreenIndex: Int? = null,
        searchFrom: String? = null,
    ) =
        LocationSelectorSpec(
            screenIndex = screenIndex,
            x = x,
            y = y,
            rank = rank,
            firstAvailableScreenIndex = firstAvailableScreenIndex,
            searchFrom = searchFrom,
        )
}
