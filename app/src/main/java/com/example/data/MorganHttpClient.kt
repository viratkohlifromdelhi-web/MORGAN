package com.example.data

import com.example.BuildConfig
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Shared OkHttp connection pool for all network helpers in the app.
 *
 * Derive call-specific clients with [base].newBuilder() so timeouts and redirect
 * policies stay tailored per feature while sockets, TLS sessions, and the
 * dispatcher thread pool are reused across requests.
 */
object MorganHttpClient {
    val base: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()
    }
}

/**
 * Single source of truth for Supabase endpoint and publishable key resolution.
 */
object SupabaseConfig {
    private const val DEFAULT_SUPABASE_URL = "https://tjzgdzsasqrqukgmacho.supabase.co"
    private const val DEFAULT_SUPABASE_PUBLISHABLE_KEY =
        "sb_publishable_GiLSel7MhyJbEk4JqFGGnQ_hWskzdod"
    private const val DEFAULT_PUSH_DISPATCH_URL =
        "$DEFAULT_SUPABASE_URL/functions/v1/send-push"

    fun url(): String {
        val raw = runCatching { BuildConfig.SUPABASE_URL }.getOrDefault("").trim().trimEnd('/')
        return if (raw.isBlank() || raw.contains("YOUR_", ignoreCase = true)) {
            DEFAULT_SUPABASE_URL
        } else {
            raw
        }
    }

    fun publishableKey(): String {
        val raw = runCatching { BuildConfig.SUPABASE_PUBLISHABLE_KEY }.getOrDefault("").trim()
        return if (raw.isBlank() || raw.contains("YOUR_", ignoreCase = true)) {
            DEFAULT_SUPABASE_PUBLISHABLE_KEY
        } else {
            raw
        }
    }

    fun pushDispatchUrl(): String {
        val raw = runCatching { BuildConfig.PUSH_DISPATCH_URL }.getOrDefault("").trim()
        return when {
            raw.isNotBlank() && !raw.contains("YOUR_", ignoreCase = true) -> raw
            else -> "${url()}/functions/v1/send-push".ifBlank { DEFAULT_PUSH_DISPATCH_URL }
        }
    }
}
