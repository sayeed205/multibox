package com.hitarashi.multibox.shared.ui.components

import com.hitarashi.multibox.shared.ui.icons.MaterialSymbol
import com.hitarashi.multibox.shared.ui.icons.MaterialSymbols
import com.hitarashi.multibox.shared.ui.icons.SymbolIcon
import com.hitarashi.multibox.shared.ui.theme.ExpTitleTypography
import com.hitarashi.multibox.shared.ui.theme.RoundedSans
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import multibox.shared.generated.resources.Res
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_avoid_1
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_avoid_2
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_avoid_3
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_avoid_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_before_1
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_before_2
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_before_3
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_before_4
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_before_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_actual
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_expected
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_frequency
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_logs
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_screenshot
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_steps
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_summary
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_summary_text
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_template_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_bug_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_env_android
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_env_device
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_env_extra
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_env_source
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_env_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_env_version
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_expect_1
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_expect_2
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_expect_3
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_expect_4
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_expect_summary
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_expect_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_alternatives
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_mockup
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_problem
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_scope
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_solution
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_summary
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_feature_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_github_body
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_github_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_issue_type_bug
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_issue_type_feature
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_issue_type_question
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_issue_type_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_nightly_access
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_nightly_body
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_nightly_report_body
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_nightly_report_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_nightly_summary
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_nightly_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_open_issues
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_privacy_body
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_privacy_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_quality_summary
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_quality_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_report_bug
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_report_summary
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_report_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_title_example_1
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_title_example_2
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_title_example_3
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_title_examples_title
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_welcome_body
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_welcome_body_stable
import multibox.shared.generated.resources.presentation_batch_g_beta_sheet_welcome_title
import multibox.shared.generated.resources.github
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hitarashi.multibox.shared.ui.components.SineWaveLine
import com.hitarashi.multibox.shared.ui.shapes.AbsoluteSmoothCornerShape

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BetaInfoBottomSheet(modifier: Modifier = Modifier) {
    val bridge = com.hitarashi.multibox.shared.ui.platform.rememberPlatformAppBridge()
    val issuesUrl = "https://github.com/lostf1sh/Multibox/issues"
    val reportUrl = "https://github.com/lostf1sh/Multibox/issues/new/choose"

    val fabCornerRadius = 18.dp

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            contentPadding = PaddingValues(top = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item(key = "header") {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = bridge.versionName,
                        fontFamily = RoundedSans,
                        style = ExpTitleTypography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SineWaveLine(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .padding(horizontal = 8.dp),
                        animate = true,
                        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.75f),
                        alpha = 0.95f,
                        strokeWidth = 4.dp,
                        amplitude = 4.dp,
                        waves = 7.6f,
                        phase = 0f
                    )
                }
            }

            item(key = "welcome") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTR = fabCornerRadius,
                        cornerRadiusTL = fabCornerRadius,
                        cornerRadiusBL = fabCornerRadius,
                        cornerRadiusBR = fabCornerRadius,
                        smoothnessAsPercentTR = 60,
                        smoothnessAsPercentTL = 60,
                        smoothnessAsPercentBL = 60,
                        smoothnessAsPercentBR = 60
                    ),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    Res.string.presentation_batch_g_beta_sheet_welcome_title,
                                    bridge.versionName
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (!bridge.isDebugBuild) {
                                        Res.string.presentation_batch_g_beta_sheet_welcome_body_stable
                                    } else {
                                        Res.string.presentation_batch_g_beta_sheet_welcome_body
                                    }
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "github-shortcut") {
                GitHubReportCard(
                    onOpenIssues = { bridge.openUrl(issuesUrl) },
                    onReportIssue = { bridge.openUrl(reportUrl) }
                )
            }

            if (bridge.isDebugBuild) {
                item(key = "section-expect") {
                    BetaFaqSection(
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_expect_title),
                        summary = stringResource(Res.string.presentation_batch_g_beta_sheet_expect_summary),
                        symbol = MaterialSymbols.Whatshot,
                        iconTint = MaterialTheme.colorScheme.primary,
                        initiallyExpanded = true
                    ) {
                        BetaBulletList(
                            items = listOf(
                                Res.string.presentation_batch_g_beta_sheet_expect_1,
                                Res.string.presentation_batch_g_beta_sheet_expect_2,
                                Res.string.presentation_batch_g_beta_sheet_expect_3,
                                Res.string.presentation_batch_g_beta_sheet_expect_4
                            )
                        )
                    }
                }
            }

            item(key = "section-reporting") {
                BetaFaqSection(
                    title = stringResource(Res.string.presentation_batch_g_beta_sheet_report_title),
                    summary = stringResource(Res.string.presentation_batch_g_beta_sheet_report_summary),
                    symbol = MaterialSymbols.Search,
                    iconTint = MaterialTheme.colorScheme.secondary
                ) {
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.Search,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_before_title)
                    )
                    BetaBulletList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_before_1,
                            Res.string.presentation_batch_g_beta_sheet_before_2,
                            Res.string.presentation_batch_g_beta_sheet_before_3,
                            Res.string.presentation_batch_g_beta_sheet_before_4
                        )
                    )
                    BetaSectionDivider()
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.CheckCircle,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_issue_type_title)
                    )
                    BetaBulletList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_issue_type_bug,
                            Res.string.presentation_batch_g_beta_sheet_issue_type_feature,
                            Res.string.presentation_batch_g_beta_sheet_issue_type_question
                        )
                    )
                }
            }

            item(key = "section-bug-report") {
                BetaFaqSection(
                    title = stringResource(Res.string.presentation_batch_g_beta_sheet_bug_title),
                    summary = stringResource(Res.string.presentation_batch_g_beta_sheet_bug_summary_text),
                    symbol = MaterialSymbols.BugReport,
                    iconTint = MaterialTheme.colorScheme.error,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.BugReport,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_bug_template_title)
                    )
                    BetaFieldList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_bug_summary,
                            Res.string.presentation_batch_g_beta_sheet_bug_expected,
                            Res.string.presentation_batch_g_beta_sheet_bug_actual,
                            Res.string.presentation_batch_g_beta_sheet_bug_steps,
                            Res.string.presentation_batch_g_beta_sheet_bug_frequency,
                            Res.string.presentation_batch_g_beta_sheet_bug_screenshot,
                            Res.string.presentation_batch_g_beta_sheet_bug_logs
                        )
                    )
                    BetaSectionDivider()
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.Info,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_env_title)
                    )
                    BetaFieldList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_env_version,
                            Res.string.presentation_batch_g_beta_sheet_env_source,
                            Res.string.presentation_batch_g_beta_sheet_env_android,
                            Res.string.presentation_batch_g_beta_sheet_env_device,
                            Res.string.presentation_batch_g_beta_sheet_env_extra
                        )
                    )
                }
            }

            item(key = "section-feature") {
                BetaFaqSection(
                    title = stringResource(Res.string.presentation_batch_g_beta_sheet_feature_title),
                    summary = stringResource(Res.string.presentation_batch_g_beta_sheet_feature_summary),
                    symbol = MaterialSymbols.Highlight,
                    iconTint = MaterialTheme.colorScheme.primary
                ) {
                    BetaFieldList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_feature_problem,
                            Res.string.presentation_batch_g_beta_sheet_feature_solution,
                            Res.string.presentation_batch_g_beta_sheet_feature_alternatives,
                            Res.string.presentation_batch_g_beta_sheet_feature_scope,
                            Res.string.presentation_batch_g_beta_sheet_feature_mockup
                        )
                    )
                }
            }

            item(key = "section-quality") {
                BetaFaqSection(
                    title = stringResource(Res.string.presentation_batch_g_beta_sheet_quality_title),
                    summary = stringResource(Res.string.presentation_batch_g_beta_sheet_quality_summary),
                    symbol = MaterialSymbols.Gavel,
                    iconTint = MaterialTheme.colorScheme.tertiary,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                ) {
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.Gavel,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_title_examples_title)
                    )
                    BetaBulletList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_title_example_1,
                            Res.string.presentation_batch_g_beta_sheet_title_example_2,
                            Res.string.presentation_batch_g_beta_sheet_title_example_3
                        )
                    )
                    BetaSectionDivider()
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.Warning,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_avoid_title),
                        tint = MaterialTheme.colorScheme.error
                    )
                    BetaBulletList(
                        items = listOf(
                            Res.string.presentation_batch_g_beta_sheet_avoid_1,
                            Res.string.presentation_batch_g_beta_sheet_avoid_2,
                            Res.string.presentation_batch_g_beta_sheet_avoid_3
                        )
                    )
                    BetaSectionDivider()
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.Shield,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_privacy_title)
                    )
                    Text(
                        text = stringResource(Res.string.presentation_batch_g_beta_sheet_privacy_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            item(key = "section-nightly") {
                BetaFaqSection(
                    title = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_title),
                    summary = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_summary),
                    symbol = MaterialSymbols.NightsStay,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                ) {
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.NightsStay,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_title)
                    )
                    Text(
                        text = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_access),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    BetaSectionDivider()
                    BetaSubsectionHeader(
                        symbol = MaterialSymbols.Cloud,
                        title = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_report_title)
                    )
                    Text(
                        text = stringResource(Res.string.presentation_batch_g_beta_sheet_nightly_report_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            item(key = "bottom-spacer") {
                Spacer(modifier = Modifier.height(104.dp))
            }
        }
        ExtendedFloatingActionButton(
            onClick = { bridge.openUrl(reportUrl) },
            shape = AbsoluteSmoothCornerShape(
                cornerRadiusTR = fabCornerRadius,
                cornerRadiusTL = fabCornerRadius,
                cornerRadiusBL = fabCornerRadius,
                cornerRadiusBR = fabCornerRadius,
                smoothnessAsPercentTR = 60,
                smoothnessAsPercentTL = 60,
                smoothnessAsPercentBL = 60,
                smoothnessAsPercentBR = 60
            ),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            icon = {
                Icon(
                    painter = painterResource(Res.drawable.github),
                    contentDescription = null
                )
            },
            text = {
                Text(text = stringResource(Res.string.presentation_batch_g_beta_sheet_report_bug))
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(horizontal = 24.dp, vertical = 24.dp)
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(30.dp)
                .background(
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            MaterialTheme.colorScheme.surfaceContainerLow
                        )
                    )
                )
        ) {

        }
    }
}

