package com.softstream.chatbot.service;

import com.axelor.auth.AuthUtils;
import com.axelor.meta.MetaFiles;
import com.axelor.meta.db.MetaFile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Inject;
import com.google.inject.Singleton;
import com.softstream.chatbot.db.ChatBotConfig;
import com.softstream.chatbot.db.repo.ChatBotConfigRepository;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Analyse d'un justificatif (ticket, facture) par l'agent IA : {@code POST /api/v1/expenses/scan}
 * (multipart). Le serveur Axelor appelle l'agent directement sur le réseau Docker : la clé API
 * n'est jamais envoyée au navigateur. L'agent ne crée rien (create=false) : il renvoie un brouillon.
 */
@Singleton
public class ExpenseScanService {

  private static final Logger LOG = LoggerFactory.getLogger(ExpenseScanService.class);

  private static final String DEFAULT_BASE_URL = "http://n2f-agent-ai:3001";
  private static final String SCAN_ENDPOINT = "/api/v1/expenses/scan";
  private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration READ_TIMEOUT = Duration.ofSeconds(120);

  private static final Map<String, String> MIME_BY_EXTENSION =
      Map.of(
          "png", "image/png",
          "jpg", "image/jpeg",
          "jpeg", "image/jpeg",
          "webp", "image/webp",
          "pdf", "application/pdf");

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final HttpClient HTTP =
      HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();

  @Inject private ChatBotConfigRepository configRepo;

  /**
   * @return le noeud {@code draft} renvoyé par l'agent
   * @throws IllegalArgumentException fichier non analysable (message affichable à l'utilisateur)
   * @throws IllegalStateException agent indisponible ou mal configuré (message affichable)
   */
  public JsonNode scan(MetaFile metaFile, Long employeeId, Long expenseProductId, Long expenseId) {
    if (AuthUtils.getUser() == null) {
      throw new IllegalStateException("Utilisateur non authentifié.");
    }

    ChatBotConfig cfg = configRepo.all().filter("self.active = true").fetchOne();
    if (cfg == null) {
      throw new IllegalStateException("Aucune configuration ChatBot active.");
    }
    String apiKey = resolveApiKey(cfg);
    if (apiKey == null) {
      throw new IllegalStateException(
          "Clé API de l'agent manquante (champ « Clé API » de la configuration ou AGENT_API_KEY).");
    }

    String fileName = metaFile.getFileName() != null ? metaFile.getFileName() : "justificatif";
    String mime = mimeOf(fileName);
    byte[] bytes = readFile(metaFile);

    String boundary = "----n2f" + UUID.randomUUID();
    byte[] body = buildMultipart(boundary, fileName, mime, bytes, employeeId, expenseProductId, expenseId);

    try {
      HttpRequest request =
          HttpRequest.newBuilder(URI.create(resolveBaseUrl(cfg) + SCAN_ENDPOINT))
              .timeout(READ_TIMEOUT)
              .header("Content-Type", "multipart/form-data; boundary=" + boundary)
              .header("Accept", "application/json")
              .header("X-API-Key", apiKey)
              .POST(HttpRequest.BodyPublishers.ofByteArray(body))
              .build();

      HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
      int status = response.statusCode();
      if (status < 200 || status >= 300) {
        LOG.warn("Scan IA : HTTP {} - {}", status, abbreviate(response.body()));
        throw new IllegalStateException(errorMessageFor(status));
      }

      JsonNode draft = MAPPER.readTree(response.body()).path("draft");
      if (draft.isMissingNode() || draft.isNull()) {
        throw new IllegalStateException("Réponse de l'agent invalide : aucun brouillon reçu.");
      }
      return draft;

    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Analyse interrompue.");
    } catch (java.net.http.HttpTimeoutException e) {
      throw new IllegalStateException("L'analyse a pris trop de temps. Réessayez avec une image plus légère.");
    } catch (IOException e) {
      LOG.error("Agent IA injoignable", e);
      throw new IllegalStateException("Agent IA injoignable. Vérifiez l'URL du service.");
    }
  }

