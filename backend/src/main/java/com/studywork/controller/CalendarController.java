package com.studywork.controller;

import com.studywork.dto.response.ApiResponse;
import com.studywork.dto.response.CalendarEventResponse;
import com.studywork.service.CalendarService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/calendar")
public class CalendarController {
    private final CalendarService calendar;
    public CalendarController(CalendarService calendar) { this.calendar = calendar; }
    @GetMapping("/events")
    public ResponseEntity<ApiResponse<List<CalendarEventResponse>>> events(@AuthenticationPrincipal UserDetails user,
            @RequestParam LocalDate startDate, @RequestParam LocalDate endDate) {
        return ResponseEntity.ok(ApiResponse.success("Calendar events retrieved",
                calendar.events(user.getUsername(), startDate, endDate)));
    }
}
