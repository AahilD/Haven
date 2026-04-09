package com.haven.app.data.model

import java.util.Date

data class NewsArticle(
    val title: String,
    val description: String?,
    val url: String,
    val source: String?,
    val publishedAt: Date?
)
