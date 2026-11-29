package com.softstream.apps.hr.service.expense;

import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.repo.TraceBackRepository;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLimit;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.db.repo.ExpenseLimitRepository;
import com.axelor.apps.hr.db.repo.ExpenseLineRepository;
import com.axelor.apps.hr.db.repo.ExpenseRepository;
import com.axelor.apps.hr.exception.HumanResourceExceptionMessage;
import com.axelor.i18n.I18n;
import com.axelor.i18n.L10n;
import com.axelor.utils.helpers.date.LocalDateHelper;
import com.google.inject.Inject;
import com.google.inject.persist.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.apache.commons.collections.CollectionUtils;
import com.axelor.apps.hr.service.expense.ExpenseLimitServiceImpl;
import com.axelor.apps.base.db.Period;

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

public class NdfExpenseLimitServiceImpl extends ExpenseLimitServiceImpl {
 
  @Inject
  public NdfExpenseLimitServiceImpl(
      ExpenseLimitRepository expenseLimitRepository, ExpenseLineRepository expenseLineRepository) {
    super(expenseLimitRepository, expenseLineRepository);
  }

  @Transactional(rollbackOn = {Exception.class})
  @Override
  public void checkExpenseLimit(Expense expense) throws AxelorException {

List<ExpenseLine> expenseLineList = new ArrayList<>();

    if (expense.getGeneralExpenseLineList() != null) {
      expenseLineList.addAll(expense.getGeneralExpenseLineList());
    }
    if (expense.getKilometricExpenseLineList() != null) {
      expenseLineList.addAll(expense.getKilometricExpenseLineList());
    }


   Set<YearMonth> lineMonths =
      expenseLineList.stream()
          .map(ExpenseLine::getExpenseDate)
          .filter(Objects::nonNull)
          .map(YearMonth::from)
          .collect(Collectors.toSet());

  // 1. Toutes les lignes dans le même mois
  if (lineMonths.size() > 1) {
    throw new AxelorException(
        TraceBackRepository.CATEGORY_INCONSISTENCY,
        I18n.get("Toutes les lignes de la note de frais doivent appartenir au même mois."));
  }

  // 2. Ce mois doit être celui de la date du parent (moveDate)
  LocalDate moveDate = expense.getMoveDate();
  if (moveDate != null
      && !lineMonths.isEmpty()
      && !lineMonths.contains(YearMonth.from(moveDate))) {
    throw new AxelorException(
        TraceBackRepository.CATEGORY_INCONSISTENCY,
        I18n.get(
            "Les dates des lignes doivent appartenir au même mois que la date de la note de frais."));
  }




    List<ExpenseLimit> expenseLimitList =
        expenseLimitRepository
            .all()
            .filter("self.employee = :employee")
            .bind("employee", expense.getEmployee())
            .fetch();
    if (CollectionUtils.isEmpty(expenseLimitList)) {

      BigDecimal maxAmount = expense.getCompany().getMaxAmount();

       LocalDate fromDate = LocalDate.now();
    LocalDate toDate = LocalDate.now();

if(expense.getPeriod() != null) {
   Period period = expense.getPeriod();
        fromDate = period.getFromDate();
      toDate = period.getToDate();
    } 
    

   
    L10n dateFormat = L10n.getInstance();

    if(expense.getInTaxTotal() != null && maxAmount != null && maxAmount.compareTo(BigDecimal.ZERO) > 0
    && expense.getInTaxTotal().compareTo(maxAmount) > 0){
     throw new AxelorException(
            TraceBackRepository.CATEGORY_INCONSISTENCY,
            String.format(
                I18n.get(HumanResourceExceptionMessage.EXPENSE_LIMIT_EXCEEDED),
                dateFormat.format(fromDate),
                dateFormat.format(toDate)));
    }

    }
    
    else 
    super.checkExpenseLimit(expense);
  }
 
 
 }
