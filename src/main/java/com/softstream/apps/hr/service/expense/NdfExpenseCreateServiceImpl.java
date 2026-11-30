package com.softstream.apps.hr.service.expense;

import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.BankDetails;
import com.axelor.apps.base.db.Company;
import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.db.Period;
import com.axelor.apps.base.db.repo.PeriodRepository;
import com.axelor.apps.base.db.repo.YearRepository;
import com.axelor.apps.base.service.app.AppBaseService;
import com.axelor.apps.hr.db.Employee;
import com.axelor.apps.hr.db.EmploymentContract;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.db.repo.ExpenseRepository;
import com.axelor.auth.db.User;
import com.google.inject.persist.Transactional;
import jakarta.inject.Inject;
import java.util.List;
import java.util.Optional;
import com.axelor.apps.hr.service.expense.ExpenseCreateServiceImpl;
import com.axelor.apps.hr.service.expense.ExpenseToolService;
import com.axelor.apps.hr.service.expense.ExpenseComputationService;

public class NdfExpenseCreateServiceImpl extends ExpenseCreateServiceImpl {
 

  @Inject
  public NdfExpenseCreateServiceImpl(
      PeriodRepository periodRepository,
      AppBaseService appBaseService,
      ExpenseToolService expenseToolService,
      ExpenseRepository expenseRepository,
      ExpenseComputationService expenseComputationService) {
     super(periodRepository, appBaseService, expenseToolService, expenseRepository, expenseComputationService);
  }

    @Override
  protected void setPeriod(Company company, Period period, Expense expense) {
    if (period != null) {
      expense.setPeriod(period);
    } 
    /*
    else {
      Period companyPeriod = getCompanyPeriod(company);
      expense.setPeriod(companyPeriod);
    }
    */
  }
 

}