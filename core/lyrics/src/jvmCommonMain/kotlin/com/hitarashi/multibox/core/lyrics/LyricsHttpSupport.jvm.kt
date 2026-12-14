package com.hitarashi.multibox.core.lyrics

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient

fun createKtorClientFromOkHttp(okHttpClient: OkHttpClient): HttpClient =
    HttpClient(OkHttp) {
        engine {
            preconfigured = okHttpClient
        }
    }
