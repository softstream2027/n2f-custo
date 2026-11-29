package com.softstream.apps.hr.service.expense;

import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.Company;
import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.db.Period;
import com.axelor.apps.base.db.Product;
import com.axelor.apps.base.db.repo.PeriodRepository;
import com.axelor.apps.base.db.repo.TraceBackRepository;
import com.axelor.apps.base.db.repo.YearBaseRepository;
import com.axelor.apps.base.service.administration.SequenceService;
import com.axelor.apps.base.service.app.AppBaseService;
import com.axelor.apps.hr.db.Employee;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.db.KilometricAllowParam;
import com.axelor.apps.hr.db.repo.ExpenseRepository;
import com.axelor.apps.hr.exception.HumanResourceExceptionMessage;
import com.axelor.i18n.I18n;
import com.google.common.base.Strings;
import com.google.inject.persist.Transactional;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.commons.collections.CollectionUtils;
import com.axelor.apps.hr.service.expense.ExpenseToolServiceImpl;

import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import com.axelor.apps.hr.service.expense.ExpenseLineToolService;
import com.axelor.apps.hr.service.expense.ExpenseComputationService;
import com.axelor.apps.hr.service.expense.ExpenseLineService;

@Singleton
public class NdfExpenseToolServiceImpl extends ExpenseToolServiceImpl {
 
  @Inject
  public NdfExpenseToolServiceImpl(
      AppBaseService appBaseService,
      ExpenseLineService expenseLineService,
      SequenceService sequenceService,
      ExpenseRepository expenseRepository,
      PeriodRepository periodRepository,
      ExpenseComputationService expenseComputationService,
      ExpenseLineToolService expenseLineToolService) {
    super(
        appBaseService,
        expenseLineService,
        sequenceService,
        expenseRepository,
        periodRepository,
        expenseComputationService,
        expenseLineToolService);
  }

 
 @Override
  protected void updateMoveDate(Expense expense)   {
    List<ExpenseLine> expenseLines = new ArrayList<>();

    if (expense.getGeneralExpenseLineList() != null) {
      expenseLines.addAll(expense.getGeneralExpenseLineList());
    }
    if (expense.getKilometricExpenseLineList() != null) {
      expenseLines.addAll(expense.getKilometricExpenseLineList());
    }

    List<LocalDate> dates =
        expenseLines.stream()
            .map(ExpenseLine::getExpenseDate)
            .filter(Objects::nonNull)
            .collect(Collectors.toList());

    // Toutes les dates doivent appartenir au même mois (période)
    Set<YearMonth> months = dates.stream().map(YearMonth::from).collect(Collectors.toSet());
    if (months.size() > 1) {
      throw new AxelorException(
          TraceBackRepository.CATEGORY_INCONSISTENCY,
          I18n.get("Toutes les lignes de la note de frais doivent appartenir au même mois."));
    }

    expense.setMoveDate(dates.stream().max(LocalDate::compareTo).orElse(null));
  }

}