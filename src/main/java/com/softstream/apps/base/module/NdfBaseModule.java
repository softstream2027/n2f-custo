package com.softstream.apps.base.module;

import com.axelor.app.AxelorModule;
import com.axelor.apps.hr.service.KilometricExpenseServiceImpl;
import com.softstream.apps.hr.service.NdfKilometricExpenseServiceImpl;
import com.axelor.apps.hr.service.expense.ExpenseLimitServiceImpl;
import com.softstream.apps.hr.service.expense.NdfExpenseLimitServiceImpl;
import com.axelor.apps.hr.service.KilometricLogServiceImpl;
import com.softstream.apps.hr.service.NdfKilometricLogServiceImpl; 
import com.axelor.apps.hr.service.expense.ExpenseToolServiceImpl;
import com.softstream.apps.hr.service.expense.NdfExpenseToolServiceImpl;
import com.axelor.apps.hr.service.expense.ExpenseCreateServiceImpl;
import com.softstream.apps.hr.service.expense.NdfExpenseCreateServiceImpl;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineComputeServiceImpl;
import com.softstream.apps.hr.service.expense.expenseline.NdfExpenseLineComputeServiceImpl;
import com.axelor.apps.hr.web.expense.ExpenseLineController;
import com.softstream.apps.hr.web.expense.NdfExpenseLineController;
import com.softstream.apps.hr.service.expense.NdfExpenseComputationServiceImpl;
import com.axelor.apps.hr.service.expense.ExpenseComputationServiceImpl;
import com.axelor.apps.hr.service.expense.ExpenseVentilateServiceImpl;
import com.softstream.apps.hr.service.expense.NdfExpenseVentilateServiceImpl;

public class NdfBaseModule extends AxelorModule {
  @Override
  protected void configure() { 

    bind(KilometricExpenseServiceImpl.class).to(NdfKilometricExpenseServiceImpl.class);
    bind(ExpenseLimitServiceImpl.class).to(NdfExpenseLimitServiceImpl.class);
    bind(KilometricLogServiceImpl.class).to(NdfKilometricLogServiceImpl.class);
    bind(ExpenseToolServiceImpl.class).to(NdfExpenseToolServiceImpl.class);
    bind(ExpenseCreateServiceImpl.class).to(NdfExpenseCreateServiceImpl.class);
    bind(ExpenseLineComputeServiceImpl.class).to(NdfExpenseLineComputeServiceImpl.class);
    bind(ExpenseLineController.class).to(NdfExpenseLineController.class);
    bind(ExpenseComputationServiceImpl.class).to(NdfExpenseComputationServiceImpl.class);
    bind(ExpenseVentilateServiceImpl.class).to(NdfExpenseVentilateServiceImpl.class);

  }
}
