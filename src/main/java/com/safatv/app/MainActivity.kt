private fun callWorkerTranslate(
    input: String,
    apiKey: String
): String {
    val connection =
        URL("$WORKER_URL/translate")
            .openConnection() as HttpURLConnection

    connection.requestMethod = "POST"
    connection.connectTimeout = 20000
    connection.readTimeout = 90000
    connection.doOutput = true

    connection.setRequestProperty(
        "Content-Type",
        "application/json; charset=UTF-8"
    )

    try {
        val body = JSONObject()
            .put("text", input)
            .put("api_key", apiKey)

        connection.outputStream.use {
            it.write(body.toString().toByteArray(Charsets.UTF_8))
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream
        }

        val response = stream
            ?.bufferedReader(Charsets.UTF_8)
            ?.use { it.readText() }
            ?: throw Exception("پاسخ سرور خالی است")

        val result = JSONObject(response)

        if (code !in 200..299 || !result.optBoolean("success")) {
            throw Exception(
                result.optString("error", "ترجمه ناموفق بود")
            )
        }

        return result.getString("translated_text")

    } finally {
        connection.disconnect()
    }
}
