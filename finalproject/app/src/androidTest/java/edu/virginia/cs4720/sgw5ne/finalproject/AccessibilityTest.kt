package edu.virginia.cs4720.sgw5ne.finalproject

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.virginia.cs4720.sgw5ne.finalproject.ui.theme.FinalprojectTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Screen readers must be able to find and use the main buttons and form fields. */
@RunWith(AndroidJUnit4::class)
class AccessibilityTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun newGroupButtonIsLabelledAndClickable() {
        var clicked = false
        compose.setContent {
            FinalprojectTheme {
                GroupsScreen(
                    uiState = GroupsUiState(isLoading = false),
                    onGroupClick = {},
                    onMembersClick = {},
                    onNewGroupClick = { clicked = true },
                    onCreateGroup = {},
                    onDismissCreateDialog = {},
                    onCreatedMessageShown = {}
                )
            }
        }
        // The floating button is one element named by its label (see fabLabel).
        compose.onNodeWithContentDescription("New group").assertHasClickAction().performClick()
        assertTrue(clicked)
    }

    @Test
    fun pickerFieldIsNamedByLabelAndValue() {
        var clicked = false
        compose.setContent {
            FinalprojectTheme {
                PickerField(label = "Date", value = "Dec 3, 2026", enabled = true, onClick = { clicked = true })
            }
        }
        compose.onNodeWithContentDescription("Date, Dec 3, 2026").assertHasClickAction().performClick()
        assertTrue(clicked)
    }
}
