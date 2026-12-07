package com.ronaldcolocho.guerrerobarbershop

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.ronaldcolocho.guerrerobarbershop.domain.model.GalleryPhoto
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryManagementContent
import com.ronaldcolocho.guerrerobarbershop.presentation.gallery.GalleryManagementState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class GalleryManagementTest {
    @get:Rule val compose = createComposeRule()

    @Test fun longPressSelectsMultiplePhotosAndAppliesTheChosenCategory() {
        val first = GalleryPhoto("gb_first", "hombre", "fixture-first", "Primera")
        val second = GalleryPhoto("gb_second", "mujer", "fixture-second", "Segunda")
        val legacy = GalleryPhoto("legacy", "rayas", "fixture-legacy", "Antigua")
        val state = mutableStateOf(GalleryManagementState(photos = listOf(first, second, legacy), loading = false))
        compose.setContent {
            GalleryManagementContent(
                state = state.value,
                changingCategory = true,
                onBack = {},
                onRetry = {},
                onSelect = { id -> state.value = state.value.copy(selected = state.value.selected + id) },
                onClearSelection = { state.value = state.value.copy(selected = emptySet()) },
                onApplySelection = { category ->
                    assertEquals("ninos", category)
                    assertEquals(setOf(first.id, second.id), state.value.selected)
                    val updated = state.value.photos.map {
                        if (it.id in state.value.selected) it.copy(category = requireNotNull(category)) else it
                    }
                    state.value = state.value.copy(photos = updated, selected = emptySet())
                }
            )
        }

        compose.onNodeWithText("Hombre", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Mujer", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Antigua").assertIsNotEnabled()
        compose.onNodeWithText("Solo lectura", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithContentDescription("Primera").performTouchInput { longClick() }
        compose.onNodeWithText("1 seleccionada").assertIsDisplayed()
        compose.onNodeWithContentDescription("Segunda").performClick()
        compose.onNodeWithText("2 seleccionadas").assertIsDisplayed()
        compose.onNodeWithText("Cambiar categoría").performClick()
        compose.onNodeWithText("Elige la nueva categoría").assertIsDisplayed()
        compose.onNodeWithText("Niños").performClick()
        compose.onAllNodesWithText("Niños", useUnmergedTree = true).assertCountEquals(2)
    }
}
