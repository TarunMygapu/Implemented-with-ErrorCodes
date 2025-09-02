package com.application.repository;

import com.application.entity.Employee;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface EmployeeRepository extends JpaRepository<Employee, Integer> {

	  @Query("select e.primary_mobile_no from Employee e where e.emp_id = :empId")
	    String findMobileNoByEmpId(@Param("empId") int empId);
}
