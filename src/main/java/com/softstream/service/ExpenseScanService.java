package com.softstream.service;

import com.axelor.auth.AuthUtils;
import com.axelor.meta.MetaFiles;
import com.axelor.meta.db.MetaFile;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.google.inject.Inject;
import com.google.inject.Provider;
import com.google.inject.Singleton;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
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
 * Analyse d'un justificatif par l'agent IA. La session Axelor de l'utilisateur courant est échangée
 * contre un jeton court ({@code POST /auth/exchange}), puis le fichier est envoyé à
 * {@code POST /api/receipts/scan} avec {@code Authorization: Bearer}. Aucune clé API.
 *
 * <p>Configuration : {@code AGENT_AI_URL} (optionnelle, défaut {@code http://n2f-agent-ai:3001}).
 */
@Singleton
public class ExpenseScanService {

  private static final Logger LOG = LoggerFactory.getLogger(ExpenseScanService.class);

  private static final String DEFAULT_BASE_URL = "http://n2f-agent-ai:3001";
  private static final String EXCHANGE_ENDPOINT = "/auth/exchange";
  private static final String SCAN_ENDPOINT = "/api/receipts/scan";
  private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
  private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
  private static final Duration EXCHANGE_TIMEOUT = Duration.ofSeconds(20);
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
      HttpClient.newBuilder()
          .version(HttpClient.Version.HTTP_1_1)
          .connectTimeout(CONNECT_TIMEOUT)
          .build();

  private final Provider<HttpServletRequest> requestProvider;

  @Inject
  public ExpenseScanService(Provider<HttpServletRequest> requestProvider) {
    this.requestProvider = requestProvider;
  }

  /**
   * Les identifiants sont conservés dans la signature pour les appelants existants ; le nouvel
   * endpoint ne reçoit que le fichier.
   *
   * @return le brouillon de dépense
   * @throws IllegalArgumentException fichier non analysable (message affichable à l'utilisateur)
   * @throws IllegalStateException agent indisponible ou session refusée (message affichable)
   */
  public JsonNode scan(MetaFile metaFile, Long employeeId, Long expenseProductId, Long expenseId) {
    if (AuthUtils.getUser() == null) {
      throw new IllegalStateException("Utilisateur non authentifié.");
    }

    String fileName = metaFile.getFileName() != null ? metaFile.getFileName() : "justificatif";
    String mime = mimeOf(fileName);
    byte[] bytes = readFile(metaFile);

    String boundary = "----n2f" + UUID.randomUUID();
    byte[] body = buildMultipart(boundary, fileName, mime, bytes);

    try {
      String token = exchangeSession();

      HttpRequest request =
          HttpRequest.newBuilder(URI.create(baseUrl() + SCAN_ENDPOINT))
              .timeout(READ_TIMEOUT)
              .header("Content-Type", "multipart/form-data; boundary=" + boundary)
              .header("Accept", "application/json")
              .header("Authorization", "Bearer " + token)
              .POST(HttpRequest.BodyPublishers.ofByteArray(body))
              .build();

      JsonNode data = MAPPER.readTree(send(request, "scan")).path("data");
      if (!data.isObject()) {
        throw new IllegalStateException("Réponse de l'agent invalide : aucune donnée reçue.");
      }
      return toDraft(data);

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

  /** Échange la session Axelor de la requête en cours contre un jeton de l'agent. */
  private String exchangeSession() throws IOException, InterruptedException {
    HttpServletRequest current = requestProvider.get();
    String cookies = current.getHeader("Cookie");
    String csrf = current.getHeader("X-CSRF-Token");
    if (csrf == null && current.getCookies() != null) {
      for (Cookie cookie : current.getCookies()) {
        if ("CSRF-TOKEN".equals(cookie.getName())) {
          csrf = cookie.getValue();
        }
      }
    }
    if (cookies == null || csrf == null) {
      throw new IllegalStateException("Session Axelor introuvable. Reconnectez-vous.");
    }

    HttpRequest request =
        HttpRequest.newBuilder(URI.create(baseUrl() + EXCHANGE_ENDPOINT))
            .timeout(EXCHANGE_TIMEOUT)
            .header("Accept", "application/json")
            .header("Cookie", cookies)
            .header("X-CSRF-Token", csrf)
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();

    String token = MAPPER.readTree(send(request, "échange de session")).path("access_token").asText("");
    if (token.isEmpty()) {
      throw new IllegalStateException("Réponse de l'agent invalide : jeton absent.");
    }
    return token;
  }

  private String send(HttpRequest request, String step) throws IOException, InterruptedException {
    HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
    int status = response.statusCode();
    if (status < 200 || status >= 300) {
      LOG.warn("Agent IA, {} : HTTP {} - {}", step, status, abbreviate(response.body()));
      throw new IllegalStateException(errorMessageFor(status, step));
    }
    return response.body();
  }

  /** Convertit le ReceiptForm de l'agent vers les noms de champs du brouillon. */
  private ObjectNode toDraft(JsonNode data) {
    ObjectNode draft = MAPPER.createObjectNode();
    copy(data, draft, "expenseDate", "date", "expenseDate");
    copy(data, draft, "totalAmount", "totalInclTax", "totalAmount");
    copy(data, draft, "taxRate", "taxRate");
    copy(data, draft, "currency", "currency");
    copy(data, draft, "paymentMethod", "paymentMethod");
    copy(data, draft, "description", "description");
    copy(data, draft, "merchantName", "merchant", "merchantName");
    copy(data, draft, "confidence", "confidence");
    return draft;
  }

  private void copy(JsonNode from, ObjectNode to, String target, String... sources) {
    for (String source : sources) {
      if (from.hasNonNull(source)) {
        to.set(target, from.get(source));
        return;
      }
    }
  }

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

  private byte[] buildMultipart(String boundary, String fileName, String mime, byte[] bytes) {
    try {
      ByteArrayOutputStream out = new ByteArrayOutputStream(bytes.length + 1024);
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

  private void write(ByteArrayOutputStream out, String text) throws IOException {
    out.write(text.getBytes(StandardCharsets.UTF_8));
  }

  private String baseUrl() {
    String value = System.getenv("AGENT_AI_URL");
    String base = value != null && !value.isBlank() ? value.trim() : DEFAULT_BASE_URL;
    return base.replaceAll("/+$", "");
  }

  private String errorMessageFor(int status, String step) {
    switch (status) {
      case 400:
      case 415:
      case 422:
        return "L'agent a rejeté la requête (" + step + ", HTTP " + status + ").";
      case 401:
      case 403:
        return "Accès refusé par l'agent (" + step + ", HTTP " + status + "). Reconnectez-vous.";
      case 404:
        return "Service introuvable (" + step + ") : vérifiez l'URL de l'agent.";
      case 429:
        return "Limite du service d'IA atteinte. Réessayez dans une minute.";
      default:
        return "L'agent a répondu par une erreur (" + step + ", HTTP " + status + ").";
    }
  }

  private String abbreviate(String s) {
    if (s == null) return "";
    return s.length() > 500 ? s.substring(0, 500) + "…" : s;
  }
}