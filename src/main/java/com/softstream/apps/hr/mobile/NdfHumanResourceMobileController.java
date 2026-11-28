package com.softstream.apps.hr.mobile;

import com.axelor.apps.base.AxelorException;
import com.axelor.apps.base.db.Company;
import com.axelor.apps.base.db.Product;
import com.axelor.apps.base.db.repo.ProductRepository;
import com.axelor.apps.base.db.repo.TraceBackRepository;
import com.axelor.apps.base.service.app.AppBaseService;
import com.axelor.apps.base.service.exception.TraceBackService;
import com.axelor.apps.hr.db.Employee;
import com.axelor.apps.hr.db.EmployeeVehicle;
import com.axelor.apps.hr.db.Expense;
import com.axelor.apps.hr.db.ExpenseLine;
import com.axelor.apps.hr.db.HRConfig;
import com.axelor.apps.hr.db.LeaveLine;
import com.axelor.apps.hr.db.LeaveReason;
import com.axelor.apps.hr.db.LeaveRequest;
import com.axelor.apps.hr.db.Timesheet;
import com.axelor.apps.hr.db.TimesheetLine;
import com.axelor.apps.hr.db.repo.EmployeeHRRepository;
import com.axelor.apps.hr.db.repo.EmployeeVehicleRepository;
import com.axelor.apps.hr.db.repo.ExpenseLineRepository;
import com.axelor.apps.hr.db.repo.ExpenseRepository;
import com.axelor.apps.hr.db.repo.KilometricAllowParamRepository;
import com.axelor.apps.hr.db.repo.LeaveLineRepository;
import com.axelor.apps.hr.db.repo.LeaveReasonRepository;
import com.axelor.apps.hr.db.repo.LeaveRequestRepository;
import com.axelor.apps.hr.db.repo.TimesheetLineRepository;
import com.axelor.apps.hr.db.repo.TimesheetRepository;
import com.axelor.apps.hr.exception.HumanResourceExceptionMessage;
import com.axelor.apps.hr.service.KilometricExpenseService;
import com.axelor.apps.hr.service.config.HRConfigService;
import com.axelor.apps.hr.service.expense.ExpenseComputationService;
import com.axelor.apps.hr.service.expense.ExpenseLineService;
import com.axelor.apps.hr.service.expense.ExpenseToolService;
import com.axelor.apps.hr.service.expense.expenseline.ExpenseLineComputeService;
import com.axelor.apps.hr.service.leave.compute.LeaveRequestComputeDurationService;
import com.axelor.apps.hr.service.timesheet.TimesheetCreateService;
import com.axelor.apps.hr.service.timesheet.TimesheetLineCreateService;
import com.axelor.apps.hr.service.timesheet.TimesheetLineService;
import com.axelor.apps.project.db.Project;
import com.axelor.apps.project.db.repo.ProjectRepository;
import com.axelor.auth.AuthUtils;
import com.axelor.auth.db.User;
import com.axelor.file.temp.TempFiles;
import com.axelor.i18n.I18n;
import com.axelor.inject.Beans;
import com.axelor.meta.MetaFiles;
import com.axelor.meta.db.MetaFile;
import com.axelor.rpc.ActionRequest;
import com.axelor.rpc.ActionResponse;
import com.google.common.base.Strings;
import com.google.common.io.Files;
import com.google.inject.persist.Transactional;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.math.BigDecimal;
import java.net.URLConnection;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import com.axelor.apps.hr.mobile.HumanResourceMobileController;


public class NdfHumanResourceMobileController extends HumanResourceMobileController {

 @Override
  @Transactional
  public void getKilometricAllowParam(ActionRequest request, ActionResponse response) {
    List<Map<String, String>> dataList = new ArrayList<>();

    Map<String, String> map0 = new HashMap<>();
        map0.put("name", "3 – automobile");
        map0.put("id", "2");
        dataList.add(map0);


    try {
      User user = AuthUtils.getUser();
      List<EmployeeVehicle> employeeVehicleList =
          Beans.get(EmployeeVehicleRepository.class)
              .all()
              .filter("self.employee.id = ?1", user.getEmployee().getId())
              .fetch();

      // Not sorted by default ?
      employeeVehicleList.sort(
          (employeeVehicle1, employeeVehicle2) ->
              employeeVehicle1
                  .getKilometricAllowParam()
                  .getCode()
                  .compareTo(employeeVehicle2.getKilometricAllowParam().getCode()));

      for (EmployeeVehicle employeeVehicle : employeeVehicleList) {
        Map<String, String> map = new HashMap<>();
        map.put("name", employeeVehicle.getKilometricAllowParam().getName());
        map.put("id", employeeVehicle.getKilometricAllowParam().getId().toString());
        dataList.add(map);
      }
      response.setData(dataList);
    } catch (Exception e) {
      response.setStatus(-1);
      response.setError(e.getMessage());
    }
  }
}