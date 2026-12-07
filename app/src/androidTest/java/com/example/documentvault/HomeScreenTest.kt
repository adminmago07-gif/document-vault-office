package com.example.documentvault

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun homeShowsScanAndFormActions() {
        compose.onNodeWithText("Document Vault").assertIsDisplayed()
        compose.onNodeWithText("Scan Aadhaar").assertIsDisplayed()
        compose.onNodeWithText("Fill a Form").assertIsDisplayed()
    }
}
