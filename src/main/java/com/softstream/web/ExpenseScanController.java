package com.softstream.web;

import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.db.Product;
import com.axelor.apps.base.db.repo.CurrencyRepository;
import com.axelor.apps.base.db.repo.ProductRepository;
import com.axelor.db.Model;
import com.axelor.inject.Beans;
import com.axelor.meta.db.MetaFile;
import com.axelor.meta.db.repo.MetaFileRepository;
import com.axelor.rpc.ActionRequest;
import com.axelor.rpc.ActionResponse;
import com.axelor.rpc.Context;
import com.fasterxml.jackson.databind.JsonNode;
import com.softstream.service.ExpenseScanService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Bouton « Scan IA » du formulaire {@code expense-line-form} : envoie le justificatif à l'agent IA
 * et pré-remplit la ligne de note de frais. Rien n'est enregistré : l'utilisateur relit, corrige
 * puis valide avec « Ok ».
 */
public class ExpenseScanController {

  private static final Logger LOG = LoggerFactory.getLogger(ExpenseScanController.class);

  /**
   * Le champ « Taux TVA » du formulaire est-il une fraction (0,19) plutôt qu'un pourcentage (19) ?
   * L'agent renvoie un pourcentage.
   */
  private static final boolean TAX_RATE_AS_FRACTION = false;

  public void scan(ActionRequest request, ActionResponse response) {
    Context ctx = request.getContext();
    try {
      Long fileId = idOf(ctx, "justificationMetaFile");
      if (fileId == null) {
        response.setError("Joignez d'abord un justificatif (image ou PDF) dans le champ « Justification ».");
        return;
      }
      MetaFile file = Beans.get(MetaFileRepository.class).find(fileId);
      if (file == null) {
        response.setError("Justificatif introuvable : rechargez le fichier.");
        return;
      }

      Long productId = idOf(ctx, "expenseProduct");
      JsonNode draft =
          Beans.get(ExpenseScanService.class)
              .scan(
                  file,
                  idOf(ctx, "employee"),
                  productId,
                  idOf(ctx, "expense"));

      fill(response, draft, productId == null);
      response.setNotify(summary(draft));

    } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
      response.setError(e.getMessage());
    } catch (Exception e) {
      LOG.error("Erreur du scan IA", e);
      response.setError("Erreur inattendue pendant l'analyse. Consultez les journaux du serveur.");
    }
  }

  // ------------------------------------------------------------------

  /** Lit un identifiant dans le contexte : champ « $nom » ou « nom » ; entité, objet {id} ou valeur simple. */
  @SuppressWarnings("unchecked")
  private static Long idOf(Context ctx, String name) {
    Object value = ctx.get("$" + name);
    if (value == null) {
      value = ctx.get(name);
    }
    if (value == null) {
      return null;
    }
    // Champ relationnel : le contexte Axelor fournit l'entité (MetaFile, Product, Employee...)
    if (value instanceof Model) {
      return ((Model) value).getId();
    }
    // ... ou un objet JSON {id: ...} selon le contexte
    if (value instanceof Map) {
      Object id = ((Map<String, Object>) value).get("id");
      return id == null ? null : Long.valueOf(id.toString());
    }
    // ... ou un identifiant simple
    if (value instanceof Number) {
      return ((Number) value).longValue();
    }
    String text = value.toString().trim();
    return text.matches("\\d+") ? Long.valueOf(text) : null;
  }

  private void fill(ActionResponse response, JsonNode draft, boolean productEmpty) {
    LocalDate date = date(draft, "expenseDate");
    if (date != null) response.setValue("expenseDate", date);

    BigDecimal total = decimal(draft, "totalAmount");
    BigDecimal tax = decimal(draft, "taxAmount");
    BigDecimal untaxed = decimal(draft, "untaxedAmount");
    BigDecimal rate = decimal(draft, "taxRate");

    if (untaxed == null && total != null && tax != null) {
      untaxed = total.subtract(tax);
    }
    if (total != null) response.setValue("totalAmount", total);
    if (tax != null) response.setValue("totalTax", tax);
    if (untaxed != null) response.setValue("untaxedAmount", untaxed);
    if (rate != null) {
      response.setValue(
          "taxRate", TAX_RATE_AS_FRACTION ? rate.divide(new BigDecimal("100"), 10, RoundingMode.HALF_UP) : rate);
    }

    String code = text(draft, "currency");
    if (code != null) {
      Currency currency =
          Beans.get(CurrencyRepository.class)
              .all()
              .filter("self.codeISO = :c OR self.code = :c")
              .bind("c", code.toUpperCase())
              .fetchOne();
      if (currency != null) response.setValue("currency", currency);
    }

    String category = text(draft, "category");
    if (productEmpty && category != null) {
      Product product =
          Beans.get(ProductRepository.class)
              .all()
              .filter("self.expense = true AND LOWER(self.name) LIKE LOWER(:q)")
              .bind("q", "%" + category + "%")
              .fetchOne();
      if (product != null) response.setValue("expenseProduct", product);
    }

    String comment = comment(draft);
    if (comment != null) response.setValue("comments", comment);
  }

  private String comment(JsonNode draft) {
    List<String> parts = new ArrayList<>();
    String merchant = text(draft, "merchantName");
    String city = text(draft, "merchantCity");
    String description = text(draft, "description");
    String invoice = text(draft, "invoiceNumber");
    if (merchant != null) parts.add(city != null ? merchant + " (" + city + ")" : merchant);
    if (description != null) parts.add(description);
    if (invoice != null) parts.add("N° " + invoice);
    return parts.isEmpty() ? null : String.join(" - ", parts);
  }

  private String summary(JsonNode draft) {
    StringBuilder sb = new StringBuilder("Scan IA terminé");
    if (draft.hasNonNull("confidence")) {
      sb.append(" (confiance ").append(Math.round(draft.get("confidence").asDouble() * 100)).append(" %)");
    }
    sb.append(" : vérifiez les champs avant de valider.");
    appendList(sb, "À compléter", draft.path("missingFields"));
    appendList(sb, "Contrôles", draft.path("validationWarnings"));
    appendList(sb, "Politique de frais", draft.path("policyWarnings"));
    return sb.toString();
  }

  private void appendList(StringBuilder sb, String label, JsonNode array) {
    if (!array.isArray() || array.isEmpty()) return;
    List<String> items = new ArrayList<>();
    array.forEach(n -> items.add(n.asText()));
    sb.append("\n").append(label).append(" : ").append(String.join(", ", items));
  }

  private String text(JsonNode node, String key) {
    JsonNode v = node.path(key);
    if (v.isMissingNode() || v.isNull()) return null;
    String s = v.asText().trim();
    return s.isEmpty() ? null : s;
  }

  private BigDecimal decimal(JsonNode node, String key) {
    String s = text(node, key);
    if (s == null) return null;
    try {
      return new BigDecimal(s.replace(',', '.'));
    } catch (NumberFormatException e) {
      return null;
    }
  }

  private LocalDate date(JsonNode node, String key) {
    String s = text(node, key);
    if (s == null) return null;
    try {
      return LocalDate.parse(s);
    } catch (DateTimeParseException e) {
      return null;
    }
  }
}