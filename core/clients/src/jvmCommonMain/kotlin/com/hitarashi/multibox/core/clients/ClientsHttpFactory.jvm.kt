package com.hitarashi.multibox.core.clients

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.OkHttpClient

fun createClientsKtorHttpClient(okHttpClient: OkHttpClient): HttpClient =
    HttpClient(OkHttp) {
        engine {
            preconfigured = okHttpClient
        }
    }