  // ------------------------------------------------------------------

  private byte[] readFile(MetaFile metaFile) {
    try {
      Path path = MetaFiles.getPath(metaFile);
      if (!Files.isReadable(path)) {
        throw new IllegalArgumentException("Le justificatif est introuvable sur le serveur.");
      }
      if (Files.size(path) > MAX_FILE_BYTES) {
        throw new IllegalArgumentException("Justificatif trop volumineux (10 Mo maximum).");
      }
      return Files.readAllBytes(path);
    } catch (IOException e) {
      LOG.error("Lecture du justificatif impossible", e);
      throw new IllegalStateException("Lecture du justificatif impossible.");
    }
  }

  private String mimeOf(String fileName) {
    int dot = fileName.lastIndexOf('.');
    String ext = dot >= 0 ? fileName.substring(dot + 1).toLowerCase(Locale.ROOT) : "";
    String mime = MIME_BY_EXTENSION.get(ext);
    if (mime == null) {
      throw new IllegalArgumentException(
          "Format non pris en charge : utilisez une image (PNG, JPG, WEBP) ou un PDF.");
    }
    return mime;
  }

  private byte[] buildMultipart(
      String boundary,
      String fileName,
      String mime,
      byte[] bytes,
      Long employeeId,
      Long expenseProductId,
      Long expenseId) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length + 1024);
      field(out, boundary, "create", "false");
      field(out, boundary, "confirm", "false");
      if (employeeId != null) field(out, boundary, "employeeId", String.valueOf(employeeId));
      if (expenseProductId != null)
        field(out, boundary, "expenseProductId", String.valueOf(expenseProductId));
      if (expenseId != null) field(out, boundary, "expenseId", String.valueOf(expenseId));

      String safeName = fileName.replaceAll("[\"\\r\\n]", "_");
      write(
          out,
          "--" + boundary + "\r\n"
              + "Content-Disposition: form-data; name=\"file\"; filename=\"" + safeName + "\"\r\n"
              + "Content-Type: " + mime + "\r\n\r\n");
      out.write(bytes);
      write(out, "\r\n--" + boundary + "--\r\n");
      return out.toByteArray();
    } catch (IOException e) {
      throw new IllegalStateException("Préparation de la requête impossible.");
    }
  }

  private void field(ByteArrayOutputStream out, String boundary, String name, String value)
      throws IOException {
    write(
        out,
        "--" + boundary + "\r\n"
            + "Content-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
            + value + "\r\n");
  }

  private void write(ByteArrayOutputStream out, String text) throws IOException {
    out.write(text.getBytes(StandardCharsets.UTF_8));
  }

  private String resolveBaseUrl(ChatBotConfig cfg) {
    String base =
        cfg.getAgentAiServiceUrl() != null && !cfg.getAgentAiServiceUrl().isBlank()
            ? cfg.getAgentAiServiceUrl().trim()
            : DEFAULT_BASE_URL;
    return base.replaceAll("/+$", "");
  }

  private String resolveApiKey(ChatBotConfig cfg) {
    if (cfg.getApiKey() != null && !cfg.getApiKey().isBlank()) {
      return cfg.getApiKey().trim();
    }
    String env = System.getenv("AGENT_API_KEY");
    return env != null && !env.isBlank() ? env.trim() : null;
  }

  private String errorMessageFor(int status) {
    switch (status) {
      case 400:
      case 415:
      case 422:
        return "L'agent n'a pas pu lire ce justificatif. Essayez une photo plus nette.";
      case 401:
      case 403:
        return "Accès refusé par l'agent : vérifiez la clé API.";
      case 404:
        return "Service de scan introuvable : vérifiez l'URL de l'agent.";
      case 429:
        return "Limite du service d'IA atteinte. Réessayez dans une minute.";
      default:
        return "L'agent a répondu par une erreur (HTTP " + status + ").";
    }
  }

  private String abbreviate(String s) {
    if (s == null) return "";
    return s.length() > 500 ? s.substring(0, 500) + "…" : s;
  }
}
