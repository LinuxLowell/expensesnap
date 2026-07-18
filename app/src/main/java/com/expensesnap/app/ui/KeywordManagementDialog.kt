package com.expensesnap.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.expensesnap.app.data.CategoryKeywordEntity

/**
 * Editor for one category's classification keywords: receipts whose vendor
 * or text contains a keyword are auto-assigned to the category. Keywords are
 * also added automatically when the user corrects a category on the review
 * screen, so this list doubles as a view of what the app has learned.
 */
@Composable
fun KeywordManagementDialog(
    categoryName: String,
    keywords: List<CategoryKeywordEntity>,
    /** Attempts the add; reports back null on success or an inline error. */
    onAdd: (keyword: String, onResult: (String?) -> Unit) -> Unit,
    onRemove: (CategoryKeywordEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var newKeyword by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        modifier = Modifier.testTag("keyword-dialog"),
        onDismissRequest = onDismiss,
        title = { Text("$categoryName keywords") },
        text = {
            Column {
                Text(
                    "Receipts mentioning any of these are filed under " +
                        "$categoryName automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(12.dp))

                if (keywords.isEmpty()) {
                    Text(
                        "No keywords yet.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(keywords, key = { it.id }) { keyword ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = keyword.keyword,
                                    style = MaterialTheme.typography.bodyLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { onRemove(keyword) },
                                    modifier = Modifier
                                        .testTag("remove-keyword-${keyword.keyword}"),
                                ) { Text("Remove") }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = newKeyword,
                    onValueChange = {
                        newKeyword = it
                        error = null
                    },
                    label = { Text("New keyword") },
                    isError = error != null,
                    supportingText = error?.let { message -> { Text(message) } },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("keyword-input"),
                )
                TextButton(
                    onClick = {
                        onAdd(newKeyword) { message ->
                            if (message == null) newKeyword = "" else error = message
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.End)
                        .testTag("add-keyword"),
                ) { Text("Add Keyword") }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        },
    )
}
