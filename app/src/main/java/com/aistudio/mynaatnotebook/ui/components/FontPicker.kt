package com.aistudio.mynaatnotebook.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aistudio.mynaatnotebook.R
import com.aistudio.mynaatnotebook.data.CustomFont
import com.aistudio.mynaatnotebook.ui.theme.FontCategory
import com.aistudio.mynaatnotebook.ui.theme.FontChoices
import com.aistudio.mynaatnotebook.ui.theme.FontScriptDetector
import com.aistudio.mynaatnotebook.ui.theme.secondaryTextColor

/** Sentinel choice key meaning "follow the global Settings font" (per-entry overrides). */
const val FONT_FOLLOW_SETTINGS = "follow_settings"

/**
 * An extra row pinned above the built-in choices in [FontPickerDialog]
 * (e.g. "Follow Settings" for per-entry overrides).
 */
data class FontPickerLeadChoice(
    val choiceKey: String,
    val label: String,
    val sample: String = "",
    val family: FontFamily = FontFamily.Default,
    val testTag: String = "font_picker_row_$choiceKey"
)

/** Localized label for a [FontCategory] tab. */
@Composable
fun fontCategoryLabel(category: FontCategory): String = stringResource(
    when (category) {
        FontCategory.ALL -> R.string.settings_font_category_all
        FontCategory.ARABIC -> R.string.settings_font_category_arabic
        FontCategory.URDU -> R.string.settings_font_category_urdu
        FontCategory.HINDI -> R.string.settings_font_category_hindi
        FontCategory.ENGLISH -> R.string.settings_font_category_english
    }
)

/** Display label for a stored font choice (built-in name or the custom font's own name). */
@Composable
fun fontChoiceLabel(choice: String, customFonts: List<CustomFont>): String {
    FontChoices.customId(choice)?.let { id ->
        return customFonts.firstOrNull { it.id == id }?.name ?: stringResource(R.string.settings_font_custom_missing)
    }
    return stringResource(
        when (choice) {
            FontChoices.AUTO -> R.string.settings_font_auto
            FontChoices.SERIF -> R.string.settings_font_serif
            FontChoices.NASTALIQ -> R.string.settings_font_nastaliq
            else -> R.string.settings_font_sans
        }
    )
}

/**
 * Font picker — the single home for fonts:
 * - Import button is pinned at the top (outside the list) so it is always reachable without scrolling.
 * - Script category chips (`All`, `Arabic`, `Urdu`, `Hindi`, `English`) sit right underneath,
 *   powered by auto-detected glyph coverage via [FontScriptDetector].
 * - The list shrinks gracefully (`weight(1f, fill = false)`) so the header and Cancel button
 *   remain visible even on small screens.
 */
