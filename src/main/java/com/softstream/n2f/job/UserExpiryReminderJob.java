package com.softstream.n2f.job;

import com.axelor.auth.db.User;
import com.axelor.auth.db.repo.UserRepository;
import com.axelor.db.JPA;
import com.axelor.inject.Beans;
import com.axelor.message.db.Template;
import com.axelor.message.db.repo.TemplateRepository;
import com.axelor.message.service.TemplateMessageService;
import java.time.LocalDateTime;
import java.util.List;
import org.quartz.Job;
import org.quartz.JobDataMap;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Envoie un e-mail de rappel aux utilisateurs dont l'accès (User.expiresOn) expire dans les N prochains jours
 * (6 par défaut). Le contenu, l'objet et le destinataire viennent d'un modèle d'e-mail (Template) modifiable dans
 * l'interface ; l'envoi passe par le compte e-mail par défaut d'Axelor (Administration > Compte email).
 *
 * Un seul rappel par date d'expiration : User.expiryReminderSentFor mémorise la date déjà notifiée. Un jour de panne
 * ne fait perdre aucun rappel, et une prolongation de l'accès réarme le rappel.
 *
 * Paramètres du job (facultatifs) : days = 6, template = nom du modèle (défaut « Rappel expiration acces »).
 */
public class UserExpiryReminderJob implements Job {

  private static final Logger LOG = LoggerFactory.getLogger(UserExpiryReminderJob.class);
  private static final int DEFAULT_DAYS_BEFORE = 6;
  private static final String DEFAULT_TEMPLATE = "Rappel expiration acces";

  @Override
  public void execute(JobExecutionContext context) throws JobExecutionException {
    final JobDataMap data = context.getJobDetail().getJobDataMap();
    final int days = readDays(data);
    final String templateName = readString(data, "template", DEFAULT_TEMPLATE);

    final Template template =
        Beans.get(TemplateRepository.class)
            .all()
            .filter("self.name = :name")
            .bind("name", templateName)
            .fetchOne();
    if (template == null) {
      throw new JobExecutionException(
          "Modèle d'e-mail introuvable : « " + templateName + " » (Administration > Modèles).");
    }

    final LocalDateTime now = LocalDateTime.now();
    final LocalDateTime limit = now.plusDays(days);

    final List<User> users =
        Beans.get(UserRepository.class)
            .all()
            .filter(
                "self.expiresOn IS NOT NULL AND self.expiresOn > :now AND self.expiresOn <= :limit "
                    + "AND COALESCE(self.blocked, FALSE) = FALSE "
                    + "AND self.email IS NOT NULL AND self.email <> '' "
                    + "AND (self.expiryReminderSentFor IS NULL OR self.expiryReminderSentFor <> self.expiresOn)")
            .bind("now", now)
            .bind("limit", limit)
            .fetch();

    LOG.info("Rappel d'expiration : {} utilisateur(s) à notifier (expiration avant {})", users.size(), limit);

    final TemplateMessageService messages = Beans.get(TemplateMessageService.class);
    int sent = 0;
    for (User user : users) {
      try {
        messages.generateAndSendMessage(user, template);
        JPA.runInTransaction(() -> markNotified(user.getId()));
        sent++;
      } catch (Exception e) {
        // Un échec n'arrête pas les autres envois ; l'utilisateur sera retenté au prochain passage.
        LOG.error("Rappel d'expiration non envoyé à {} ({})", user.getCode(), user.getEmail(), e);
      }
    }
    LOG.info("Rappel d'expiration : {}/{} e-mail(s) envoyé(s)", sent, users.size());
  }

  private static int readDays(JobDataMap data) {
    try {
      return Math.max(1, Integer.parseInt(readString(data, "days", "").trim()));
    } catch (Exception ignored) {
      return DEFAULT_DAYS_BEFORE;
    }
  }

  private static String readString(JobDataMap data, String key, String fallback) {
    if (data != null && data.containsKey(key)) {
      String v = data.getString(key);
      if (v != null && !v.isBlank()) return v.trim();
    }
    return fallback;
  }

  private static void markNotified(Long userId) {
    UserRepository repo = Beans.get(UserRepository.class);
    User fresh = repo.find(userId);
    fresh.setExpiryReminderSentFor(fresh.getExpiresOn());
    repo.save(fresh);
  }
}