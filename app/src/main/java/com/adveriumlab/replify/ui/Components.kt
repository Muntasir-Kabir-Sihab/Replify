package com.adveriumlab.replify.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import java.time.Duration
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Top bar: a left button (menu or back), an optional small title, and right-side actions. */
@Composable
fun TopBar(leftIcon: ImageVector, leftLabel: String, onLeft: () -> Unit, title: String = "", actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onLeft) { Icon(leftIcon, contentDescription = leftLabel, tint = P.blue) }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun BigTitle(title: String, subtitle: String? = null) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        Text(title, style = MaterialTheme.typography.headlineLarge, color = P.text)
        if (subtitle != null) Text(subtitle, fontSize = 15.sp, color = P.sub)
    }
}

@Composable
fun SectionTitle(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 32.dp, end = 24.dp, top = 20.dp, bottom = 7.dp), verticalAlignment = Alignment.Bottom) {
        Text(text.uppercase(), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = P.sub)
        if (action != null) Text(action, Modifier.clickable(onClick = onAction).padding(4.dp), color = P.blue, fontSize = 15.sp)
    }
}

/** A white rounded group, like iOS grouped lists. Rows inside are separated by thin lines. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(P.card), content = content)
}

@Composable
fun Line() = HorizontalDivider(color = P.line, thickness = 1.dp)

@Composable
fun RowItem(
    title: String,
    subtitle: String? = null,
    lead: (@Composable () -> Unit)? = null,
    trail: (@Composable () -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null,
) {
    val base = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    Row(
        (if (onClick != null) base.clickable(onClick = onClick) else base).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        lead?.invoke()
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = if (titleColor == Color.Unspecified) P.text else titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 13.5.sp, color = P.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trail?.invoke()
    }
}

@Composable
fun Tile(icon: ImageVector, color: Color) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(color), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun Avatar(name: String, size: Int = 42) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(Modifier.size(size.dp).clip(CircleShape).background(P.blueTint), contentAlignment = Alignment.Center) {
        Text(initials, color = P.blue, fontWeight = FontWeight.SemiBold, fontSize = (size * 0.36).sp)
    }
}

enum class ChipKind { Plain, Red, Amber, Green, Blue, Purple }

@Composable
fun Chip(text: String, kind: ChipKind = ChipKind.Plain) {
    val (bg, fg) = when (kind) {
        ChipKind.Plain -> P.field to P.text
        ChipKind.Red -> P.redTint to P.red
        ChipKind.Amber -> P.amberTint to P.amber
        ChipKind.Green -> P.greenTint to P.green
        ChipKind.Blue -> P.blueTint to P.blue
        ChipKind.Purple -> P.purpleTint to P.purple
    }
    Text(text, Modifier.clip(RoundedCornerShape(11.dp)).background(bg).padding(horizontal = 8.dp, vertical = 2.dp),
        color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** A choice pill; selected pills are dark. */
@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(if (selected) P.text else P.card)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (selected) P.card else P.text, fontSize = 14.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false) {
    Button(
        onClick = onClick, enabled = enabled && !busy, modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = P.blue, contentColor = Color.White),
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
fun SoftButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, danger: Boolean = false) {
    Button(
        onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (danger) P.redTint else P.blueTint,
            contentColor = if (danger) P.red else P.blue,
        ),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp) }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
    password: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    placeholder: String? = null,
) {
    // Password boxes get an eye button to show or hide what was typed.
    var shown by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = { if (placeholder != null) Text(placeholder, color = P.sub) },
        modifier = modifier.fillMaxWidth(),
        singleLine = singleLine,
        minLines = if (singleLine) 1 else minLines,
        visualTransformation = if (password && !shown) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
        trailingIcon = if (password) {
            {
                IconButton(onClick = { shown = !shown }) {
                    Icon(if (shown) EyeOffIcon else EyeIcon, contentDescription = if (shown) "Hide password" else "Show password", tint = P.sub)
                }
            }
        } else null,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = P.card, unfocusedContainerColor = P.card),
    )
}

@Composable
fun Loading(text: String = "Loading…") {
    Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        CircularProgressIndicator(color = P.blue)
        Spacer(Modifier.height(12.dp))
        Text(text, color = P.sub)
    }
}

@Composable
fun ErrorBox(text: String, onRetry: (() -> Unit)? = null) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.redTint).padding(12.dp)) {
        Text(text, color = P.red, fontSize = 14.5.sp)
        if (onRetry != null) Text("Try again", Modifier.padding(top = 6.dp).clickable(onClick = onRetry), color = P.blue, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun InfoBox(text: String) {
    Text(text, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(P.blueTint).padding(12.dp),
        color = P.text, fontSize = 14.5.sp)
}

// ------------------------------------------------------------ time helpers

private val timeFmt = DateTimeFormatter.ofPattern("h:mm a")
private val dayFmt = DateTimeFormatter.ofPattern("d MMM")
private val fullFmt = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a")

fun OffsetDateTime.local() = atZoneSameInstant(ZoneId.systemDefault())

fun shortTime(t: OffsetDateTime?): String {
    if (t == null) return ""
    val l = t.local()
    val today = java.time.LocalDate.now()
    return when (l.toLocalDate()) {
        today -> l.format(timeFmt)
        today.minusDays(1) -> "Yesterday"
        else -> l.format(dayFmt)
    }
}

fun fullTime(t: OffsetDateTime?): String = t?.local()?.format(fullFmt) ?: ""

fun waitingFor(t: OffsetDateTime?): String {
    if (t == null) return ""
    val d = Duration.between(t, OffsetDateTime.now())
    return when {
        d.toMinutes() < 1 -> "just now"
        d.toMinutes() < 60 -> "${d.toMinutes()} min"
        d.toHours() < 24 -> "${d.toHours()} h"
        else -> "${d.toDays()} d"
    }
}


// ------------------------------------------------------------ line icons not in the core icon set

private fun lineIcon(name: String, paths: List<String>): ImageVector {
    val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
    for (d in paths) {
        b.addPath(PathParser().parsePathString(d).toNodes(), fill = null, stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }
    return b.build()
}

val EyeIcon: ImageVector by lazy {
    lineIcon("eye", listOf("M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z", "M15 12a3 3 0 1 1-6 0 3 3 0 0 1 6 0z"))
}

val EyeOffIcon: ImageVector by lazy {
    lineIcon("eye_off", listOf("M3 3l18 18", "M10.6 5.1A10 10 0 0 1 12 5c6.4 0 10 7 10 7a17 17 0 0 1-3.2 4.1",
        "M6.6 6.6C3.8 8.4 2 12 2 12s3.6 7 10 7a9.7 9.7 0 0 0 5.4-1.6", "M9.9 9.9a3 3 0 0 0 4.2 4.2"))
}

val CopyIcon: ImageVector by lazy {
    lineIcon("copy", listOf("M10 8h10v12H10z", "M16 8V5a1 1 0 0 0-1-1H5a1 1 0 0 0-1 1v10a1 1 0 0 0 1 1h3"))
}
