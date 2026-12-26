[1mdiff --git a/src/main/resources/views/N2fExpenseStats.xml b/src/main/resources/views/N2fExpenseStats.xml[m
[1mindex 0c224cd..7ef3b95 100644[m
[1m--- a/src/main/resources/views/N2fExpenseStats.xml[m
[1m+++ b/src/main/resources/views/N2fExpenseStats.xml[m
[36m@@ -11,11 +11,13 @@[m
 [m
   <dashboard name="n2f-dashboard" title="Statistiques" onInit="action-n2f-stats-default-dates">[m
     <search-fields>[m
[31m-      <field name="employee" title="Utilisateur" colSpan="4" type="reference"[m
[32m+[m[32m      <field name="company" title="Société" colSpan="3" type="reference"[m
[32m+[m[32m        target="com.axelor.apps.base.db.Company"/>[m
[32m+[m[32m      <field name="employee" title="Utilisateur" colSpan="3" type="reference"[m
         target="com.axelor.apps.hr.db.Employee"[m
         domain="self.user.activeCompany IN (SELECT u.activeCompany FROM User u WHERE u = :__user__) AND (self.user = :__user__ OR EXISTS (SELECT a.id FROM User a LEFT JOIN a.group g WHERE a = :__user__ AND (g.code IN ('Groupe N2F', 'admins') OR g.name = 'Groupe N2F')))"/>[m
[31m-      <field name="fromDate" title="Du" colSpan="4" type="date" x-required="true"/>[m
[31m-      <field name="toDate" title="Au" colSpan="4" type="date" x-required="true"/>[m
[32m+[m[32m      <field name="fromDate" title="Du" colSpan="3" type="date" x-required="true"/>[m
[32m+[m[32m      <field name="toDate" title="Au" colSpan="3" type="date" x-required="true"/>[m
     </search-fields>[m
     <dashlet action="n2f.chart.stats.employee" colSpan="6" height="400"/>[m
     <dashlet action="n2f.chart.stats.month" colSpan="6" height="400"/>[m
[36m@@ -25,6 +27,8 @@[m
 [m
   <!-- 1er janvier et 31 décembre de l'année en cours -->[m
   <action-attrs name="action-n2f-stats-default-dates">[m
[32m+[m[32m    <attribute name="value" for="company" expr="eval: __user__.activeCompany"/>[m
[32m+[m[32m    <attribute name="readonly" for="company" expr="true"/>[m
     <attribute name="value" for="fromDate" expr="eval: __date__.withDayOfYear(1)"/>[m
     <attribute name="value" for="toDate" expr="eval: __date__.withMonth(12).withDayOfMonth(31)"/>[m
   </action-attrs>[m
[36m@@ -42,6 +46,7 @@[m
         AND e.employee.user.activeCompany = e.company[m
         AND (e.employee.user = :__user__ OR EXISTS (SELECT a.id FROM User a LEFT JOIN a.group g WHERE a = :__user__ AND (g.code IN ('Groupe N2F', 'admins') OR g.name = 'Groupe N2F')))[m
         AND e.employee.id = COALESCE(:employee$id, e.employee.id)[m
[32m+[m[32m        AND e.company.id = COALESCE(:company$id, e.company.id)[m
         AND e.statusSelect NOT IN (5, 6)[m
         AND self.expenseDate BETWEEN COALESCE(CAST(:fromDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 1, 1) AS date))[m
           AND COALESCE(CAST(:toDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 12, 31) AS date))[m
[36m@@ -65,6 +70,7 @@[m
         AND e.employee.user.activeCompany = e.company[m
         AND (e.employee.user = :__user__ OR EXISTS (SELECT a.id FROM User a LEFT JOIN a.group g WHERE a = :__user__ AND (g.code IN ('Groupe N2F', 'admins') OR g.name = 'Groupe N2F')))[m
         AND e.employee.id = COALESCE(:employee$id, e.employee.id)[m
[32m+[m[32m        AND e.company.id = COALESCE(:company$id, e.company.id)[m
         AND e.statusSelect NOT IN (5, 6)[m
         AND self.expenseDate BETWEEN COALESCE(CAST(:fromDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 1, 1) AS date))[m
           AND COALESCE(CAST(:toDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 12, 31) AS date))[m
[36m@@ -88,6 +94,7 @@[m
         AND e.employee.user.activeCompany = e.company[m
         AND (e.employee.user = :__user__ OR EXISTS (SELECT a.id FROM User a LEFT JOIN a.group g WHERE a = :__user__ AND (g.code IN ('Groupe N2F', 'admins') OR g.name = 'Groupe N2F')))[m
         AND e.employee.id = COALESCE(:employee$id, e.employee.id)[m
[32m+[m[32m        AND e.company.id = COALESCE(:company$id, e.company.id)[m
         AND e.statusSelect NOT IN (5, 6)[m
         AND self.expenseDate BETWEEN COALESCE(CAST(:fromDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 1, 1) AS date))[m
           AND COALESCE(CAST(:toDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 12, 31) AS date))[m
[36m@@ -111,6 +118,7 @@[m
         AND e.employee.user.activeCompany = e.company[m
         AND (e.employee.user = :__user__ OR EXISTS (SELECT a.id FROM User a LEFT JOIN a.group g WHERE a = :__user__ AND (g.code IN ('Groupe N2F', 'admins') OR g.name = 'Groupe N2F')))[m
         AND e.employee.id = COALESCE(:employee$id, e.employee.id)[m
[32m+[m[32m        AND e.company.id = COALESCE(:company$id, e.company.id)[m
         AND e.statusSelect > 0[m
         AND self.expenseDate BETWEEN COALESCE(CAST(:fromDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 1, 1) AS date))[m
           AND COALESCE(CAST(:toDate AS date), CAST(FUNCTION('make_date', CAST(YEAR(CURRENT_DATE) AS integer), 12, 31) AS date))[m
