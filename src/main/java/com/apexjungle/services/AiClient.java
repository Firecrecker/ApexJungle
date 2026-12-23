package com.apexjungle.services;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.time.Duration;

/** Client per i servizi compatibili con l'API chat di OpenAI, come Groq, Gemini e Ollama. */
public class AiClient {

    private static final MediaType JSON = MediaType.get("application/json");
    /** Comprende i token di ragionamento del modello, non mostrati all'utente. */
    private static final int MAX_TOKENS = 1_500;

    private final OkHttpClient http = new OkHttpClient.Builder().callTimeout(Duration.ofSeconds(30))
            .readTimeout(Duration.ofSeconds(30)).build();
    private final HttpUrl url;
    private final String apiKey;
    private final String model;

    /** Risposta HTTP di errore. Non riporta il corpo, che potrebbe contenere il messaggio dell'utente. */
    static class HttpStatusException extends IOException {
        final int status;

        HttpStatusException(int status) {
            super("Il servizio di IA ha risposto con HTTP " + status);
            this.status = status;
        }
    }

    public AiClient(String baseUrl, String apiKey, String model) {
        this.url = HttpUrl.parse(baseUrl.replaceAll("/+$", "") + "/chat/completions");
        this.apiKey = apiKey;
        this.model = model;
    }

    boolean isConfigured() {
        return url != null && !apiKey.isBlank();
    }

    String complete(String instructions, String prompt) throws IOException {
        JsonArray messages = new JsonArray();
        messages.add(message("system", instructions));
        messages.add(message("user", prompt));
        JsonObject body = new JsonObject();
        body.addProperty("model", model);
        body.add("messages", messages);
        body.addProperty("max_completion_tokens", MAX_TOKENS);
        // Parametro accettato solo dai modelli con ragionamento.
        if (model.contains("gpt-oss")) body.addProperty("reasoning_effort", "low");

        Request request = new Request.Builder().url(url).header("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(body.toString(), JSON)).build();
        try (Response response = http.newCall(request).execute()) {
            if (!response.isSuccessful()) throw new HttpStatusException(response.code());
            return textOf(response.body().string());
        }
    }

    private static String textOf(String json) throws IOException {
        try {
            JsonElement content = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("choices")
                    .get(0).getAsJsonObject().getAsJsonObject("message").get("content");
            String text = content == null || content.isJsonNull() ? "" : content.getAsString().strip();
            if (!text.isEmpty()) return text;
        } catch (RuntimeException malformed) {
            throw new IOException("Risposta del servizio di IA non valida");
        }
        throw new IOException("Il servizio di IA ha restituito una risposta vuota");
    }

    private static JsonObject message(String role, String content) {
        JsonObject message = new JsonObject();
        message.addProperty("role", role);
        message.addProperty("content", content);
        return message;
    }
}
