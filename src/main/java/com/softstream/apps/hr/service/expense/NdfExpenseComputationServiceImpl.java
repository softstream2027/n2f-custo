package com.softstream.apps.hr.service.expense;

import com.axelor.apps.base.service.CurrencyService;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.service.expense.ExpenseComputationServiceImpl;
import com.axelor.apps.hr.service.expense.ExpenseLineService;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineComputeService;
import com.axelor.common.ObjectUtils;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.math.BigDecimal;
import java.util.List;

/**
 * Chez nous la devise de la note de frais est celle de la société : les totaux de la note
 * (exTaxTotal, taxTotal, inTaxTotal) doivent donc être la somme des montants société des lignes
 * (company*), et non la somme des montants dans la devise de chaque ligne.
 */
@Singleton
public class NdfExpenseComputationServiceImpl extends ExpenseComputationServiceImpl {

  @Inject
  public NdfExpenseComputationServiceImpl(
      ExpenseLineService expenseLineService,
      ExpenseLineComputeService expenseLineComputeService,
      CurrencyService currencyService) {
    super(expenseLineService, expenseLineComputeService, currencyService);
  }

  @Override
  public Expense compute(Expense expense) {
    BigDecimal exTaxTotal = BigDecimal.ZERO;
    BigDecimal taxTotal = BigDecimal.ZERO;
    BigDecimal inTaxTotal = BigDecimal.ZERO;

    exTaxTotal = sumCompanyAmounts(expense.getGeneralExpenseLineList(), Amount.EX_TAX, exTaxTotal);
    exTaxTotal =
        sumCompanyAmounts(expense.getKilometricExpenseLineList(), Amount.EX_TAX, exTaxTotal);
    taxTotal = sumCompanyAmounts(expense.getGeneralExpenseLineList(), Amount.TAX, taxTotal);
    taxTotal = sumCompanyAmounts(expense.getKilometricExpenseLineList(), Amount.TAX, taxTotal);
    inTaxTotal = sumCompanyAmounts(expense.getGeneralExpenseLineList(), Amount.IN_TAX, inTaxTotal);
    inTaxTotal =
        sumCompanyAmounts(expense.getKilometricExpenseLineList(), Amount.IN_TAX, inTaxTotal);

    // devise de la note = devise de la société : mêmes valeurs
    expense.setExTaxTotal(exTaxTotal);
    expense.setTaxTotal(taxTotal);
    expense.setInTaxTotal(inTaxTotal);
    expense.setCompanyExTaxTotal(exTaxTotal);
    expense.setCompanyTaxTotal(taxTotal);
    expense.setCompanyInTaxTotal(inTaxTotal);
    return expense;
  }

  /** Les dépenses personnelles sont aussi exprimées en devise de la société. */
  @Override
  public BigDecimal computePersonalExpenseAmount(Expense expense) {
    BigDecimal personalExpenseAmount = new BigDecimal("0.00");

    for (ExpenseLine expenseLine : expenseLineService.getExpenseLineList(expense)) {
      if (expenseLine.getExpenseProduct() != null
          && expenseLine.getExpenseProduct().getPersonalExpense()
          && expenseLine.getCompanyTotalAmount() != null) {
        personalExpenseAmount = personalExpenseAmount.add(expenseLine.getCompanyTotalAmount());
      }
    }
    return personalExpenseAmount;
  }

  private enum Amount {
    EX_TAX,
    TAX,
    IN_TAX
  }

  private BigDecimal sumCompanyAmounts(List<ExpenseLine> lines, Amount type, BigDecimal start) {
    BigDecimal total = start;
    if (ObjectUtils.isEmpty(lines)) {
      return total;
    }
    for (ExpenseLine line : lines) {
      BigDecimal value;
      switch (type) {
        case EX_TAX:
          value = line.getCompanyUntaxedAmount();
          break;
        case TAX:
          value = line.getCompanyTotalTax();
          break;
        default:
          value = line.getCompanyTotalAmount();
      }
      if (value != null) {
        total = total.add(value);
      }
    }
    return total;
  }
}
