package com.haven.app.ui.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haven.app.data.model.Stock

@Composable
fun StocksCard(
    stocks: List<Stock>,
    size: CardSize,
    onResize: (CardSize) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(300)),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column {
            when (size) {
                CardSize.SMALL  -> StocksSmall(stocks)
                CardSize.MEDIUM -> StocksMedium(stocks)
                CardSize.LARGE  -> StocksLarge(stocks)
            }
            ResizeHandle(currentSize = size, onResize = onResize)
        }
    }
}

// ── SMALL: top 2 tickers ──────────────────────────────────────────────────────

@Composable
private fun StocksSmall(stocks: List<Stock>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (stocks.isEmpty()) {
            Text(
                text = "No stocks saved",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            stocks.take(2).forEach { stock ->
                StockChip(stock)
            }
            if (stocks.size > 2) {
                Text(
                    text = "+${stocks.size - 2}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ── MEDIUM: full list ─────────────────────────────────────────────────────────

@Composable
private fun StocksMedium(stocks: List<Stock>) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "Stocks",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        if (stocks.isEmpty()) {
            Text(
                text = "No stocks saved. Ask Ghost to add some.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            stocks.forEach { stock ->
                StockRow(stock)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

// ── LARGE: list + placeholder sparkline label ─────────────────────────────────

@Composable
private fun StocksLarge(stocks: List<Stock>) {
    Column(modifier = Modifier.padding(16.dp)) {
        Text(
            text = "Stocks",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(10.dp))
        if (stocks.isEmpty()) {
            Text(
                text = "No stocks saved. Ask Ghost to add some.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            stocks.forEach { stock ->
                StockRow(stock, showChart = true)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

// ── Shared components ─────────────────────────────────────────────────────────

@Composable
private fun StockChip(stock: Stock) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stock.ticker,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (stock.price != null) "$${String.format("%.2f", stock.price)}" else "--",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (stock.changePercent != null)
                "${if (stock.changePercent >= 0) "+" else ""}${String.format("%.2f", stock.changePercent)}%"
            else "--",
            style = MaterialTheme.typography.labelSmall,
            color = if (stock.changePercent != null) changeColor(stock.changePercent)
                    else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StockRow(stock: Stock, showChart: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stock.ticker,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stock.name,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (showChart) {
            // Sparkline placeholder — replace with Canvas chart when data is available
            Text(
                text = "Chart",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(horizontal = 12.dp)
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (stock.price != null) "$${String.format("%.2f", stock.price)}" else "--",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = if (stock.changePercent != null)
                    "${if (stock.changePercent >= 0) "+" else ""}${String.format("%.2f", stock.changePercent)}%"
                else "--",
                style = MaterialTheme.typography.labelSmall,
                color = if (stock.changePercent != null) changeColor(stock.changePercent)
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun changeColor(percent: Double): Color =
    if (percent >= 0) Color(0xFF34A853) else Color(0xFFEA4335)
