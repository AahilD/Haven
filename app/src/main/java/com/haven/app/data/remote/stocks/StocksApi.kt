package com.haven.app.data.remote.stocks

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

// Massive (formerly Polygon.io)
interface StocksApi {
    @GET("v2/snapshot/locale/us/markets/stocks/tickers/{ticker}")
    suspend fun getSnapshot(
        @Path("ticker") ticker: String,
        @Query("apiKey") apiKey: String
    ): SnapshotResponse

    @GET("v3/reference/tickers")
    suspend fun searchTickers(
        @Query("search") query: String,
        @Query("apiKey") apiKey: String,
        @Query("limit") limit: Int = 10
    ): TickerSearchResponse
}

data class SnapshotResponse(val ticker: TickerSnapshot?) {
    data class TickerSnapshot(
        val ticker: String,
        val day: DayData?,
        val prevDay: DayData?
    ) {
        data class DayData(val c: Double, val o: Double)
    }
}

data class TickerSearchResponse(val results: List<TickerResult>?) {
    data class TickerResult(val ticker: String, val name: String)
}
