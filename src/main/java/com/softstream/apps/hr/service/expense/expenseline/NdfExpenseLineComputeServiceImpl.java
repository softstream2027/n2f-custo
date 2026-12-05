package com.softstream.apps.hr.service.expense.expenseline;


import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.Company;
import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.service.CurrencyService;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineComputeServiceImpl;

public class NdfExpenseLineComputeServiceImpl extends ExpenseLineComputeServiceImpl {

 
  @Inject
  public NdfExpenseLineComputeServiceImpl(CurrencyService currencyService) {
    super(currencyService);
  }

  @Override
  public void setCompanyAmounts(ExpenseLine expenseLine, Expense expense) throws AxelorException {
    expense = Optional.ofNullable(expense).orElse(expenseLine.getExpense());
   
   /* Currency companyCurrency =
        Optional.ofNullable(expense)
            .map(Expense::getCompany)
            .map(Company::getCurrency)
            .orElse(null);*/

    Currency companyCurrency = Optional.ofNullable(expense).map(Expense::getCurrency).orElse(null);
    Currency expenseLineCurrency = Optional.ofNullable(expenseLine).map(ExpenseLine::getCurrency).orElse(companyCurrency);

    BigDecimal companyUntaxedAmount = expenseLine.getUntaxedAmount();
    BigDecimal companyTotalTax = expenseLine.getTotalTax();
    BigDecimal companyTotalAmount = expenseLine.getTotalAmount();

    if (!Objects.equals(companyCurrency, expenseLineCurrency)) {
      LocalDate date = expenseLine.getExpenseDate();
      companyTotalTax =
          currencyService.getAmountCurrencyConvertedAtDate(
              expenseLineCurrency, companyCurrency, companyTotalTax, date);
      companyTotalAmount =
          currencyService.getAmountCurrencyConvertedAtDate(
              expenseLineCurrency, companyCurrency, companyTotalAmount, date);
      companyUntaxedAmount = companyTotalAmount.subtract(companyTotalTax);
    }

    expenseLine.setCompanyUntaxedAmount(companyUntaxedAmount);
    expenseLine.setCompanyTotalTax(companyTotalTax);
    expenseLine.setCompanyTotalAmount(companyTotalAmount);
  }
}
