package com.haven.app.di

import com.haven.app.BuildConfig
import com.haven.app.data.remote.claude.ClaudeApi
import com.haven.app.data.remote.gemini.GeminiApi
import com.haven.app.data.remote.stocks.StocksApi
import com.haven.app.data.remote.weather.WeatherApi
import com.haven.app.data.remote.websearch.WebSearchApi
import com.haven.app.data.remote.wiki.WikipediaApi
import com.haven.app.util.ApiConstants
import com.haven.app.util.KeystoreHelper
import com.haven.app.util.Keys
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    @Provides
    @Singleton
    fun provideOkHttp(): OkHttpClient = OkHttpClient.Builder().build()

    @Provides
    @Singleton
    @Named("weather")
    fun provideWeatherOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val original = chain.request()
            val url = original.url.newBuilder()
                .addQueryParameter("appid", BuildConfig.WEATHER_API_KEY)
                .build()
            chain.proceed(original.newBuilder().url(url).build())
        }
        .build()

    @Provides
    @Singleton
    @Named("weather")
    fun provideWeatherRetrofit(@Named("weather") okHttp: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl(ApiConstants.WEATHER_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideWeatherApi(@Named("weather") retrofit: Retrofit): WeatherApi =
        retrofit.create(WeatherApi::class.java)

    @Provides
    @Singleton
    @Named("stocks")
    fun provideStocksRetrofit(okHttp: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl(ApiConstants.STOCKS_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideStocksApi(@Named("stocks") retrofit: Retrofit): StocksApi =
        retrofit.create(StocksApi::class.java)

    @Provides
    @Singleton
    @Named("claude")
    fun provideClaudeOkHttp(keystoreHelper: KeystoreHelper): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .addHeader("x-api-key", keystoreHelper.get(Keys.CLAUDE).orEmpty())
                .addHeader("content-type", "application/json")
                .build()
            chain.proceed(request)
        }
        .build()

    @Provides
    @Singleton
    @Named("claude")
    fun provideClaudeRetrofit(@Named("claude") okHttp: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl(ApiConstants.CLAUDE_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideClaudeApi(@Named("claude") retrofit: Retrofit): ClaudeApi =
        retrofit.create(ClaudeApi::class.java)

    @Provides
    @Singleton
    @Named("gemini")
    fun provideGeminiOkHttp(keystoreHelper: KeystoreHelper): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .addHeader("x-goog-api-key", keystoreHelper.get(Keys.GEMINI).orEmpty())
                .build()
            chain.proceed(request)
        }
        .build()

    @Provides
    @Singleton
    @Named("gemini")
    fun provideGeminiRetrofit(@Named("gemini") okHttp: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl(ApiConstants.GEMINI_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideGeminiApi(@Named("gemini") retrofit: Retrofit): GeminiApi =
        retrofit.create(GeminiApi::class.java)

    @Provides
    @Singleton
    @Named("websearch")
    fun provideWebSearchOkHttp(keystoreHelper: KeystoreHelper): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            // Brave authenticates with a header token; Accept is required or it 406s.
            val request = chain.request().newBuilder()
                .addHeader("X-Subscription-Token", keystoreHelper.get(Keys.BRAVE_SEARCH_API_KEY).orEmpty())
                .addHeader("Accept", "application/json")
                .build()
            chain.proceed(request)
        }
        .build()

    @Provides
    @Singleton
    @Named("websearch")
    fun provideWebSearchRetrofit(@Named("websearch") okHttp: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl(ApiConstants.BRAVE_SEARCH_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideWebSearchApi(@Named("websearch") retrofit: Retrofit): WebSearchApi =
        retrofit.create(WebSearchApi::class.java)

    @Provides
    @Singleton
    @Named("wiki")
    fun provideWikiOkHttp(): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor { chain ->
            // Wikipedia asks API clients to identify themselves; anonymous clients get throttled.
            val request = chain.request().newBuilder()
                .addHeader("User-Agent", "HavenApp/1.0 (personal dashboard; on-device assistant)")
                .build()
            chain.proceed(request)
        }
        .build()

    @Provides
    @Singleton
    @Named("wiki")
    fun provideWikiRetrofit(@Named("wiki") okHttp: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl(ApiConstants.WIKIPEDIA_BASE_URL)
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun provideWikipediaApi(@Named("wiki") retrofit: Retrofit): WikipediaApi =
        retrofit.create(WikipediaApi::class.java)
}
