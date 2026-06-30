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

package com.android.launcher3.organizer.dagger

import com.android.launcher3.organizer.generator.DefaultTopicProvider
import com.android.launcher3.organizer.generator.HeuristicScreenPlacer
import com.android.launcher3.organizer.generator.ItemInfoClassifier
import com.android.launcher3.organizer.generator.PackageManagerItemInfoClassifier
import com.android.launcher3.organizer.generator.Placer
import com.android.launcher3.organizer.generator.PresetTemplateGenerator
import com.android.launcher3.organizer.generator.TemplateGenerator
import com.android.launcher3.organizer.generator.TopicProvider
import com.android.launcher3.organizer.generator.CreationSession
import com.android.launcher3.organizer.generator.FolderCreationSession
import com.android.launcher3.organizer.generator.ScreenCreationSession
import com.android.launcher3.organizer.generator.FolderSession
import com.android.launcher3.organizer.generator.ScreenSession
import dagger.Binds
import dagger.Module
import dagger.Provides

@Module
abstract class GeneratorModule {

    @Binds
    @LauncherGenerator
    @OrganizerScope
    abstract fun bindLauncherTopicProvider(impl: DefaultTopicProvider): TopicProvider

    @Binds
    @LauncherGenerator
    @OrganizerScope
    abstract fun bindLauncherTemplateGenerator(
        impl: PresetTemplateGenerator
    ): TemplateGenerator

    @Binds
    @LauncherGenerator
    @OrganizerScope
    abstract fun bindLauncherPlacer(impl: HeuristicScreenPlacer): Placer

    @Binds
    @ScreenSession
    @OrganizerScope
    abstract fun bindScreenCreationSession(impl: ScreenCreationSession): CreationSession

    @Binds
    @FolderSession
    @OrganizerScope
    abstract fun bindFolderCreationSession(impl: FolderCreationSession): CreationSession

    companion object {
        @Provides
        @LauncherGenerator
        @OrganizerScope
        fun provideLauncherClassifier(
            packageManagerItemInfoClassifier: PackageManagerItemInfoClassifier,
        ): ItemInfoClassifier {
            return packageManagerItemInfoClassifier
        }
    }
}
