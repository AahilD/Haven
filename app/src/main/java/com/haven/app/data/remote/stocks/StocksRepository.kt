package com.haven.app.data.remote.stocks

import com.haven.app.data.model.Stock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StocksRepository @Inject constructor(
    private val api: StocksApi
) {
    suspend fun getQuote(ticker: String, apiKey: String): Stock {
        val response = api.getSnapshot(ticker, apiKey)
        val snapshot = response.ticker
        val price    = snapshot?.day?.c
        val prevClose = snapshot?.prevDay?.c
        val change = if (price != null && prevClose != null) price - prevClose else null
        val changePercent = if (change != null && prevClose != null && prevClose != 0.0)
            (change / prevClose) * 100 else null
        return Stock(
            ticker        = ticker,
            name          = snapshot?.ticker ?: ticker,
            price         = price,
            change        = change,
            changePercent = changePercent
        )
    }
}
