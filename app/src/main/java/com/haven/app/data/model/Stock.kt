package com.haven.app.data.model

data class Stock(
    val ticker: String,
    val name: String,
    val price: Double,
    val change: Double,
    val changePercent: Double
)
