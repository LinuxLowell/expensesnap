package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expensesnap.app.data.CategoryEntity
import com.expensesnap.app.viewmodel.CategoryViewModel

/**
 * Category management (FR-9/FR-10): lists the current categories with
 * keywords/rename/delete actions. Deleting a category still in use opens
 * [ReassignCategoryDialog]; deleting the last remaining category is
 * disabled so expenses always have at least one assignable category.
 * "Keywords" opens [KeywordManagementDialog] to tune auto-classification.
 */
@Composable
fun CategoryManagementScreen(
    onBack: () -> Unit,
    viewModel: CategoryViewModel = viewModel(factory = CategoryViewModel.Factory),
) {
    val categories by viewModel.categories.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CategoryEntity?>(null) }
    var managingKeywords by remember { mutableStateOf<CategoryEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
    ) {
        Text("Categories", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.weight(1f)) {
            items(categories, key = { it.id }) { category ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { managingKeywords = category },
                        modifier = Modifier.testTag("keywords-${category.name}"),
                    ) { Text("Keywords") }
                    TextButton(
                        onClick = { renaming = category },
                        modifier = Modifier.testTag("rename-${category.name}"),
                    ) { Text("Rename") }
                    TextButton(
                        onClick = { viewModel.requestDelete(category) },
                        enabled = categories.size > 1,
                        modifier = Modifier.testTag("delete-${category.name}"),
                    ) { Text("Delete") }
                }
                HorizontalDivider()
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { showAddDialog = true },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Add Category") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Back") }
    }

    if (showAddDialog) {
        AddEditCategoryDialog(
            title = "Add Category",
            confirmLabel = "Add",
            onConfirm = { name, onError ->
                viewModel.add(name) { error ->
                    if (error == null) showAddDialog = false else onError(error)
                }
            },
            onDismiss = { showAddDialog = false },
        )
    }

    renaming?.let { category ->
        AddEditCategoryDialog(
            title = "Rename Category",
            confirmLabel = "Rename",
            initialName = category.name,
            onConfirm = { name, onError ->
                viewModel.rename(category, name) { error ->
                    if (error == null) renaming = null else onError(error)
                }
            },
            onDismiss = { renaming = null },
        )
    }

    managingKeywords?.let { category ->
        val keywords by viewModel.keywordsFor(category.id)
            .collectAsState(initial = emptyList())
        KeywordManagementDialog(
            categoryName = category.name,
            keywords = keywords,
            onAdd = { keyword, onResult -> viewModel.addKeyword(category, keyword, onResult) },
            onRemove = viewModel::removeKeyword,
            onDismiss = { managingKeywords = null },
        )
    }

    viewModel.pendingDelete?.let { pending ->
        ReassignCategoryDialog(
            categoryName = pending.category.name,
            expenseCount = pending.expenseCount,
            options = categories.filter { it.id != pending.category.id },
            onConfirm = viewModel::confirmDelete,
            onDismiss = viewModel::cancelDelete,
        )
    }
}
