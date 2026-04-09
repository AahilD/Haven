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
        val price = snapshot?.day?.c ?: 0.0
        val prevClose = snapshot?.prevDay?.c ?: 0.0
        val change = price - prevClose
        val changePercent = if (prevClose != 0.0) (change / prevClose) * 100 else 0.0
        return Stock(
            ticker        = ticker,
            name          = ticker,
            price         = price,
            change        = change,
            changePercent = changePercent
        )
    }
}
