package com.softstream.apps.hr.web.expense;

import com.axelor.apps.account.service.analytic.AnalyticAttrsService;
import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.service.exception.TraceBackService;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.exception.HumanResourceExceptionMessage;
import com.axelor.apps.hr.service.expense.ExpenseCreateWizardService;
import com.axelor.apps.hr.service.expense.ExpenseLineService;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineComputeService;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineDomainService;
import com.axelor.i18n.I18n;
import com.axelor.inject.Beans;
import com.axelor.meta.db.MetaFile;
import com.axelor.meta.schema.actions.ActionView;
import com.axelor.rpc.ActionRequest;
import com.axelor.rpc.ActionResponse;
import com.axelor.utils.db.Wizard;
import java.util.List;
import com.axelor.apps.hr.web.expense.ExpenseLineController;

public class NdfExpenseLineController extends  ExpenseLineController {
   
@Override
  public void computeUntaxedAndCompanyAmounts(ActionRequest request, ActionResponse response)
      throws AxelorException {
    ExpenseLine expenseLine = request.getContext().asType(ExpenseLine.class);
    Expense expense =
        request.getContext().getParent() != null
            ? request.getContext().getParent().asType(Expense.class)
            : null;
    Beans.get(ExpenseLineComputeService.class)
        .computeUntaxedAndCompanyAmounts(expenseLine, expense);

            response.setValue("exchangeRate", expenseLine.getExchangeRate());


    response.setValue("untaxedAmount", expenseLine.getUntaxedAmount());
    response.setValue("totalTax", expenseLine.getTotalTax());


    response.setValue("companyUntaxedAmount", expenseLine.getCompanyUntaxedAmount());
    response.setValue("companyTotalTax", expenseLine.getCompanyTotalTax());
    response.setValue("companyTotalAmount", expenseLine.getCompanyTotalAmount());
  }
 }
