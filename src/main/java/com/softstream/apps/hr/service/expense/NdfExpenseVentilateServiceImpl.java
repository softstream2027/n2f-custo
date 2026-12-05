package com.softstream.apps.hr.service.expense;

import com.axelor.apps.account.db.Account;
import com.axelor.apps.account.db.AccountConfig;
import com.axelor.apps.account.db.AnalyticMoveLine;
import com.axelor.apps.account.db.FiscalPosition;
import com.axelor.apps.account.db.Move;
import com.axelor.apps.account.db.MoveLine;
import com.axelor.apps.account.db.TaxLine;
import com.axelor.apps.account.db.repo.MoveRepository;
import com.axelor.apps.account.exception.AccountExceptionMessage;
import com.axelor.apps.account.service.AccountManagementAccountService;
import com.axelor.apps.account.service.accountingsituation.AccountingSituationService;
import com.axelor.apps.account.service.analytic.AnalyticLineService;
import com.axelor.apps.account.service.analytic.AnalyticMoveLineGenerateRealService;
import com.axelor.apps.account.service.app.AppAccountService;
import com.axelor.apps.account.service.config.AccountConfigService;
import com.axelor.apps.account.service.move.MoveCreateService;
import com.axelor.apps.account.service.move.MoveValidateService;
import com.axelor.apps.account.service.moveline.MoveLineConsolidateService;
import com.axelor.apps.account.service.moveline.MoveLineCreateService;
import com.axelor.apps.account.service.moveline.MoveLineRecordService;
import com.axelor.apps.account.util.TaxAccountToolService;
import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.BankDetails;
import com.axelor.apps.base.db.Company;
import com.axelor.apps.base.db.Currency;
import com.axelor.apps.base.db.Partner;
import com.axelor.apps.base.db.Product;
import com.axelor.apps.base.db.repo.TraceBackRepository;
import com.axelor.apps.base.service.BankDetailsService;
import com.axelor.apps.base.service.CurrencyService;
import com.axelor.apps.base.service.administration.SequenceService;
import com.axelor.apps.base.service.config.CompanyConfigService;
import com.axelor.apps.base.service.tax.AccountManagementService;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.db.repo.ExpenseRepository;
import com.axelor.apps.hr.service.config.AccountConfigHRService;
import com.axelor.apps.hr.service.config.HRConfigService;
import com.axelor.apps.hr.service.expense.ExpenseLineService;
import com.axelor.apps.hr.service.expense.ExpenseTaxConfiguration;
import com.axelor.apps.hr.service.expense.ExpenseVentilateServiceImpl;
import com.axelor.i18n.I18n;
import com.google.common.collect.Sets;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.commons.collections.CollectionUtils;

/**
 * Chez nous la devise de la note de frais (donc de l'écriture) est celle de la société. Toutes les
 * lignes d'écriture doivent donc être construites avec les montants société (company*) des lignes,
 * et non avec les montants dans la devise de la ligne (untaxedAmount, totalTax, totalAmount).
 */
@Singleton
public class NdfExpenseVentilateServiceImpl extends ExpenseVentilateServiceImpl {

  @Inject
  public NdfExpenseVentilateServiceImpl(
      AppAccountService appAccountService,
      SequenceService sequenceService,
      HRConfigService hrConfigService,
      AccountConfigService accountConfigService,
      AccountConfigHRService accountConfigHRService,
      BankDetailsService bankDetailsService,
      MoveCreateService moveCreateService,
      MoveLineConsolidateService moveLineConsolidateService,
      CompanyConfigService companyConfigService,
      CurrencyService currencyService,
      MoveLineCreateService moveLineCreateService,
      ExpenseLineService expenseLineService,
      AccountingSituationService accountingSituationService,
      MoveValidateService moveValidateService,
      AccountManagementAccountService accountManagementAccountService,
      AnalyticMoveLineGenerateRealService analyticMoveLineGenerateRealService,
      ExpenseRepository expenseRepository,
      MoveLineRecordService moveLineRecordService,
      AnalyticLineService analyticLineService,
      AccountManagementService accountManagementService,
      TaxAccountToolService taxAccountToolService) {
    super(
        appAccountService,
        sequenceService,
        hrConfigService,
        accountConfigService,
        accountConfigHRService,
        bankDetailsService,
        moveCreateService,
        moveLineConsolidateService,
        companyConfigService,
        currencyService,
        moveLineCreateService,
        expenseLineService,
        accountingSituationService,
        moveValidateService,
        accountManagementAccountService,
        analyticMoveLineGenerateRealService,
        expenseRepository,
        moveLineRecordService,
        analyticLineService,
        accountManagementService,
        taxAccountToolService);
  }

  private static BigDecimal nvl(BigDecimal value) {
    return value != null ? value : BigDecimal.ZERO;
  }

