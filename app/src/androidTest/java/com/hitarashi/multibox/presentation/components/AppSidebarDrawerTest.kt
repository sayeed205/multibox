package com.hitarashi.multibox.presentation.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.hitarashi.multibox.R
import com.hitarashi.multibox.data.preferences.AppExperience
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppSidebarDrawerTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun moviesSpaceEntryIsShownAndEmitsExperienceSelection() {
        val selected = mutableListOf<DrawerDestination>()
        setDrawer(
            activeExperience = AppExperience.MUSIC,
            onDestinationSelected = { selected += it }
        )

        composeRule.onNodeWithText(moviesLabel())
            .assertIsDisplayed()
            .performClick()

        composeRule.runOnIdle {
            assertThat(selected).containsExactly(DrawerDestination.Experience(AppExperience.MOVIES))
        }
    }

    @Test
    fun settingsEntryIsShownWithSpaceContext() {
        val selected = mutableListOf<DrawerDestination>()
        setDrawer(
            activeExperience = AppExperience.ANIME,
            onDestinationSelected = { selected += it }
        )

        composeRule.onNodeWithText(settingsLabel())
            .assertIsDisplayed()
            .performClick()

        composeRule.runOnIdle {
            assertThat(selected).containsExactly(DrawerDestination.Settings)
        }
    }

    @Test
    fun backClosesTheDrawerWithoutFinishingTheActivity() {
        val drawerState = setDrawer(activeExperience = AppExperience.MUSIC)
        composeRule.runOnIdle { assertThat(drawerState.isOpen).isTrue() }

        composeRule.runOnIdle { composeRule.activity.onBackPressedDispatcher.onBackPressed() }

        composeRule.waitUntil(timeoutMillis = 5_000) { drawerState.isClosed }
        composeRule.runOnIdle {
            assertThat(drawerState.isClosed).isTrue()
            assertThat(composeRule.activity.isFinishing).isFalse()
        }
    }

    private fun setDrawer(
        activeExperience: AppExperience,
        onDestinationSelected: (DrawerDestination) -> Unit = {}
    ): DrawerState {
        lateinit var drawerState: DrawerState
        composeRule.setContent {
            drawerState = rememberDrawerState(initialValue = DrawerValue.Open)
            MaterialTheme {
                AppSidebarDrawer(
                    drawerState = drawerState,
                    activeExperience = activeExperience,
                    selectedRoute = "home",
                    onDestinationSelected = onDestinationSelected
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }
            }
        }
        composeRule.waitForIdle()
        return drawerState
    }

    private fun moviesLabel(): String =
        composeRule.activity.getString(R.string.space_movies_title)

    private fun settingsLabel(): String =
        composeRule.activity.getString(R.string.settings_top_bar_title)
}
