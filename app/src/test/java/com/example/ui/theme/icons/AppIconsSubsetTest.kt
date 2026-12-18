package com.example.ui.theme.icons

import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppIconsSubsetTest {

    @Test
    fun allAppIconsResolveToValidNonEmptyVectors() {
        for (role in AppIconRole.entries) {
            for (style in AppIconStyle.entries) {
                for (isActive in listOf(false, true)) {
                    val vector = AppIcons.resolve(role = role, style = style, isActive = isActive)
                    assertEquals("Expected 24.dp width for $role/$style/$isActive", 24.dp, vector.defaultWidth)
                    assertEquals("Expected 24.dp height for $role/$style/$isActive", 24.dp, vector.defaultHeight)
                    assertTrue(
                        "Expected non-empty vector root for $role/$style/$isActive",
                        hasPaths(vector.root)
                    )
                }
            }
        }
    }

    private fun hasPaths(group: VectorGroup): Boolean {
        if (group.size > 0) return true
        return false
    }
}
