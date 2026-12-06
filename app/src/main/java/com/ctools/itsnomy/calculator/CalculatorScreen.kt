package com.ctools.itsnomy.calculator

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ctools.itsnomy.settings.AppSettingsStore

data class CalcHistoryItem(val expression: String, val result: String)

private enum class CalcBtnStyle {
    DIGIT, OPERATOR, ACTION, EQUALS, SCIENTIFIC
}

private data class CalcKey(
    val label: String,
    val style: CalcBtnStyle,
    val onClick: () -> Unit
)

@Composable
fun CalculatorScreen(dataVersion: Int = 0) {
    val context = LocalContext.current
    var expression by remember { mutableStateOf("") }
    var isScientific by remember { mutableStateOf(false) }
    var isDegree by remember { mutableStateOf(true) }
    var isInverse by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val history = remember { mutableStateListOf<CalcHistoryItem>() }

    LaunchedEffect(dataVersion) {
        history.clear()
        AppSettingsStore.loadCalcHistory(context).forEach { (expr, res) ->
            history.add(CalcHistoryItem(expr, res))
        }
    }

    val livePreview = remember(expression, isDegree) {
        if (expression.isBlank()) ""
        else when (val res = CalculatorEngine.evaluate(expression, isDegree)) {
            is CalculatorEngine.EvalResult.Success -> res.formatted
            is CalculatorEngine.EvalResult.Error -> ""
        }
    }

    fun appendToken(token: String) {
        errorText = null
        expression += token
    }

    fun appendOperator(op: String) {
        errorText = null
        if (expression.isEmpty() && op != "-") return
        val last = expression.lastOrNull()
        if (last != null && last in listOf('+', '-', '×', '÷', '^') && op != "-") {
            expression = expression.dropLast(1) + op
        } else {
            expression += op
        }
    }

    fun backspace() {
        errorText = null
        if (expression.isEmpty()) return
        val suffixes = listOf("asin(", "acos(", "atan(", "sqrt(", "sin(", "cos(", "tan(", "log(", "abs(", "ln(")
        val matched = suffixes.firstOrNull { expression.endsWith(it) }
        expression = if (matched != null) {
            expression.dropLast(matched.length)
        } else {
            expression.dropLast(1)
        }
    }

    fun clearAll() {
        expression = ""
        errorText = null
    }

    fun toggleSign() {
        errorText = null
        if (expression.isEmpty()) {
            expression = "-"
            return
        }
        expression = if (expression.startsWith("-(") && expression.endsWith(")")) {
            expression.substring(2, expression.length - 1)
        } else if (expression.startsWith("-") && expression.drop(1).all { it.isDigit() || it == '.' }) {
            expression.drop(1)
        } else if (expression.all { it.isDigit() || it == '.' }) {
            "-$expression"
        } else {
            "-($expression)"
        }
    }

    fun evaluateNow() {
        if (expression.isBlank()) return
        when (val res = CalculatorEngine.evaluate(expression, isDegree)) {
            is CalculatorEngine.EvalResult.Success -> {
                if (res.formatted != expression) {
                    history.add(0, CalcHistoryItem(expression, res.formatted))
                    if (history.size > 30) history.removeAt(history.lastIndex)
                    AppSettingsStore.saveCalcHistory(
                        context,
                        history.map { it.expression to it.result }
                    )
                }
                expression = res.formatted
                errorText = null
            }
            is CalculatorEngine.EvalResult.Error -> {
                errorText = res.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        // Top mode bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Simple / Scientific segmented toggle
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    ModeChip(
                        text = "Simple",
                        selected = !isScientific,
                        onClick = { isScientific = false }
                    )
                    ModeChip(
                        text = "Scientific",
                        selected = isScientific,
                        onClick = { isScientific = true }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isScientific) {
                    FilledTonalButton(
                        onClick = { isDegree = !isDegree },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text(if (isDegree) "DEG" else "RAD", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                TextButton(
                    onClick = { showHistory = !showHistory },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text(
                        if (showHistory) "Keypad" else "History (${history.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        // Display Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(if (showHistory) 0.25f else 0.28f),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.End
            ) {
                val exprScroll = rememberScrollState()
                LaunchedEffect(expression) {
                    exprScroll.animateScrollTo(exprScroll.maxValue)
                }
                Text(
                    text = expression.ifEmpty { "0" },
                    fontSize = if (expression.length > 16) 26.sp else 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(exprScroll)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = errorText ?: if (livePreview.isNotEmpty() && livePreview != expression) "= $livePreview" else "",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (errorText != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (showHistory) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.75f),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                if (history.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            "No calculation history yet",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Recent Calculations", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            TextButton(onClick = {
                                history.clear()
                                AppSettingsStore.saveCalcHistory(context, emptyList())
                            }) {
                                Text("Clear", color = MaterialTheme.colorScheme.error)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(history) { item ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            expression = item.result
                                            errorText = null
                                            showHistory = false
                                        },
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.End
                                    ) {
                                        Text(
                                            item.expression,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            "= ${item.result}",
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.72f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Scientific keypad rows
                AnimatedVisibility(visible = isScientific) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val sciRow1 = listOf(
                            CalcKey(if (isInverse) "INV*" else "INV", CalcBtnStyle.SCIENTIFIC) { isInverse = !isInverse },
                            CalcKey(if (isInverse) "sin⁻¹" else "sin", CalcBtnStyle.SCIENTIFIC) {
                                appendToken(if (isInverse) "asin(" else "sin(")
                            },
                            CalcKey(if (isInverse) "cos⁻¹" else "cos", CalcBtnStyle.SCIENTIFIC) {
                                appendToken(if (isInverse) "acos(" else "cos(")
                            },
                            CalcKey(if (isInverse) "tan⁻¹" else "tan", CalcBtnStyle.SCIENTIFIC) {
                                appendToken(if (isInverse) "atan(" else "tan(")
                            },
                            CalcKey("π", CalcBtnStyle.SCIENTIFIC) { appendToken("π") }
                        )
                        val sciRow2 = listOf(
                            CalcKey(if (isInverse) "eˣ" else "ln", CalcBtnStyle.SCIENTIFIC) {
                                appendToken(if (isInverse) "e^(" else "ln(")
                            },
                            CalcKey(if (isInverse) "10ˣ" else "log", CalcBtnStyle.SCIENTIFIC) {
                                appendToken(if (isInverse) "10^(" else "log(")
                            },
                            CalcKey("√", CalcBtnStyle.SCIENTIFIC) { appendToken("√(") },
                            CalcKey("xʸ", CalcBtnStyle.SCIENTIFIC) { appendOperator("^") },
                            CalcKey("e", CalcBtnStyle.SCIENTIFIC) { appendToken("e") }
                        )
                        val sciRow3 = listOf(
                            CalcKey("(", CalcBtnStyle.SCIENTIFIC) { appendToken("(") },
                            CalcKey(")", CalcBtnStyle.SCIENTIFIC) { appendToken(")") },
                            CalcKey("x²", CalcBtnStyle.SCIENTIFIC) { appendToken("^2") },
                            CalcKey("n!", CalcBtnStyle.SCIENTIFIC) { appendToken("!") },
                            CalcKey("|x|", CalcBtnStyle.SCIENTIFIC) { appendToken("abs(") }
                        )
                        KeyRow(sciRow1, modifier = Modifier.height(42.dp))
                        KeyRow(sciRow2, modifier = Modifier.height(42.dp))
                        KeyRow(sciRow3, modifier = Modifier.height(42.dp))
                    }
                }

                // Standard keypad rows
                val rows = listOf(
                    listOf(
                        CalcKey("C", CalcBtnStyle.ACTION) { clearAll() },
                        CalcKey("⌫", CalcBtnStyle.ACTION) { backspace() },
                        CalcKey("%", CalcBtnStyle.ACTION) { appendToken("%") },
                        CalcKey("÷", CalcBtnStyle.OPERATOR) { appendOperator("÷") }
                    ),
                    listOf(
                        CalcKey("7", CalcBtnStyle.DIGIT) { appendToken("7") },
                        CalcKey("8", CalcBtnStyle.DIGIT) { appendToken("8") },
                        CalcKey("9", CalcBtnStyle.DIGIT) { appendToken("9") },
                        CalcKey("×", CalcBtnStyle.OPERATOR) { appendOperator("×") }
                    ),
                    listOf(
                        CalcKey("4", CalcBtnStyle.DIGIT) { appendToken("4") },
                        CalcKey("5", CalcBtnStyle.DIGIT) { appendToken("5") },
                        CalcKey("6", CalcBtnStyle.DIGIT) { appendToken("6") },
                        CalcKey("−", CalcBtnStyle.OPERATOR) { appendOperator("-") }
                    ),
                    listOf(
                        CalcKey("1", CalcBtnStyle.DIGIT) { appendToken("1") },
                        CalcKey("2", CalcBtnStyle.DIGIT) { appendToken("2") },
                        CalcKey("3", CalcBtnStyle.DIGIT) { appendToken("3") },
                        CalcKey("+", CalcBtnStyle.OPERATOR) { appendOperator("+") }
                    ),
                    listOf(
                        CalcKey("+/−", CalcBtnStyle.DIGIT) { toggleSign() },
                        CalcKey("0", CalcBtnStyle.DIGIT) { appendToken("0") },
                        CalcKey(".", CalcBtnStyle.DIGIT) { appendToken(".") },
                        CalcKey("=", CalcBtnStyle.EQUALS) { evaluateNow() }
                    )
                )

                rows.forEach { row ->
                    KeyRow(row, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ModeChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        modifier = Modifier.clickable(onClick = onClick)
    ) {
        Text(
            text = text,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun KeyRow(keys: List<CalcKey>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        keys.forEach { key ->
            val containerColor = when (key.style) {
                CalcBtnStyle.DIGIT -> MaterialTheme.colorScheme.surface
                CalcBtnStyle.OPERATOR -> MaterialTheme.colorScheme.primaryContainer
                CalcBtnStyle.ACTION -> MaterialTheme.colorScheme.surfaceVariant
                CalcBtnStyle.EQUALS -> MaterialTheme.colorScheme.primary
                CalcBtnStyle.SCIENTIFIC -> MaterialTheme.colorScheme.secondaryContainer
            }
            val contentColor = when (key.style) {
                CalcBtnStyle.DIGIT -> MaterialTheme.colorScheme.onSurface
                CalcBtnStyle.OPERATOR -> MaterialTheme.colorScheme.onPrimaryContainer
                CalcBtnStyle.ACTION -> MaterialTheme.colorScheme.onSurfaceVariant
                CalcBtnStyle.EQUALS -> MaterialTheme.colorScheme.onPrimary
                CalcBtnStyle.SCIENTIFIC -> MaterialTheme.colorScheme.onSecondaryContainer
            }
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(onClick = key.onClick),
                shape = RoundedCornerShape(14.dp),
                color = containerColor,
                tonalElevation = if (key.style == CalcBtnStyle.DIGIT) 1.dp else 0.dp
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = key.label,
                        color = contentColor,
                        fontSize = if (key.style == CalcBtnStyle.SCIENTIFIC) 14.sp else 20.sp,
                        fontWeight = if (key.style == CalcBtnStyle.DIGIT) FontWeight.Medium else FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