  /** La ligne a de la TVA si sa TVA en devise société n'est pas nulle. */
  @Override
  protected boolean expenseLineHasTax(ExpenseLine expenseLine) {
    return expenseLine.getCompanyTotalTax() != null
        && expenseLine.getCompanyTotalTax().signum() != 0;
  }

  /** Même logique que la version standard, mais avec la TVA en devise société. */
  @Override
  protected void addExpenseLineTaxesToMap(
      Map<ExpenseTaxConfiguration, BigDecimal> taxMap,
      ExpenseLine expenseLine,
      Expense expense,
      Account taxAccount,
      FiscalPosition fiscalPosition)
      throws AxelorException {

    Set<TaxLine> taxLineSet = getTaxLineSetForExpenseLine(expenseLine, expense, fiscalPosition);
    if (CollectionUtils.isEmpty(taxLineSet)) {
      return;
    }

    int vatSystem = computeVatSystem(expense, taxAccount);
    BigDecimal totalTaxRate = computeTotalTaxRate(taxLineSet);

    for (TaxLine taxLine : taxLineSet) {
      ExpenseTaxConfiguration taxConfig = new ExpenseTaxConfiguration(taxLine, vatSystem);
      BigDecimal taxAmount =
          computeProportionalTaxAmount(
              expenseLine.getCompanyTotalTax(), taxLine, totalTaxRate, taxLineSet.size());
      taxMap.merge(taxConfig, taxAmount, BigDecimal::add);
    }
  }

  /** Ligne de charge : montant en devise de l'écriture = montant société. */
  @Override
  protected MoveLine generateMoveLine(
      Expense expense,
      Company company,
      Partner partner,
      ExpenseLine expenseLine,
      Move move,
      int count)
      throws AxelorException {
    Product product = expenseLine.getExpenseProduct();
    LocalDate moveDate = expense.getMoveDate();

    Account productAccount =
        accountManagementAccountService.getProductAccount(
            product, company, partner.getFiscalPosition(), true, false);

    if (productAccount == null) {
      throw new AxelorException(
          expense,
          TraceBackRepository.CATEGORY_CONFIGURATION_ERROR,
          I18n.get(AccountExceptionMessage.MOVE_LINE_4),
          count - 1,
          company.getName());
    }

    Currency currency = move.getCurrency();
    Currency companyCurrency = companyConfigService.getCompanyCurrency(move.getCompany());

    BigDecimal currencyRate =
        currencyService.getCurrencyConversionRate(
            currency, companyCurrency, expenseLine.getExpenseDate());

    BigDecimal companyUntaxedAmount = nvl(expenseLine.getCompanyUntaxedAmount());

    MoveLine moveLine =
        moveLineCreateService.createMoveLine(
            move,
            partner,
            productAccount,
            companyUntaxedAmount, // était getUntaxedAmount() (devise de la ligne)
            companyUntaxedAmount,
            currencyRate,
            true,
            moveDate,
            moveDate,
            expenseLine.getExpenseDate(),
            count,
            expense.getExpenseSeq(),
            expenseLine.getComments() != null
                ? expenseLine.getComments().replaceAll("(\r\n|\n\r|\r|\n)", " ")
                : "");

    Set<TaxLine> taxLineSet =
        accountManagementService.getTaxLineSet(
            expenseLine.getExpenseDate(), product, company, partner.getFiscalPosition(), true);
    if (CollectionUtils.isNotEmpty(taxLineSet)) {
      moveLine.setTaxLineSet(Sets.newHashSet(taxLineSet));
    }

    moveLine.setAnalyticDistributionTemplate(expenseLine.getAnalyticDistributionTemplate());
    List<AnalyticMoveLine> analyticMoveLineList =
        CollectionUtils.isEmpty(moveLine.getAnalyticMoveLineList())
            ? new ArrayList<>()
            : new ArrayList<>(moveLine.getAnalyticMoveLineList());
    moveLine.clearAnalyticMoveLineList();
    analyticMoveLineGenerateRealService.createFromForecastList(
        expenseLine.getAnalyticMoveLineList(), moveLine);
    if (CollectionUtils.isEmpty(moveLine.getAnalyticMoveLineList())) {
      moveLine.setAnalyticMoveLineList(analyticMoveLineList);
    }
    analyticLineService.setAnalyticAccount(moveLine, move.getCompany());

    return moveLine;
  }

