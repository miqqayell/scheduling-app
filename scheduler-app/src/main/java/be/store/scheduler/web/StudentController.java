package be.store.scheduler.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class StudentController {

    @GetMapping("/availability")
    public String availability() {
        return "student/availability";
    }

    @GetMapping("/my-shifts")
    public String myShifts() {
        return "student/my-shifts";
    }

    @GetMapping("/notifications")
    public String notifications() {
        return "student/notifications";
    }
}
