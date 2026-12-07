package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.MetroAccent
import com.example.data.MetroUserPrefs
import com.example.model.IssueCategory
import com.example.model.IssueSeverity
import com.example.model.PrivilegeSource
import com.example.model.RouterIssue
import com.example.ui.MetroTab
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMetroColors

@Composable
fun MetroTile(
  modifier: Modifier = Modifier,
  backgroundColor: Color = MaterialTheme.colorScheme.surface,
  borderColor: Color = LocalMetroColors.current.tileBorder,
  borderWidthDp: Float = 1f,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier =
      modifier.then(
        if (onClick != null) {
          Modifier.heightIn(min = 48.dp).clickable(onClick = onClick)
        } else {
          Modifier
        }
      ),
    shape = RectangleShape,
    color = backgroundColor,
    border = BorderStroke(borderWidthDp.dp, borderColor),
  ) {
    Column(modifier = Modifier.padding(14.dp), content = content)
  }
}

@Composable
fun MetroActionButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  containerColor: Color = MaterialTheme.colorScheme.primary,
  contentColor: Color = MaterialTheme.colorScheme.onPrimary,
  borderColor: Color = LocalMetroColors.current.strongBorder,
  enabled: Boolean = true,
) {
  val bg = if (enabled) containerColor else MaterialTheme.colorScheme.surfaceVariant
  val fg = if (enabled) contentColor else MaterialTheme.colorScheme.onSurfaceVariant
  Surface(
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .clickable(enabled = enabled, onClick = onClick),
    shape = RectangleShape,
    color = bg,
    border = BorderStroke(1.5.dp, if (enabled) borderColor else LocalMetroColors.current.tileBorder),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = fg,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = fg,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
fun MetroPivotBar(
  selectedTab: MetroTab,
  modifiableCount: Int,
  permanentCount: Int,
  onSelectTab: (MetroTab) -> Unit,
  modifier: Modifier = Modifier,
) {
  val metro = LocalMetroColors.current
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .border(width = 1.dp, color = metro.tileBorder)
        .background(MaterialTheme.colorScheme.background),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    MetroTab.entries.forEach { tab ->
      val isSelected = tab == selectedTab
      val count =
        when (tab) {
          MetroTab.MODIFIABLE -> modifiableCount
          MetroTab.PERMANENT -> permanentCount
          else -> null
        }
      val accentBarColor =
        when (tab) {
          MetroTab.MODIFIABLE -> metro.modifiableAccent
          MetroTab.PERMANENT -> metro.permanentAccent
          else -> MaterialTheme.colorScheme.primary
        }

      Column(
        modifier =
          Modifier
            .heightIn(min = 48.dp)
            .testTag("tab_${tab.name.lowercase()}")
            .clickable { onSelectTab(tab) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.Start,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = tab.label,
            style = MaterialTheme.typography.labelLarge,
            color =
              if (isSelected) MaterialTheme.colorScheme.onBackground
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (count != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
              modifier =
                Modifier
                  .background(
                    when (tab) {
                      MetroTab.MODIFIABLE -> metro.modifiableBg
                      MetroTab.PERMANENT -> metro.permanentBg
                      else -> MaterialTheme.colorScheme.primary
                    }
                  )
                  .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
              Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color =
                  when (tab) {
                    MetroTab.MODIFIABLE -> metro.modifiableOnBg
                    MetroTab.PERMANENT -> metro.permanentOnBg
                    else -> MaterialTheme.colorScheme.onPrimary
                  },
              )
            }
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
          modifier =
            Modifier
              .width(36.dp)
              .height(3.dp)
              .background(if (isSelected) accentBarColor else Color.Transparent)
        )
      }
    }
  }
}