@Composable
private fun GitHubReportCard(
    onOpenIssues: () -> Unit,
    onReportIssue: () -> Unit
) {
    BetaCardSurface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.github),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(Res.string.presentation_batch_g_beta_sheet_github_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = stringResource(Res.string.presentation_batch_g_beta_sheet_github_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f)
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onOpenIssues,
                    modifier = Modifier.fillMaxWidth(),
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTR = 14.dp,
                        cornerRadiusTL = 14.dp,
                        cornerRadiusBL = 14.dp,
                        cornerRadiusBR = 14.dp,
                        smoothnessAsPercentTR = 60,
                        smoothnessAsPercentTL = 60,
                        smoothnessAsPercentBL = 60,
                        smoothnessAsPercentBR = 60
                    ),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Text(text = stringResource(Res.string.presentation_batch_g_beta_sheet_open_issues))
                }
                Button(
                    onClick = onReportIssue,
                    modifier = Modifier.fillMaxWidth(),
                    shape = AbsoluteSmoothCornerShape(
                        cornerRadiusTR = 14.dp,
                        cornerRadiusTL = 14.dp,
                        cornerRadiusBL = 14.dp,
                        cornerRadiusBR = 14.dp,
                        smoothnessAsPercentTR = 60,
                        smoothnessAsPercentTL = 60,
                        smoothnessAsPercentBL = 60,
                        smoothnessAsPercentBR = 60
                    )
                ) {
                    Text(text = stringResource(Res.string.presentation_batch_g_beta_sheet_report_bug))
                }
            }
        }
    }
}

