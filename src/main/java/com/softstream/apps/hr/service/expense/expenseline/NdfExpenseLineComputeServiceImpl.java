package com.softstream.apps.hr.service.expense.expenseline;

import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.service.CurrencyService;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineComputeServiceImpl;
import jakarta.inject.Inject;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

public class NdfExpenseLineComputeServiceImpl extends ExpenseLineComputeServiceImpl {

  private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
  private static final int SCALE = 2;

  @Inject
  public NdfExpenseLineComputeServiceImpl(CurrencyService currencyService) {
    super(currencyService);
  }

  @Override
  public void setCompanyAmounts(ExpenseLine expenseLine, Expense expense) throws AxelorException {
    expense = Optional.ofNullable(expense).orElse(expenseLine.getExpense());

    Currency companyCurrency = Optional.ofNullable(expense).map(Expense::getCurrency).orElse(null);
    Currency lineCurrency = Optional.ofNullable(expenseLine.getCurrency()).orElse(companyCurrency);

    BigDecimal taxRate = expenseLine.getTaxRate(); // en % (ex. 8.1)
    BigDecimal totalAmount = nvl(expenseLine.getTotalAmount());
    BigDecimal totalTax = nvl(expenseLine.getTotalTax());
    BigDecimal untaxedAmount = nvl(expenseLine.getUntaxedAmount());

    // 1. TVA et HT dans la devise de la ligne (le montant saisi est un TTC)
    if (taxRate != null) {
      totalTax = extractTax(totalAmount, taxRate);
      untaxedAmount = totalAmount.subtract(totalTax);
      expenseLine.setTotalTax(totalTax);
      expenseLine.setUntaxedAmount(untaxedAmount);
    }

    BigDecimal companyTotalAmount = totalAmount;
    BigDecimal companyTotalTax = totalTax;
    BigDecimal companyUntaxedAmount = untaxedAmount;

    // 2. Conversion en devise de la société si la devise de la ligne est différente
    if (!Objects.equals(companyCurrency, lineCurrency)) {
      BigDecimal exchangeRate = expenseLine.getExchangeRate();


      if (exchangeRate == null || BigDecimal.ONE.compareTo(exchangeRate) == 0) {
        LocalDate date = expenseLine.getExpenseDate();
        exchangeRate = currencyService.getCurrencyConversionRate(lineCurrency, companyCurrency, date);
        expenseLine.setExchangeRate(exchangeRate);
      }

      System.out.println("exchangeRate: " + exchangeRate);


      companyTotalAmount = totalAmount.multiply(exchangeRate).setScale(SCALE, RoundingMode.HALF_UP);
      companyTotalTax =
          taxRate != null
              ? extractTax(companyTotalAmount, taxRate)
              : totalTax.multiply(exchangeRate).setScale(SCALE, RoundingMode.HALF_UP);
      companyUntaxedAmount = companyTotalAmount.subtract(companyTotalTax);
    }

    expenseLine.setCompanyUntaxedAmount(companyUntaxedAmount);
    expenseLine.setCompanyTotalTax(companyTotalTax);
    expenseLine.setCompanyTotalAmount(companyTotalAmount);

          System.out.println("totalTax: " + totalTax);

  }

  /** TVA contenue dans un montant TTC : TTC x taux / (100 + taux). */
  private static BigDecimal extractTax(BigDecimal ttc, BigDecimal taxRate) {
    return ttc.multiply(taxRate).divide(HUNDRED.add(taxRate), SCALE, RoundingMode.HALF_UP);
  }

  private static BigDecimal nvl(BigDecimal value) {
    return value != null ? value : BigDecimal.ZERO;
  }
}