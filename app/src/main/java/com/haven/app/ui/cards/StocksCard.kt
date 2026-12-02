package com.haven.app.ui.cards

import androidx.compose.animation.animateContentSize
import com.haven.app.ui.theme.CapsTitle
import com.haven.app.ui.theme.JetBrainsMono
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haven.app.data.model.Stock
import com.haven.app.ui.dashboard.StocksUiState

@Composable
fun StocksCard(
    state: StocksUiState,
    size: CardSize,
    onResize: (CardSize) -> Unit,
    // First of the optional parameters, per the Compose API guidelines, so a caller can pass a
    // modifier positionally without also having to supply editMode.
    modifier: Modifier = Modifier,
    editMode: Boolean = false
) {
    // Was a Card with 1.dp elevation and a bare animateContentSize() while every other card was a
    // Surface at 2.dp with an explicit spec — so it sat at a different height and resized on a
    // different curve. Now shares DashboardCard like the rest.
    DashboardCard(size = size, onResize = onResize, modifier = modifier, editMode = editMode) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                CapsTitle(
                    text = "Stocks",
                    modifier = Modifier.padding(start = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (state) {
                is StocksUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
                is StocksUiState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                is StocksUiState.Success -> {
                    if (state.stocks.isEmpty()) {
                        Text(
                            text = "No stocks added yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val visibleStocks = when (size) {
                            CardSize.SMALL  -> state.stocks.take(2)
                            CardSize.MEDIUM -> state.stocks.take(4)
                            CardSize.LARGE  -> state.stocks
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            visibleStocks.forEach { stock ->
                                StockRow(stock = stock, showChange = size != CardSize.SMALL)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StockRow(stock: Stock, showChange: Boolean) {
    val changePercent = stock.changePercent
    val isPositive = (changePercent ?: 0.0) >= 0.0

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stock.ticker,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showChange) {
                Text(
                    text = stock.name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (showChange && changePercent != null) {
                Icon(
                    imageVector = if (isPositive) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                    contentDescription = null,
                    tint = if (isPositive) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .size(16.dp)
                        .padding(end = 4.dp)
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (stock.price != null) "$%.2f".format(stock.price) else "--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Medium
                )
                if (showChange) {
                    Text(
                        text = if (changePercent != null) "%+.2f%%".format(changePercent) else "--",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (changePercent != null) {
                            if (isPositive) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
