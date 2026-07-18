package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.expensesnap.app.data.CategoryEntity

/**
 * Shown when deleting a category that expenses still reference (FR-10):
 * the user picks a replacement category or leaves the expenses
 * uncategorized before the delete goes through.
 */
@Composable
fun ReassignCategoryDialog(
    categoryName: String,
    expenseCount: Int,
    options: List<CategoryEntity>,
    onConfirm: (reassignToCategoryId: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var selectedId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reassign-dialog"),
        title = { Text("Delete \"$categoryName\"?") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (expenseCount == 1) {
                        "1 expense uses this category. Choose where it should go:"
                    } else {
                        "$expenseCount expenses use this category. Choose where they should go:"
                    }
                )
                Spacer(Modifier.height(8.dp))
                ReassignOption(
                    label = "Leave uncategorized",
                    selected = selectedId == null,
                    onSelect = { selectedId = null },
                    tag = "reassign-option-uncategorized",
                )
                options.forEach { category ->
                    ReassignOption(
                        label = category.name,
                        selected = selectedId == category.id,
                        onSelect = { selectedId = category.id },
                        tag = "reassign-option-${category.name}",
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(selectedId) }) { Text("Delete Category") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun ReassignOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    tag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onSelect)
            .testTag(tag),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label)
    }
}
