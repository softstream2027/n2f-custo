package com.softstream.apps.hr.service;

import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.Year;
import com.axelor.apps.base.db.repo.TraceBackRepository;
import com.axelor.apps.base.db.repo.YearRepository;
import com.axelor.apps.base.service.YearService;
import com.axelor.apps.hr.db.Employee;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.db.KilometricLog;
import com.axelor.apps.hr.db.repo.ExpenseRepository;
import com.axelor.apps.hr.db.repo.KilometricLogRepository;
import com.axelor.apps.hr.exception.HumanResourceExceptionMessage;
import com.axelor.i18n.I18n;
import com.axelor.utils.helpers.date.LocalDateHelper;
import com.google.inject.Inject;
import com.google.inject.persist.Transactional;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import com.axelor.apps.hr.service.KilometricLogServiceImpl;

public class NdfKilometricLogServiceImpl extends KilometricLogServiceImpl {

 
  @Inject
  public NdfKilometricLogServiceImpl(
      KilometricLogRepository kilometricLogRepository, YearService yearService) {
    super(kilometricLogRepository, yearService);
  }

@Override
 @Transactional(rollbackOn = {Exception.class})
  public void updateKilometricLog(ExpenseLine expenseLine, Employee employee)
      throws AxelorException {
        /*
        souci lors de delete des notes de frais
    KilometricLog log = getOrCreateKilometricLog(employee, expenseLine.getExpenseDate(),expenseLine.getExpense().getPeriod().getYear());
    if (log.getExpenseLineList() == null || !log.getExpenseLineList().contains(expenseLine)) {
      log.addExpenseLineListItem(expenseLine);
    }
    computeKilometricLogDistance(log);
    kilometricLogRepository.save(log);*/
  }

 /*
 protected KilometricLog getOrCreateKilometricLog(Employee employee, LocalDate date,Year year )
      throws AxelorException {

    KilometricLog log = getKilometricLog(employee, date);

    if (log != null) {
      return log;
    }
    
    return createKilometricLog(employee, new BigDecimal("0.00"), year);
  }
  */

 
}
