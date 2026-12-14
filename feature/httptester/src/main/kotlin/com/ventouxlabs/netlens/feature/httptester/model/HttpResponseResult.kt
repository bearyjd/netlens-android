package com.ventouxlabs.netlens.feature.httptester.model

data class HttpResponseResult(
    val statusCode: Int,
    val statusDescription: String,
    val headers: Map<String, List<String>>,
    val body: String,
    val latencyMs: Long,
    val contentLength: Long?,
    /** Length of the body as received, before unsafe characters were removed from [body]. */
    val receivedChars: Int = body.length,
)
