package app.capsa.feature.discover

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Client for downloads started in the Smart Browser. Cookies are looked up again for every redirect, because a header
 * set on the first request would be forwarded to whichever site it redirects to.
 */
internal fun browserHttpClient(cookiesFor: (url: String) -> String?): OkHttpClient =
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .addNetworkInterceptor { chain ->
            val request = chain.request().newBuilder().removeHeader("Cookie")
            cookiesFor(chain.request().url.toString())
                ?.takeIf { it.isNotBlank() }
                ?.let { request.header("Cookie", it) }
            chain.proceed(request.build())
        }
        .build()