  /**
   * Copie de la version standard. Seuls changements : la TVA totale et le total TTC (compte
   * employé) viennent des montants société des lignes.
   */
  @Override
  protected Move createAndSetMove(Expense expense) throws AxelorException {
    LocalDate moveDate = expense.getMoveDate();
    if (moveDate == null) {
      moveDate = appAccountService.getTodayDate(expense.getCompany());
      expense.setMoveDate(moveDate);
    }
    String origin = expense.getExpenseSeq();
    String description = expense.getFullName();
    Company company = expense.getCompany();
    Partner partner = expense.getEmployee().getContactPartner();

    AccountConfig accountConfig = accountConfigService.getAccountConfig(company);

    if (partner == null) {
      throw new AxelorException(
          expense,
          TraceBackRepository.CATEGORY_CONFIGURATION_ERROR,
          I18n.get(AccountExceptionMessage.EMPLOYEE_PARTNER),
          expense.getEmployee().getName());
    }

    BankDetails companyBankDetails = null;
    if (company != null) {
      companyBankDetails =
          bankDetailsService.getDefaultCompanyBankDetails(
              company, partner.getInPaymentMode(), partner, null);
    }

    Move move =
        moveCreateService.createMove(
            accountConfigHRService.getExpenseJournal(accountConfig),
            company,
            expense.getCurrency(),
            partner,
            moveDate,
            moveDate,
            partner.getInPaymentMode(),
            partner.getFiscalPosition(),
            MoveRepository.TECHNICAL_ORIGIN_AUTOMATIC,
            MoveRepository.FUNCTIONAL_ORIGIN_PURCHASE,
            origin,
            description,
            companyBankDetails);

    List<MoveLine> moveLines = new ArrayList<>();

    int moveLineCounter = 1;

    List<ExpenseLine> expenseLineList = expenseLineService.getExpenseLineList(expense);
    for (ExpenseLine expenseLine : expenseLineList) {
      moveLines.add(
          generateMoveLine(expense, company, partner, expenseLine, move, moveLineCounter));
      moveLineCounter++;
    }

    // CHANGEMENT : TVA en devise société
    BigDecimal taxTotal =
        expenseLineList.stream()
            .map(l -> nvl(l.getCompanyTotalTax()))
            .reduce(BigDecimal::add)
            .orElse(BigDecimal.ZERO);

    moveLineConsolidateService.consolidateMoveLines(moveLines);
    Account taxAccount = accountConfigHRService.getExpenseTaxAccount(accountConfig);

    for (MoveLine moveLine : moveLines) {
      moveLineRecordService.refreshAccountInformation(moveLine, move);
    }

    Currency companyCurrency = companyConfigService.getCompanyCurrency(move.getCompany());
    BigDecimal currencyRate =
        currencyService.getCurrencyConversionRate(move.getCurrency(), companyCurrency, moveDate);

    if (taxTotal.signum() != 0) {
      Map<ExpenseTaxConfiguration, BigDecimal> expenseLinesTotalTax =
          this.computeExpenseLinesTotalTax(expenseLineList, expense, taxAccount);

      for (Map.Entry<ExpenseTaxConfiguration, BigDecimal> entry : expenseLinesTotalTax.entrySet()) {
        ExpenseTaxConfiguration taxConfig = entry.getKey();

        BigDecimal amountConvertedInCompanyCurrency =
            currencyService.getAmountCurrencyConvertedUsingExchangeRate(
                entry.getValue(), currencyRate, companyCurrency);

        MoveLine taxMoveLine =
            moveLineCreateService.createMoveLine(
                move,
                partner,
                taxAccount,
                entry.getValue(),
                amountConvertedInCompanyCurrency,
                currencyRate,
                true,
                moveDate,
                moveDate,
                moveDate,
                moveLineCounter++,
                expense.getExpenseSeq(),
                expense.getFullName());

        taxMoveLine.setTaxLineSet(Sets.newHashSet(taxConfig.getTaxLine()));
        taxMoveLine.setTaxRate(taxConfig.getTaxLine().getValue());
        taxMoveLine.setTaxCode(taxConfig.getTaxLine().getTax().getCode());
        taxMoveLine.setVatSystemSelect(taxConfig.getVatSystem());
        taxMoveLine.setIsNonDeductibleTax(taxConfig.getTaxLine().getTax().getIsNonDeductibleTax());

        moveLines.add(taxMoveLine);
      }
    }

    // CHANGEMENT : total TTC en devise société
    BigDecimal totalAmount =
        expenseLineList.stream()
            .map(l -> nvl(l.getCompanyTotalAmount()))
            .reduce(BigDecimal::add)
            .orElse(BigDecimal.ZERO);

    Account employeeAccount = accountingSituationService.getEmployeeAccount(partner, company);

    BigDecimal amountConvertedInCompanyCurrency =
        currencyService.getAmountCurrencyConvertedUsingExchangeRate(
            totalAmount, currencyRate, companyCurrency);

    moveLines.add(
        moveLineCreateService.createMoveLine(
            move,
            partner,
            employeeAccount,
            totalAmount,
            amountConvertedInCompanyCurrency,
            currencyRate,
            false,
            moveDate,
            moveDate,
            moveDate,
            moveLineCounter++,
            expense.getExpenseSeq(),
            expense.getFullName()));

    move.getMoveLineList().addAll(moveLines);
    move.setExpense(expense);
    moveValidateService.accounting(move);
    return move;
  }
}