@Composable
private fun BetaFaqSection(
    title: String,
    summary: String,
    symbol: MaterialSymbol,
    iconTint: Color,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }

    BetaCardSurface(
        modifier = modifier,
        color = containerColor,
        onClick = { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(iconTint.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    SymbolIcon(
                        symbol = symbol,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SymbolIcon(
                    symbol = if (expanded) MaterialSymbols.ExpandLess else MaterialSymbols.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    content = content
                )
            }
        }
    }
}

@Composable
private fun BetaCardSurface(
    modifier: Modifier = Modifier,
    color: Color,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = AbsoluteSmoothCornerShape(
        cornerRadiusTR = 18.dp,
        cornerRadiusTL = 18.dp,
        cornerRadiusBL = 18.dp,
        cornerRadiusBR = 18.dp,
        smoothnessAsPercentTR = 60,
        smoothnessAsPercentTL = 60,
        smoothnessAsPercentBL = 60,
        smoothnessAsPercentBR = 60
    )

    if (onClick == null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = color,
            content = content
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = shape,
            color = color,
            onClick = onClick,
            content = content
        )
    }
}

@Composable
private fun BetaSubsectionHeader(
    symbol: MaterialSymbol,
    title: String,
    tint: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SymbolIcon(
            symbol = symbol,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun BetaBulletList(items: List<StringResource>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            BetaBulletText(text = stringResource(item))
        }
    }
}

@Composable
private fun BetaFieldList(items: List<StringResource>) {
    Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
        items.forEachIndexed { index, item ->
            if (index > 0) {
                BetaSectionDivider()
            }
            Text(
                text = stringResource(item),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }
}

@Composable
private fun BetaBulletText(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 8.dp)
                .size(5.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BetaSectionDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
}