@Composable
fun MetroScanProgressBanner(
  phaseLabel: String,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.primary)
        .padding(12.dp)
  ) {
    LinearProgressIndicator(
      modifier = Modifier.fillMaxWidth().height(4.dp),
      color = MaterialTheme.colorScheme.primary,
      trackColor = MaterialTheme.colorScheme.surfaceVariant,
      strokeCap = StrokeCap.Butt,
    )
    Spacer(modifier = Modifier.height(8.dp))
    Text(
      text = phaseLabel.uppercase(),
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun MetroIssueCard(
  issue: RouterIssue,
  onCopyText: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val metro = LocalMetroColors.current
  val isModifiable = issue.category == IssueCategory.MODIFIABLE
  val stripColor = if (isModifiable) metro.modifiableAccent else metro.permanentAccent
  val badgeBg =
    when (issue.severity) {
      IssueSeverity.CRITICAL -> metro.permanentBg
      IssueSeverity.HIGH -> if (isModifiable) metro.modifiableBg else metro.permanentBg
      IssueSeverity.MEDIUM -> metro.modifiableBg
      IssueSeverity.LOW -> MaterialTheme.colorScheme.primary
      IssueSeverity.INFO -> MaterialTheme.colorScheme.surfaceVariant
    }
  val badgeFg =
    when (issue.severity) {
      IssueSeverity.CRITICAL -> metro.permanentOnBg
      IssueSeverity.HIGH -> if (isModifiable) metro.modifiableOnBg else metro.permanentOnBg
      IssueSeverity.MEDIUM -> metro.modifiableOnBg
      IssueSeverity.LOW -> MaterialTheme.colorScheme.onPrimary
      IssueSeverity.INFO -> MaterialTheme.colorScheme.onSurfaceVariant
    }

  var expanded by remember(issue.id) { mutableStateOf(true) }

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .testTag("issue_card_${issue.id}"),
    shape = RectangleShape,
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, metro.tileBorder),
  ) {
    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
      // Signature Metro vertical color bar
      Box(modifier = Modifier.width(6.dp).fillMaxHeight().background(stripColor))

      Column(modifier = Modifier.weight(1f).padding(14.dp)) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 48.dp)
              .clickable { expanded = !expanded },
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Box(modifier = Modifier.background(badgeBg).padding(horizontal = 6.dp, vertical = 2.dp)) {
              Text(
                text = issue.severity.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeFg,
              )
            }
            Text(
              text = issue.affectedComponent,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }

          Icon(
            imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
            contentDescription = if (expanded) "Contraer detalle" else "Expandir detalle",
            tint = MaterialTheme.colorScheme.onSurface,
          )
        }

        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = issue.title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = issue.summary,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        AnimatedVisibility(visible = expanded) {
          Column(modifier = Modifier.padding(top = 12.dp)) {
            // Technical Evidence Block
            Column(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .background(MaterialTheme.colorScheme.background)
                  .border(1.dp, metro.tileBorder)
                  .padding(10.dp)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = "EVIDENCIA TÉCNICA",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                IconButton(
                  onClick = { onCopyText("${issue.title}\n${issue.technicalEvidence}\n${issue.remediationOrReason}") },
                  modifier = Modifier.size(32.dp),
                ) {
                  Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copiar detalle",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                  )
                }
              }
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                text = issue.technicalEvidence,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onBackground,
              )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Remediation or Permanent Explanation Box
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .background(MaterialTheme.colorScheme.surfaceVariant)
                  .border(1.dp, stripColor)
                  .padding(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = if (isModifiable) Icons.Filled.Build else Icons.Filled.Lock,
                contentDescription = null,
                tint = stripColor,
                modifier = Modifier.size(18.dp).padding(top = 2.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Column {
                Text(
                  text = if (isModifiable) "CÓMO CAMBIARLO" else "POR QUÉ ES PERMANENTE",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = stripColor,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text = issue.remediationOrReason,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun MetroSettingsDialog(
  prefs: MetroUserPrefs,
  onToggleDark: (Boolean) -> Unit,
  onSelectPrivilege: (PrivilegeSource) -> Unit,
  onSelectAccent: (MetroAccent) -> Unit,
  onDismiss: () -> Unit,
) {
  val metro = LocalMetroColors.current
  Dialog(onDismissRequest = onDismiss) {
    Surface(
      shape = RectangleShape,
      color = MaterialTheme.colorScheme.background,
      border = BorderStroke(2.dp, metro.strongBorder),
    ) {
      Column(modifier = Modifier.padding(18.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "AJUSTES METRO",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
          )
          IconButton(onClick = onDismiss) {
            Icon(
              imageVector = Icons.Filled.Close,
              contentDescription = "Cerrar ajustes",
              tint = MaterialTheme.colorScheme.onBackground,
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Contrast mode switch
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .border(1.dp, metro.tileBorder)
              .padding(horizontal = 12.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "CONTRASTE OSCURO (#000000)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = if (prefs.darkHighContrast) "Negro puro alto contraste" else "Blanco alto contraste",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Switch(
            checked = prefs.darkHighContrast,
            onCheckedChange = onToggleDark,
          )
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "COLOR DE ACENTO METRO",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          MetroAccent.entries.forEach { accent ->
            val selected = accent == prefs.accent
            Box(
              modifier =
                Modifier
                  .weight(1f)
                  .height(48.dp)
                  .background(Color(accent.hex))
                  .border(
                    width = if (selected) 3.dp else 1.dp,
                    color = if (selected) metro.strongBorder else metro.tileBorder,
                  )
                  .clickable { onSelectAccent(accent) },
              contentAlignment = Alignment.Center,
            ) {
              if (selected) {
                Icon(
                  imageVector = Icons.Filled.Check,
                  contentDescription = accent.label,
                  tint = if (accent == MetroAccent.AMBER) Color.Black else Color.White,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Text(
          text = "MOTOR DE PRIVILEGIOS PREFERIDO",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PrivilegeSource.entries.forEach { src ->
            val selected = src == prefs.preferredPrivilege
            Surface(
              modifier =
                Modifier
                  .weight(1f)
                  .heightIn(min = 48.dp)
                  .clickable { onSelectPrivilege(src) },
              shape = RectangleShape,
              color =
                if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surface,
              border =
                BorderStroke(
                  width = if (selected) 2.dp else 1.dp,
                  color = if (selected) metro.strongBorder else metro.tileBorder,
                ),
            ) {
              Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(8.dp)) {
                Text(
                  text = src.name,
                  style = MaterialTheme.typography.labelLarge,
                  color =
                    if (selected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, metro.tileBorder)
              .padding(10.dp)
        ) {
          Text(
            text = "100% GRATUITO • SIN CUENTAS • SIN PLAN PREMIUM\nTodas las pruebas se ejecutan localmente en tu dispositivo.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}
