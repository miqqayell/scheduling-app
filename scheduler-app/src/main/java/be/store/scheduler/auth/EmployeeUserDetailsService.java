package be.store.scheduler.auth;

import be.store.scheduler.employee.Employee;
import be.store.scheduler.employee.EmployeeRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeUserDetailsService implements UserDetailsService {

    private final EmployeeRepository employees;

    public EmployeeUserDetailsService(EmployeeRepository employees) {
        this.employees = employees;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        return employees.findByEmailIgnoreCase(Employee.normalizeEmail(email))
                .map(CurrentUser::new)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown email"));
    }
}