@Composable
fun FontPickerDialog(
    title: String,
    builtinKeys: List<String>,
    currentChoice: String,
    customFonts: List<CustomFont>,
    customFamilies: Map<String, FontFamily>,
    onPick: (String) -> Unit,
    onDeleteRequest: ((CustomFont) -> Unit)? = null,
    onImport: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    leadChoices: List<FontPickerLeadChoice> = emptyList(),
    customFontCategories: Map<String, Set<FontCategory>> = emptyMap()
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            var selectedCategoryKey by rememberSaveable { mutableStateOf(FontCategory.ALL.key) }
            val selectedCategory = FontCategory.entries
                .firstOrNull { it.key == selectedCategoryKey } ?: FontCategory.ALL
            var fontQuery by rememberSaveable { mutableStateOf("") }
            val searchVisible = customFonts.size >= 10
            if (!searchVisible && fontQuery.isNotEmpty()) {
                fontQuery = ""
            }
            val searching = searchVisible && fontQuery.isNotBlank()
            val query = fontQuery.trim()

            val visibleBuiltins = FontScriptDetector.builtinKeysFor(selectedCategory, builtinKeys).filter { key ->
                !searching || fontChoiceLabel(key, customFonts).contains(query, ignoreCase = true)
            }
            val visibleCustomFonts = customFonts.filter { font ->
                val matchesCategory = selectedCategory == FontCategory.ALL ||
                    selectedCategory in (customFontCategories[font.id] ?: emptySet())
                val matchesQuery = !searching || font.name.contains(query, ignoreCase = true)
                matchesCategory && matchesQuery
            }
            val visibleLeadChoices = if (selectedCategory == FontCategory.ALL) {
                leadChoices.filter { !searching || it.label.contains(query, ignoreCase = true) }
            } else emptyList()
            val showLeadChoices = visibleLeadChoices.isNotEmpty()
            val importAction = onImport
            val reducedMotion = rememberReducedMotion()

            Column {
                // Pinned import action at the top — a compact pill, not a
                // full-width slab (owner device feedback 2026-12-22: the
                // 48dp full-width button dwarfed the list it serves).
                // Still always visible without scrolling.
                if (importAction != null) {
                    val importShape = RoundedCornerShape(20.dp)
                    val importInteraction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .height(40.dp)
                            .pressScale(importInteraction)
                            .clip(importShape)
                            .background(raisedTileColor())
                            .flatBorder(importShape)
                            .clickable(
                                interactionSource = importInteraction,
                                indication = ripple(),
                                onClick = importAction
                            )
                            .padding(horizontal = 14.dp)
                            .testTag("import_font_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.settings_import_font),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (customFonts.size >= 10) {
                    // Solid monochrome search pill — same shape/grammar as
                    // the library search, but NO glass: glass stays only on
                    // the library search bar (owner order 2026-12-21).
                    // Replaces the tall M3 OutlinedTextField (floating
                    // label, no icon, no clear) that clashed with the
                    // dialog and ate list height.
                    val searchShape = RoundedCornerShape(24.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(searchShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .flatBorder(searchShape)
                            .padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.library_search_cd),
                            tint = secondaryTextColor(),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        BasicTextField(
                            value = fontQuery,
                            onValueChange = { fontQuery = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onBackground
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("font_search_input"),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (fontQuery.isEmpty()) {
                                        Text(
                                            text = stringResource(R.string.settings_font_search_hint),
                                            color = secondaryTextColor(),
                                            style = MaterialTheme.typography.bodyLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        )
                        if (fontQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { fontQuery = "" },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("font_search_clear")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.library_clear_search),
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Script category filter chips (solid monochrome, PR #130 design grammar).
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    items(FontCategory.entries, key = { it.key }) { category ->
                        val selected = selectedCategory == category
                        val chipShape = RoundedCornerShape(18.dp)
                        val chipInteraction = remember { MutableInteractionSource() }
                        val animDuration = if (reducedMotion) 0 else 180
                        val bgColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.onBackground else raisedTileColor(),
                            animationSpec = tween(durationMillis = animDuration),
                            label = "font_chip_bg"
                        )
                        val fgColor by animateColorAsState(
                            targetValue = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                            animationSpec = tween(durationMillis = animDuration),
                            label = "font_chip_fg"
                        )
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .pressScale(chipInteraction)
                                .clip(chipShape)
                                .background(bgColor)
                                .then(if (selected) Modifier else Modifier.flatBorder(chipShape))
                                .clickable(
                                    interactionSource = chipInteraction,
                                    indication = ripple(),
                                    onClick = { selectedCategoryKey = category.key }
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("font_category_${category.key}"),
                            contentAlignment = Alignment.Center
                        ) {
                            val chipCount = FontScriptDetector.builtinKeysFor(category, builtinKeys).size +
                                customFonts.count { font ->
                                    category == FontCategory.ALL ||
                                        category in (customFontCategories[font.id] ?: emptySet())
                                }
                            Text(
                                text = fontCategoryLabel(category) + "  " + chipCount,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = fgColor,
                                maxLines = 1
                            )
                        }
                    }
                }

                // weight(1f, fill = false) shrinks the list on compact screens so neither
                // the pinned top controls nor the Cancel button ever clip off-screen.
                LazyColumn(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .heightIn(max = 340.dp)
                ) {
                    if (showLeadChoices) {
                        items(visibleLeadChoices, key = { "lead_${it.choiceKey}" }) { lead ->
                            FontPickerRow(
                                label = lead.label,
                                sample = lead.sample,
                                family = lead.family,
                                selected = currentChoice == lead.choiceKey,
                                testTag = lead.testTag,
                                onClick = { onPick(lead.choiceKey) },
                                modifier = Modifier.animateItem()
                            )
                        }
                    }
                    items(visibleBuiltins, key = { "builtin_$it" }) { key ->
                        FontPickerRow(
                            label = fontChoiceLabel(key, customFonts),
                            sample = when (key) {
                                FontChoices.AUTO -> stringResource(R.string.settings_font_auto_desc)
                                FontChoices.NASTALIQ -> FontScriptDetector.SAMPLE_URDU
                                else -> FontScriptDetector.SAMPLE_ENGLISH
                            },
                            family = FontChoices.builtinFamily(key),
                            selected = currentChoice == key,
                            testTag = "font_picker_row_$key",
                            onClick = { onPick(key) },
                            modifier = Modifier.animateItem()
                        )
                    }
                    if (!searching && visibleCustomFonts.isNotEmpty()) {
                        item(key = "imported_header") {
                            Text(
                                text = stringResource(
                                    R.string.settings_font_imported_count, visibleCustomFonts.size
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                            )
                        }
                    }
                    items(visibleCustomFonts, key = { it.id }) { font ->
                        val key = FontChoices.customKey(font.id)
                        val detected = customFontCategories[font.id].orEmpty()
                        FontPickerRow(
                            label = font.name,
                            sample = FontScriptDetector.sampleText(selectedCategory, detected),
                            family = customFamilies[font.id] ?: FontFamily.Default,
                            selected = currentChoice == key,
                            testTag = "font_picker_row_$key",
                            onClick = { onPick(key) },
                            onDelete = onDeleteRequest?.let { req -> { req(font) } },
                            deleteTestTag = "font_picker_delete_${font.id}",
                            modifier = Modifier.animateItem()
                        )
                    }
                    if (searching && visibleCustomFonts.isEmpty() && visibleBuiltins.isEmpty() && !showLeadChoices) {
                        item(key = "search_none") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_font_search_none),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { fontQuery = "" }) {
                                    Text(stringResource(R.string.library_clear_search))
                                }
                            }
                        }
                    } else if (!searching && visibleBuiltins.isEmpty() && visibleCustomFonts.isEmpty() && !showLeadChoices) {
                        item(key = "category_empty") {
                            val label = fontCategoryLabel(selectedCategory)
                            Text(
                                text = stringResource(
                                    if (importAction != null) R.string.settings_font_category_empty
                                    else R.string.settings_font_category_empty_no_import,
                                    label
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
        }
    )
}

@Composable
fun FontPickerRow(
    label: String,
    sample: String,
    family: FontFamily,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
    deleteTestTag: String? = null,
    modifier: Modifier = Modifier
) {
    val rowShape = RoundedCornerShape(12.dp)
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clip(rowShape)
            // Selected row highlighted as a whole, not only by its check.
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.onBackground.copy(alpha = selectedRowAlpha())
                } else {
                    Color.Transparent
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                sample,
                fontFamily = family,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(20.dp)
            )
        }
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(40.dp)
                    .testTag(deleteTestTag ?: "font_picker_delete")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = stringResource(R.string.settings_font_delete_cd, label),
                    tint = secondaryTextColor(),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
