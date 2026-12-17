package com.softstream.web;

import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.db.Product;
import com.axelor.apps.base.db.repo.CurrencyRepository;
import com.axelor.apps.base.db.repo.ProductRepository;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.db.JPA;
import com.axelor.db.Model;
import com.axelor.db.mapper.Mapper;
import com.axelor.db.mapper.Property;
import com.axelor.inject.Beans;
import com.axelor.meta.db.MetaFile;
import com.axelor.meta.db.repo.MetaFileRepository;
import com.axelor.rpc.ActionRequest;
import com.axelor.rpc.ActionResponse;
import com.axelor.rpc.Context;
import com.fasterxml.jackson.databind.JsonNode;
import com.softstream.service.ExpenseScanService;
import com.softstream.service.ReceiptMatcher;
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

      LOG.info(
          "Scan IA : category='{}', paymentMethod='{}', currency='{}'",
          text(draft, "category"),
          text(draft, "paymentMethod"),
          text(draft, "currency"));
      List<String> unmatched =
          fill(response, draft, productId == null, idOf(ctx, "paymentMode") == null);
      response.setNotify(summary(draft, unmatched));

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

  private List<String> fill(
      ActionResponse response, JsonNode draft, boolean productEmpty, boolean paymentEmpty) {
    List<String> unmatched = new ArrayList<>();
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

    // Identifiants Axelor resolus par l'agent ; rapprochement local seulement en solution de repli
    String category = text(draft, "category");
    if (productEmpty && (category != null || longValue(draft, "expenseProductId") != null)) {
      Product product = null;
      Long productId = longValue(draft, "expenseProductId");
      if (productId != null) {
        product = Beans.get(ProductRepository.class).find(productId);
      }
      if (product == null && category != null) {
        List<Product> products =
            Beans.get(ProductRepository.class).all().filter("self.expense = true").fetch();
        product =
            ReceiptMatcher.matchCategory(category, products, p -> p.getName() + " " + p.getCode());
      }
      if (product != null) {
        response.setValue("expenseProduct", product);
      } else if (category != null) {
        unmatched.add("type de frais « " + category + " »");
      }
    }

    String payment = text(draft, "paymentMethod");
    if (paymentEmpty && (payment != null || longValue(draft, "paymentModeId") != null)) {
      Model mode = resolvePaymentMode(longValue(draft, "paymentModeId"), payment);
      if (mode != null) {
        response.setValue("paymentMode", mode);
      } else if (payment != null) {
        unmatched.add("mode de paiement « " + payment + " »");
      }
    }

    String comment = comment(draft);
    if (comment != null) response.setValue("comments", comment);
    return unmatched;
  }

  /**
   * Le champ paymentMode de la ligne peut pointer vers l'entité standard (PaymentMode) ou une entité
   * personnalisée : on lit sa cible par réflexion Axelor plutôt que de la supposer.
   */
  @SuppressWarnings("unchecked")
  private Model resolvePaymentMode(Long agentId, String payment) {
    Property property = Mapper.of(ExpenseLine.class).getProperty("paymentMode");
    if (property == null
        || property.getTarget() == null
        || !Model.class.isAssignableFrom(property.getTarget())) {
      return null;
    }
    Class<? extends Model> target = (Class<? extends Model>) property.getTarget();
    if (agentId != null) {
      Model byId = findById(target, agentId);
      if (byId != null) {
        return byId;
      }
    }
    if (payment == null) {
      return null;
    }
    Mapper mapper = Mapper.of(target);
    List<Model> modes = new ArrayList<>(fetchAll(target));
    return ReceiptMatcher.matchPayment(
        payment, modes, m -> field(mapper, m, "name") + " " + field(mapper, m, "code"));
  }

  private <T extends Model> T findById(Class<T> type, Long id) {
    return JPA.find(type, id);
  }

  private <T extends Model> List<T> fetchAll(Class<T> type) {
    return JPA.all(type).fetch();
  }

  private String field(Mapper mapper, Object bean, String name) {
    if (mapper.getProperty(name) == null) return "";
    Object value = mapper.get(bean, name);
    return value == null ? "" : value.toString();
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

  private String summary(JsonNode draft, List<String> unmatched) {
    StringBuilder sb = new StringBuilder("Scan IA terminé");
    if (draft.hasNonNull("confidence")) {
      sb.append(" (confiance ").append(Math.round(draft.get("confidence").asDouble() * 100)).append(" %)");
    }
    sb.append(" : vérifiez les champs avant de valider.");
    if (!unmatched.isEmpty()) {
      sb.append("\nNon reconnu, à choisir manuellement : ").append(String.join(", ", unmatched));
    }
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

  private Long longValue(JsonNode node, String key) {
    JsonNode v = node.path(key);
    if (v.isMissingNode() || v.isNull()) return null;
    long id = v.asLong(0);
    return id > 0 ? id : null;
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